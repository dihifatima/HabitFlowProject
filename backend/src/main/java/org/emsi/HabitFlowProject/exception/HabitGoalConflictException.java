package org.emsi.HabitFlowProject.exception;

import lombok.Getter;

@Getter
public class HabitGoalConflictException extends RuntimeException {
    private final String code;

    public HabitGoalConflictException(String code, String message) {
        super(message);
        this.code = code;
    }
}
