package com.seniorlabs.studylab.ai;

import com.seniorlabs.studylab.common.ApiException;
import com.seniorlabs.studylab.config.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiRateLimiterTest {

    private AiRateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        var props = new AppProperties(
                "http://localhost:4200",
                false,
                new AppProperties.SeniorProperties("http://auth", "http://comp", "k", "s", "t"),
                new AppProperties.AiProperties("mock", "AZURE_OPEN_AI", "gpt-4o-mini", 0.4, 2000, 30, 4, 14000, 15000, 4, 2, 15)
        );
        this.rateLimiter = new AiRateLimiter(props);
    }

    @Test
    void shouldEnforceRateLimitAndExposeHeaders() {
        var req = new MockHttpServletRequest();
        req.setRemoteAddr("10.0.0.5");

        var res1 = new MockHttpServletResponse();
        rateLimiter.checkAndConsume(req, res1);
        assertThat(res1.getHeader("X-Rate-Limit-Remaining")).isEqualTo("1");

        var res2 = new MockHttpServletResponse();
        rateLimiter.checkAndConsume(req, res2);
        assertThat(res2.getHeader("X-Rate-Limit-Remaining")).isEqualTo("0");

        var res3 = new MockHttpServletResponse();
        assertThatThrownBy(() -> rateLimiter.checkAndConsume(req, res3))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        assertThat(res3.getHeader("Retry-After")).isNotBlank();
    }

    @Test
    void shouldIgnoreSpoofedXForwardedForWhenXRealIpIsPresent() {
        var req1 = new MockHttpServletRequest();
        req1.setRemoteAddr("172.18.0.2");
        req1.addHeader("X-Real-IP", "203.0.113.10");
        req1.addHeader("X-Forwarded-For", "1.1.1.1");

        var req2 = new MockHttpServletRequest();
        req2.setRemoteAddr("172.18.0.2");
        req2.addHeader("X-Real-IP", "203.0.113.10");
        req2.addHeader("X-Forwarded-For", "8.8.8.8");

        var req3 = new MockHttpServletRequest();
        req3.setRemoteAddr("172.18.0.2");
        req3.addHeader("X-Real-IP", "203.0.113.10");
        req3.addHeader("X-Forwarded-For", "9.9.9.9");

        rateLimiter.checkAndConsume(req1, new MockHttpServletResponse());
        rateLimiter.checkAndConsume(req2, new MockHttpServletResponse());

        // Mesmo forjando X-Forwarded-For diferente, continua bloqueado pelo X-Real-IP real
        assertThatThrownBy(() -> rateLimiter.checkAndConsume(req3, new MockHttpServletResponse()))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
    }
}
