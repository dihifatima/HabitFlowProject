package org.emsi.HabitFlowProject.service.facade;

import org.emsi.HabitFlowProject.entity.Notification;

import java.util.Map;

public interface PushNotificationService {
    void sendToClientDevices(Notification notification, Map<String, String> data);
}