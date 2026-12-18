package org.emsi.HabitFlowProject.exception;

public class ReminderNotFoundException extends RuntimeException {
    public ReminderNotFoundException() {
        super("Le rappel est introuvable.");
    }
}