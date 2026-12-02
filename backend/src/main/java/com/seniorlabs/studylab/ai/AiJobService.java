package com.seniorlabs.studylab.ai;

import com.seniorlabs.studylab.ai.AiOrchestrationService.OrchestrationResult;
import com.seniorlabs.studylab.ai.dto.AiDtos.AiJobResponse;
import com.seniorlabs.studylab.ai.dto.AiDtos.GenerateByTopicRequest;
import com.seniorlabs.studylab.ai.dto.AiDtos.SummarizeTextRequest;
import com.seniorlabs.studylab.common.ApiException;
import com.seniorlabs.studylab.study.StudyRepository;
import com.seniorlabs.studylab.study.dto.LessonDtos.LessonResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Gerencia execucao assincrona de jobs de IA (HTTP 202 Accepted + Polling).
 * Utiliza Java 21 Virtual Threads para processamento leve sem bloquear threads HTTP.
 */
@Service
public class AiJobService {

    private static final Logger log = LoggerFactory.getLogger(AiJobService.class);

    private final AiJobRepository jobRepository;
    private final AiOrchestrationService orchestrationService;
    private final StudyRepository studyRepository;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Set<UUID> cancelledJobs = ConcurrentHashMap.newKeySet();

    public AiJobService(
            AiJobRepository jobRepository,
            AiOrchestrationService orchestrationService,
            StudyRepository studyRepository
    ) {
        this.jobRepository = jobRepository;
        this.orchestrationService = orchestrationService;
        this.studyRepository = studyRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverOrphanJobsOnStartup() {
        int recovered = jobRepository.markOrphanJobsAsFailed();
        if (recovered > 0) {
            log.warn("Recuperação no startup: {} job(s) órfão(s) de IA marcados como FAILED.", recovered);
        }
    }

    public AiJobResponse startSummarizeJob(SummarizeTextRequest req) {
        ContextLabels ctx = resolveContext(req.lessonId(), req.disciplineName(), req.lessonTitle());
        UUID jobId = jobRepository.createJob(req.lessonId(), "FILE_SUMMARY", "Iniciando análise do material enviado...");
        String requestId = MDC.get("requestId");

        executor.submit(() -> runSafely(jobId, requestId, () -> orchestrationService.summarizeText(
                req.text(),
                ctx.disciplineName(),
                ctx.lessonTitle(),
                req.depth(),
                (pct, stage) -> jobRepository.updateProgress(jobId, pct, stage),
                () -> cancelledJobs.contains(jobId)
        )));

        return getJob(jobId);
    }

    public AiJobResponse startTopicJob(GenerateByTopicRequest req) {
        ContextLabels ctx = resolveContext(req.lessonId(), req.disciplineName(), req.lessonTitle());
        UUID jobId = jobRepository.createJob(req.lessonId(), "TOPIC_GENERATION", "Preparando geração sobre o tema informado...");
        String requestId = MDC.get("requestId");

        executor.submit(() -> runSafely(jobId, requestId, () -> orchestrationService.generateByTopic(
                req.topic(),
                ctx.disciplineName(),
                ctx.lessonTitle(),
                req.depth(),
                (pct, stage) -> jobRepository.updateProgress(jobId, pct, stage),
                () -> cancelledJobs.contains(jobId)
        )));

        return getJob(jobId);
    }

    public AiJobResponse getJob(UUID jobId) {
        return jobRepository.findById(jobId)
                .orElseThrow(() -> ApiException.notFound("Job de geração de IA não encontrado."));
    }

    public AiJobResponse cancelJob(UUID jobId) {
        getJob(jobId);
        cancelledJobs.add(jobId);
        jobRepository.markCancelled(jobId);
        return getJob(jobId);
    }

    private void runSafely(UUID jobId, String requestId, JobWork work) {
        if (requestId != null) {
            MDC.put("requestId", requestId);
        }
        try {
            OrchestrationResult result = work.execute();
            if (cancelledJobs.remove(jobId)) {
                return;
            }
            var out = result.output();
            jobRepository.markCompleted(
                    jobId,
                    result.strategy(),
                    out.title(),
                    out.summaryMarkdown(),
                    out.tags(),
                    out.concepts(),
                    out.relations(),
                    result.promptTokens(),
                    result.replyTokens(),
                    result.latencyMs(),
                    result.model()
            );
        } catch (CancellationException ce) {
            log.info("Job de IA {} cancelado pelo usuario.", jobId);
            jobRepository.markCancelled(jobId);
        } catch (Exception ex) {
            log.error("Falha na execucao do job de IA {}: {}", jobId, ex.getMessage());
            String message = ex instanceof ApiException
                    ? ex.getMessage()
                    : "Erro inesperado ao gerar resumo com IA: " + ex.getMessage();
            jobRepository.markFailed(jobId, message);
        } finally {
            cancelledJobs.remove(jobId);
            MDC.remove("requestId");
        }
    }

    private ContextLabels resolveContext(UUID lessonId, String disciplineName, String lessonTitle) {
        if (lessonId != null) {
            var lessonOpt = studyRepository.findLessonById(lessonId);
            if (lessonOpt.isPresent()) {
                LessonResponse lesson = lessonOpt.get();
                return new ContextLabels(
                        nonBlankOr(disciplineName, lesson.disciplineName()),
                        nonBlankOr(lessonTitle, lesson.title())
                );
            }
        }
        return new ContextLabels(disciplineName, lessonTitle);
    }

    private String nonBlankOr(String primary, String fallback) {
        return (primary == null || primary.isBlank()) ? fallback : primary.trim();
    }

    @FunctionalInterface
    private interface JobWork {
        OrchestrationResult execute();
    }

    private record ContextLabels(String disciplineName, String lessonTitle) {}
}
