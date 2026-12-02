package com.seniorlabs.studylab.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.seniorlabs.studylab.config.AppProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testa o contrato real com a API Senior X (loginWithKey jsonToken + completions Bearer + UTF-8 + retry 401/503).
 */
class SeniorContentGeneratorClientTest {

    private WireMockServer wireMock;
    private SeniorAuthTokenManager tokenManager;
    private SeniorContentGeneratorClient client;

    @BeforeEach
    void setUp() {
        wireMock = new WireMockServer(wireMockConfig().dynamicPort());
        wireMock.start();

        String base = "http://localhost:" + wireMock.port();
        var props = new AppProperties(
                "http://localhost:4200",
                false,
                new AppProperties.SeniorProperties(base + "/loginWithKey", base + "/completions", "acc-key", "sec-key", "iassistinterno"),
                new AppProperties.AiProperties("senior", "AZURE_OPEN_AI", "gpt-4o-mini", 0.4, 2000, 10, 4, 12000, 11000, 6, 20, 15)
        );
        var mapper = new ObjectMapper();
        tokenManager = new SeniorAuthTokenManager(props, mapper);
        client = new SeniorContentGeneratorClient(props, tokenManager, mapper);
    }

    @AfterEach
    void tearDown() {
        wireMock.stop();
    }

    @Test
    void shouldAuthenticateViaNestedJsonTokenAndDecodeUtf8WithoutMojibake() {
        String nestedAuthJson = """
                {
                  "jsonToken": "{\\"access_token\\":\\"senior-jwt-123\\",\\"token_type\\":\\"bearer\\",\\"expires_in\\":604800}"
                }
                """;
        wireMock.stubFor(post(urlEqualTo("/loginWithKey"))
                .willReturn(ok().withHeader("Content-Type", "application/json").withBody(nestedAuthJson)));

        // Reproduz o comportamento real do gateway: Content-Type sem charset=utf-8 mas bytes UTF-8
        byte[] utf8Response = """
                {"text":"Resumo sobre Funções, Cálculo e Ação em Português","promptTokens":45,"replyTokens":18}
                """.getBytes(StandardCharsets.UTF_8);

        wireMock.stubFor(post(urlEqualTo("/completions"))
                .withHeader("Authorization", equalTo("Bearer senior-jwt-123"))
                .willReturn(ok().withHeader("Content-Type", "application/json").withBody(utf8Response)));

        var result = client.complete("Resuma funcoes", null);

        assertThat(result.text()).isEqualTo("Resumo sobre Funções, Cálculo e Ação em Português");
        assertThat(result.promptTokens()).isEqualTo(45);
        assertThat(result.replyTokens()).isEqualTo(18);
        wireMock.verify(1, postRequestedFor(urlEqualTo("/loginWithKey")));
    }

    @Test
    void shouldRefreshTokenAutomaticallyWhenCompletionsReturns401() {
        wireMock.stubFor(post(urlEqualTo("/loginWithKey"))
                .inScenario("TokenRefresh")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(okJson("{\"jsonToken\":\"{\\\"access_token\\\":\\\"expired-token\\\",\\\"expires_in\\\":604800}\"}"))
                .willSetStateTo("SECOND_TOKEN"));

        wireMock.stubFor(post(urlEqualTo("/loginWithKey"))
                .inScenario("TokenRefresh")
                .whenScenarioStateIs("SECOND_TOKEN")
                .willReturn(okJson("{\"jsonToken\":\"{\\\"access_token\\\":\\\"fresh-token\\\",\\\"expires_in\\\":604800}\"}")));

        wireMock.stubFor(post(urlEqualTo("/completions"))
                .withHeader("Authorization", equalTo("Bearer expired-token"))
                .willReturn(unauthorized()));

        wireMock.stubFor(post(urlEqualTo("/completions"))
                .withHeader("Authorization", equalTo("Bearer fresh-token"))
                .willReturn(okJson("{\"text\":\"Sucesso apos refresh\",\"promptTokens\":10,\"replyTokens\":5}")));

        var result = client.complete("Teste 401", null);

        assertThat(result.text()).isEqualTo("Sucesso apos refresh");
        wireMock.verify(2, postRequestedFor(urlEqualTo("/loginWithKey")));
    }

    @Test
    void shouldRetryOnTransient503AndSucceed() {
        wireMock.stubFor(post(urlEqualTo("/loginWithKey"))
                .willReturn(okJson("{\"jsonToken\":\"{\\\"access_token\\\":\\\"tok-ok\\\",\\\"expires_in\\\":604800}\"}")));

        wireMock.stubFor(post(urlEqualTo("/completions"))
                .inScenario("Transient503")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(serviceUnavailable())
                .willSetStateTo("RECOVERED"));

        wireMock.stubFor(post(urlEqualTo("/completions"))
                .inScenario("Transient503")
                .whenScenarioStateIs("RECOVERED")
                .willReturn(okJson("{\"text\":\"Recuperado\",\"promptTokens\":12,\"replyTokens\":3}")));

        var result = client.complete("Teste 503", null);

        assertThat(result.text()).isEqualTo("Recuperado");
        wireMock.verify(2, postRequestedFor(urlEqualTo("/completions")));
    }
}
