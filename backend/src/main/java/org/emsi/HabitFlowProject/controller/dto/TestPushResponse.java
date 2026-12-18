package org.emsi.HabitFlowProject.controller.dto;

import org.emsi.HabitFlowProject.enumeration.PushStatus;

/** Résultat de POST /api/notifications/test : indique si la push de test est partie. */
public record TestPushResponse(Long notificationId, PushStatus pushStatus, String pushError) {}
