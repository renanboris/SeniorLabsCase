package com.seniorlabs.studylab.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tratamento global uniforme no padrao RFC 7807 (ProblemDetail) em portugues.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ProblemDetail handleApiException(ApiException ex) {
        if (ex.getStatus().is5xxServerError()) {
            log.error("Erro de servidor [{}]: {}", ex.getCode(), ex.getMessage(), ex);
        } else {
            log.warn("Erro de requisicao [{}]: {}", ex.getCode(), ex.getMessage());
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
        problem.setTitle(ex.getCode());
        enrich(problem, ex.getCode());
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(err -> fieldErrors.putIfAbsent(err.getField(), err.getDefaultMessage()));

        String firstDetail = fieldErrors.values().stream()
                .filter(msg -> msg != null && !msg.isBlank())
                .findFirst()
                .orElse("Existem campos inválidos na requisição. Verifique os detalhes.");

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, firstDetail);
        problem.setTitle("VALIDATION_ERROR");
        problem.setProperty("fields", fieldErrors);
        enrich(problem, "VALIDATION_ERROR");
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleMalformedJson(HttpMessageNotReadableException ex) {
        log.warn("JSON malformado recebido na requisição: {}", ex.getMostSpecificCause().getMessage());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Corpo JSON inválido ou malformado na requisição."
        );
        problem.setTitle("INVALID_JSON");
        enrich(problem, "INVALID_JSON");
        return problem;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Parâmetro inválido na requisição: '" + ex.getName() + "'."
        );
        problem.setTitle("INVALID_PARAMETER");
        enrich(problem, "INVALID_PARAMETER");
        return problem;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleUploadLimit(MaxUploadSizeExceededException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "O arquivo excede o tamanho máximo permitido de 25 MB."
        );
        problem.setTitle("FILE_TOO_LARGE");
        enrich(problem, "FILE_TOO_LARGE");
        return problem;
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ProblemDetail handleDuplicateKey(DuplicateKeyException ex) {
        log.warn("Violação de unicidade no banco: {}", ex.getMostSpecificCause().getMessage());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                "Já existe um registro com os mesmos dados únicos (por exemplo, disciplina duplicada ou aula que já possui resumo)."
        );
        problem.setTitle("DATA_CONFLICT");
        enrich(problem, "DATA_CONFLICT");
        return problem;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleIntegrity(DataIntegrityViolationException ex) {
        log.warn("Violação de integridade no banco: {}", ex.getMostSpecificCause().getMessage());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Os dados enviados violam uma restrição de integridade ou limite de tamanho do banco."
        );
        problem.setTitle("DATA_INTEGRITY_ERROR");
        enrich(problem, "DATA_INTEGRITY_ERROR");
        return problem;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
        // Preserva status nativos do Spring MVC (404 NoResourceFound, 405 MethodNotAllowed, 415 UnsupportedMediaType, 400 MissingPart, etc.)
        if (ex instanceof ErrorResponse errorResponse) {
            HttpStatusCode status = errorResponse.getStatusCode();
            ProblemDetail body = errorResponse.getBody();
            String code = "HTTP_" + status.value();
            if (status.is5xxServerError()) {
                log.error("Erro HTTP {}: {}", status.value(), ex.getMessage(), ex);
            } else {
                log.warn("Requisição rejeitada pelo Spring [{}]: {}", status.value(), ex.getMessage());
            }
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    status,
                    body.getDetail() != null && !body.getDetail().isBlank()
                            ? body.getDetail()
                            : "Não foi possível processar a requisição (" + status.value() + ")."
            );
            problem.setTitle(body.getTitle() != null ? body.getTitle() : code);
            enrich(problem, code);
            return ResponseEntity.status(status).headers(errorResponse.getHeaders()).body(problem);
        }

        log.error("Erro interno inesperado", ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Ocorreu um erro interno inesperado. Tente novamente em instantes."
        );
        problem.setTitle("INTERNAL_ERROR");
        enrich(problem, "INTERNAL_ERROR");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(problem);
    }

    private void enrich(ProblemDetail problem, String code) {
        problem.setProperty("code", code);
        problem.setProperty("timestamp", Instant.now().toString());
        String reqId = MDC.get("requestId");
        if (reqId != null) {
            problem.setProperty("requestId", reqId);
        }
    }
}
