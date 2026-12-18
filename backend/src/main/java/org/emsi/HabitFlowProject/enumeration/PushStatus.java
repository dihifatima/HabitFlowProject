package org.emsi.HabitFlowProject.enumeration;

public enum PushStatus {
    PENDING,
    SENT,
    FAILED,
    SKIPPED_NO_DEVICE,
    SKIPPED_BY_PREFERENCE   // AJOUT (US 6.6) : notifications désactivées ou fréquence en résumé
}
