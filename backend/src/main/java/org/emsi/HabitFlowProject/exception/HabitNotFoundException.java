package org.emsi.HabitFlowProject.exception;

public class HabitNotFoundException extends RuntimeException {
    public HabitNotFoundException() {
        super("L’habitude est introuvable.");
    }
}
