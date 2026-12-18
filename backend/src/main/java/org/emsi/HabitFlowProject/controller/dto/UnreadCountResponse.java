package org.emsi.HabitFlowProject.controller.dto;

/** Réponse de GET /api/notifications/unread/count : sert au badge de l'application mobile. */
public record UnreadCountResponse(long count) {}
