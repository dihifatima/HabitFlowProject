package org.emsi.HabitFlowProject.exception;

public class HabitRecordReplayConflictException extends RuntimeException {
    public HabitRecordReplayConflictException() {
        super("Cette clé de rejeu est déjà utilisée pour une réalisation différente.");
    }
}
