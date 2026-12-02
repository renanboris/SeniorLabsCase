package com.seniorlabs.studylab.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seniorlabs.studylab.common.ApiException;
import com.seniorlabs.studylab.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Gerencia o ciclo de vida do access_token da Senior X Platform (bridge loginWithKey).
 * Trata o payload real onde o token chega serializado dentro da string JSON `jsonToken`,
 * mantendo cache thread-safe e renovacao preventiva antes da expiracao.
 */
@Component
public class SeniorAuthTokenManager {

    private static final Logger log = LoggerFactory.getLogger(SeniorAuthTokenManager.class);
    private static final long REFRESH_MARGIN_SECONDS = 300; // renova 5 min antes de vencer

    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final ReentrantLock lock = new ReentrantLock();

    private volatile String cachedToken;
    private volatile Instant expiresAt = Instant.EPOCH;

    public SeniorAuthTokenManager(AppProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void warmUpTokenOnStartup() {
        if (!"senior".equalsIgnoreCase(properties.ai().mode()) || !properties.senior().hasCredentials()) {
            return;
        }
        Thread.startVirtualThread(() -> {
            try {
                getAccessToken();
                log.info("Pre-aquecimento do token Senior X concluido com sucesso (cold-start eliminado).");
            } catch (Exception e) {
                log.warn("Pre-aquecimento do token Senior X falhou no startup (sera tentado sob demanda): {}", e.getMessage());
            }
        });
    }

    public String getAccessToken() {
        if (isTokenValid()) {
            return cachedToken;
        }
        lock.lock();
        try {
            if (isTokenValid()) {
                return cachedToken;
            }
            return fetchNewToken();
        } finally {
            lock.unlock();
        }
    }

    public void invalidate() {
        lock.lock();
        try {
            this.cachedToken = null;
            this.expiresAt = Instant.EPOCH;
        } finally {
            lock.unlock();
        }
    }

    private boolean isTokenValid() {
        return cachedToken != null
                && !cachedToken.isBlank()
                && Instant.now().plusSeconds(REFRESH_MARGIN_SECONDS).isBefore(expiresAt);
    }

    private String fetchNewToken() {
        var senior = properties.senior();
        if (!senior.hasCredentials()) {
            throw ApiException.aiUnavailable(
                    "Credenciais da API Senior (SENIOR_ACCESS_KEY / SENIOR_SECRET) não estão configuradas no backend.",
                    null
            );
        }

        Map<String, String> payload = Map.of(
                "accessKey", senior.accessKey(),
                "secret", senior.secret(),
                "tenantName", senior.tenantName()
        );

        long start = System.currentTimeMillis();
        try {
            byte[] rawBytes = restClient.post()
                    .uri(senior.authUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(byte[].class);

            if (rawBytes == null || rawBytes.length == 0) {
                throw ApiException.aiUnavailable("Resposta vazia do servico de autenticacao Senior X.", null);
            }

            String jsonBody = new String(rawBytes, StandardCharsets.UTF_8);
            JsonNode root = objectMapper.readTree(jsonBody);
            JsonNode tokenContainer = root;

            // Na Senior X Bridge, loginWithKey retorna `jsonToken` como string JSON embutida
            if (root.has("jsonToken") && root.get("jsonToken").isTextual()) {
                tokenContainer = objectMapper.readTree(root.get("jsonToken").asText());
            }

            String accessToken = tokenContainer.path("access_token").asText("");
            if (accessToken.isBlank()) {
                throw ApiException.aiUnavailable("Nao foi possivel extrair o access_token da resposta Senior X.", null);
            }

            long expiresIn = tokenContainer.path("expires_in").asLong(3600);
            this.cachedToken = accessToken;
            this.expiresAt = Instant.now().plusSeconds(Math.max(60, expiresIn));

            log.info("Token Senior X obtido com sucesso em {} ms (validade={}s).",
                    System.currentTimeMillis() - start, expiresIn);
            return accessToken;
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Falha ao autenticar no Senior X loginWithKey: {}", e.getMessage());
            throw ApiException.aiUnavailable(
                    "Falha ao autenticar na plataforma Senior X. Verifique as credenciais e conectividade.", e
            );
        }
    }
}
