package com.seniorlabs.studylab.ai;

import com.seniorlabs.studylab.ai.dto.AiDtos.AiJobResponse;
import com.seniorlabs.studylab.ai.dto.AiDtos.AiStatusResponse;
import com.seniorlabs.studylab.ai.dto.AiDtos.GenerateByTopicRequest;
import com.seniorlabs.studylab.ai.dto.AiDtos.SummarizeTextRequest;
import com.seniorlabs.studylab.config.AppProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/ai")
@Tag(name = "Assistente Inteligente (IA)", description = "Integracao segura via backend com Senior Content Generator (iAssist)")
public class AiController {

    private final AiJobService jobService;
    private final AiRateLimiter rateLimiter;
    private final AppProperties properties;

    public AiController(AiJobService jobService, AiRateLimiter rateLimiter, AppProperties properties) {
        this.jobService = jobService;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
    }

    @GetMapping("/status")
    @Operation(summary = "Consultar configuracao publica e saude do motor de IA (sem expor secrets)")
    public AiStatusResponse status() {
        return new AiStatusResponse(
                properties.ai().mode(),
                properties.ai().provider(),
                properties.ai().model(),
                properties.senior().hasCredentials(),
                properties.ai().rateLimitCapacity(),
                properties.ai().rateLimitRefillMinutes()
        );
    }

    @PostMapping("/jobs/summarize-text")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(
            summary = "Iniciar geracao assincrona de resumo a partir de texto extraido",
            description = "Retorna 202 Accepted com jobId para polling. Escolhe automaticamente entre Single-Shot e Map-Reduce paralelo (Virtual Threads)."
    )
    public AiJobResponse summarizeText(
            @Valid @RequestBody SummarizeTextRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        rateLimiter.checkAndConsume(httpRequest, httpResponse);
        return jobService.startSummarizeJob(request);
    }

    @PostMapping("/jobs/generate-topic")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(
            summary = "Iniciar geracao assincrona de resumo a partir de um tema/topico",
            description = "Retorna 202 Accepted com jobId para polling."
    )
    public AiJobResponse generateByTopic(
            @Valid @RequestBody GenerateByTopicRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        rateLimiter.checkAndConsume(httpRequest, httpResponse);
        return jobService.startTopicJob(request);
    }

    @GetMapping("/jobs/{jobId}")
    @Operation(summary = "Consultar status, progresso e resultado de um job de IA")
    public AiJobResponse getJob(@PathVariable UUID jobId) {
        return jobService.getJob(jobId);
    }

    @PostMapping("/jobs/{jobId}/cancel")
    @Operation(summary = "Cancelar um job de IA em andamento")
    public AiJobResponse cancelJob(@PathVariable UUID jobId) {
        return jobService.cancelJob(jobId);
    }
}
