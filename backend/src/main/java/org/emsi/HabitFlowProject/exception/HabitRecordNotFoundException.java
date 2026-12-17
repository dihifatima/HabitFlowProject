package org.emsi.HabitFlowProject.exception;

public class HabitRecordNotFoundException extends RuntimeException {
    public HabitRecordNotFoundException() {
        super("Cette réalisation est inaccessible ou absente.");
    }
}
