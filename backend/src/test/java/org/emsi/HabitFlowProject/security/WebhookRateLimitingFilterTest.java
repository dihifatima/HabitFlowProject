package org.emsi.HabitFlowProject.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le bucket est un champ d'instance : chaque test crée son propre filtre, donc ils sont indépendants.
 * Capacité actuelle du code : 5 requêtes / minute (le commentaire du code parle de 60 : à vérifier).
 */
class WebhookRateLimitingFilterTest {

    private static final int CAPACITY = 5;

    private MockHttpServletRequest webhookRequest() {
        return new MockHttpServletRequest("POST", "/api/webhooks/github/push");
    }

    @Test
    void firstRequests_areAllowedAndExposeRemainingTokens() throws Exception {
        WebhookRateLimitingFilter filter = new WebhookRateLimitingFilter();

        for (int i = 1; i <= CAPACITY; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();

            filter.doFilter(webhookRequest(), response, chain);

            assertThat(chain.getRequest()).as("requête %d transmise", i).isNotNull();
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getHeader("X-Rate-Limit-Remaining")).isEqualTo(String.valueOf(CAPACITY - i));
        }
    }

    @Test
    void requestBeyondCapacity_isRejectedWith429AndRetryInfo() throws Exception {
        WebhookRateLimitingFilter filter = new WebhookRateLimitingFilter();
        for (int i = 0; i < CAPACITY; i++) {
            filter.doFilter(webhookRequest(), new MockHttpServletResponse(), new MockFilterChain());
        }

        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(webhookRequest(), response, chain);

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(chain.getRequest()).as("la chaîne ne doit pas être appelée").isNull();
        assertThat(response.getContentType()).startsWith("application/json");
        JsonNode body = new ObjectMapper().readTree(response.getContentAsString());
        assertThat(body.get("error").asText()).contains("Too many webhook requests");
        long retryAfter = body.get("retryAfterSeconds").asLong();
        assertThat(retryAfter).isBetween(0L, 60L);
        assertThat(response.getHeader("X-Rate-Limit-Retry-After-Seconds")).isEqualTo(String.valueOf(retryAfter));
    }

    @Test
    void otherPaths_areNeverRateLimited() throws Exception {
        WebhookRateLimitingFilter filter = new WebhookRateLimitingFilter();

        for (int i = 0; i < CAPACITY * 4; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();

            filter.doFilter(new MockHttpServletRequest("POST", "/auth/login"), response, chain);

            assertThat(chain.getRequest()).isNotNull();
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getHeader("X-Rate-Limit-Remaining")).isNull();
        }
    }

    @Test
    void otherPaths_doNotConsumeTheWebhookBucket() throws Exception {
        WebhookRateLimitingFilter filter = new WebhookRateLimitingFilter();
        for (int i = 0; i < 20; i++) {
            filter.doFilter(new MockHttpServletRequest("GET", "/client/profile"), new MockHttpServletResponse(), new MockFilterChain());
        }

        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(webhookRequest(), response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getHeader("X-Rate-Limit-Remaining")).isEqualTo(String.valueOf(CAPACITY - 1));
    }

    @Test
    void bucketIsSharedAcrossCallers_globalLimit() throws Exception {
        WebhookRateLimitingFilter filter = new WebhookRateLimitingFilter();
        for (int i = 0; i < CAPACITY; i++) {
            MockHttpServletRequest fromSomeone = webhookRequest();
            fromSomeone.setRemoteAddr("10.0.0." + i);
            filter.doFilter(fromSomeone, new MockHttpServletResponse(), new MockFilterChain());
        }

        MockHttpServletRequest fromAnotherIp = webhookRequest();
        fromAnotherIp.setRemoteAddr("192.168.1.99");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(fromAnotherIp, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(429);
    }
}
