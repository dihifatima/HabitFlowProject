package org.emsi.HabitFlowProject.exception;

public class HabitGoalNotFoundException extends RuntimeException {
    public HabitGoalNotFoundException() {
        super("Aucune cible n’est applicable à cette date.");
    }

    public HabitGoalNotFoundException(String message) {
        super(message);
    }
}
