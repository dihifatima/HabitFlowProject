package org.emsi.HabitFlowProject.controller.dto;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RegisterNotificationPushTokenRequest {
    private String expoPushToken;
}