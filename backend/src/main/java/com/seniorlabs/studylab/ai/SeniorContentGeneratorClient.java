package com.seniorlabs.studylab.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seniorlabs.studylab.common.ApiException;
import com.seniorlabs.studylab.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Adaptador HTTP para o Content Generator da Senior (iAssist /completions).
 * Recursos de resiliencia e observabilidade:
 * - Decodificacao explicita UTF-8 (evita mojibake em pt-BR quando o gateway omite charset no header)
 * - Retry transparente em 401 (renovando o token no SeniorAuthTokenManager)
 * - Backoff exponencial seletivo em erros transientes (429, 5xx, timeout)
 */
@Component("seniorContentGenerator")
public class SeniorContentGeneratorClient implements ContentGeneratorPort {

    private static final Logger log = LoggerFactory.getLogger(SeniorContentGeneratorClient.class);
    private static final int MAX_RETRIES = 2;

    private final AppProperties properties;
    private final SeniorAuthTokenManager tokenManager;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public SeniorContentGeneratorClient(
            AppProperties properties,
            SeniorAuthTokenManager tokenManager,
            ObjectMapper objectMapper
    ) {
        this.properties = properties;
        this.tokenManager = tokenManager;
        this.objectMapper = objectMapper;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(Math.max(10, properties.ai().timeoutSeconds())));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public CompletionResult complete(String prompt, CompletionOptions options) {
        String model = (options != null && options.model() != null && !options.model().isBlank())
                ? options.model()
                : properties.ai().model();
        double temperature = options != null ? options.temperature() : properties.ai().temperature();
        int maxTokens = options != null ? options.maxTokens() : properties.ai().maxTokens();

        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("max_tokens", maxTokens);
        parameters.put("temperature", temperature);
        parameters.put("model", model);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("prompt", prompt);
        body.put("provider", properties.ai().provider());
        body.put("parameters", parameters);

        boolean refreshedAfter401 = false;
        Exception lastError = null;

        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            long start = System.currentTimeMillis();
            try {
                String token = tokenManager.getAccessToken();
                byte[] requestJson = objectMapper.writeValueAsBytes(body);

                byte[] rawResponse = restClient.post()
                        .uri(properties.senior().completionsUrl())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                        .contentType(new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8))
                        .body(requestJson)
                        .retrieve()
                        .body(byte[].class);

                long latencyMs = System.currentTimeMillis() - start;
                if (rawResponse == null || rawResponse.length == 0) {
                    throw ApiException.aiUnavailable("Content Generator retornou corpo vazio.", null);
                }

                // Leitura explicita UTF-8 previne corrupcao de acentos pt-BR
                String decoded = new String(rawResponse, StandardCharsets.UTF_8);
                JsonNode node = objectMapper.readTree(decoded);
                String text = node.path("text").asText("");
                int promptTokens = node.path("promptTokens").asInt(0);
                int replyTokens = node.path("replyTokens").asInt(0);

                log.info("Senior Content Generator OK: model={}, latency={}ms, promptTokens={}, replyTokens={}",
                        model, latencyMs, promptTokens, replyTokens);

                return new CompletionResult(text, promptTokens, replyTokens, model, latencyMs);

            } catch (HttpClientErrorException.Unauthorized e) {
                if (!refreshedAfter401) {
                    log.warn("Token Senior X rejeitado (401). Invalidando cache e renovando automaticamente.");
                    tokenManager.invalidate();
                    refreshedAfter401 = true;
                    attempt--; // nao consome tentativa de retry de rede
                    continue;
                }
                throw ApiException.aiUnavailable("Falha de autorização (401) na API Senior Content Generator.", e);

            } catch (HttpClientErrorException.TooManyRequests | HttpServerErrorException | ResourceAccessException e) {
                lastError = e;
                log.warn("Erro transiente na API Senior (tentativa {}/{}): {}", attempt + 1, MAX_RETRIES + 1, e.getMessage());
                if (attempt < MAX_RETRIES) {
                    sleepBackoff(attempt);
                }
            } catch (HttpClientErrorException e) {
                log.error("Erro 4xx na API Senior ({}): {}", e.getStatusCode(), e.getResponseBodyAsString());
                throw ApiException.aiUnavailable(
                        "A API do Content Generator recusou a requisição (HTTP " + e.getStatusCode().value() + ").", e
                );
            } catch (ApiException e) {
                throw e;
            } catch (Exception e) {
                lastError = e;
                log.error("Erro inesperado chamando Senior Content Generator: {}", e.getMessage());
                break;
            }
        }

        throw ApiException.aiUnavailable(
                "O serviço Senior Content Generator não respondeu dentro do tempo esperado. Tente novamente em instantes.",
                lastError
        );
    }

    private void sleepBackoff(int attempt) {
        try {
            Thread.sleep(600L * (attempt + 1));
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
