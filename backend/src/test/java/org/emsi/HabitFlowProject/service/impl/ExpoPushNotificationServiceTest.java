package org.emsi.HabitFlowProject.service.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ExpoPushNotificationServiceTest {
    private static final String PUSH_URL = "https://exp.host/--/api/v2/push/send";
    private final ExpoPushNotificationService service = new ExpoPushNotificationService();
    private final MockRestServiceServer expo = MockRestServiceServer.bindTo(
            (RestTemplate) ReflectionTestUtils.getField(service, "restTemplate")).build();

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void skipsDeliveryWithoutAUsableToken(String token) {
        service.sendPushNotification(token, "HabitFlow", "Nouvelle notification", Map.of());
        expo.verify();
    }

    @Test
    void sendsTheExpoJsonPayload() {
        expo.expect(requestTo(PUSH_URL))
                .andExpect(method(POST))
                .andExpect(content().contentType(APPLICATION_JSON))
                .andExpect(content().json("""
                        {"to":"test-token","title":"HabitFlow","body":"Nouvelle notification",
                         "sound":"default","data":{"notificationId":42}}
                        """, true))
                .andRespond(withSuccess("{}", APPLICATION_JSON));

        service.sendPushNotification("test-token", "HabitFlow", "Nouvelle notification",
                Map.of("notificationId", 42));

        expo.verify();
    }

    @Test
    void containsAnExpoFailureSoTheCallerCanContinue() {
        expo.expect(requestTo(PUSH_URL)).andExpect(method(POST)).andRespond(withServerError());

        assertDoesNotThrow(() -> service.sendPushNotification("test-token", "HabitFlow",
                "Nouvelle notification", Map.of()));

        expo.verify();
    }
}
