package org.emsi.HabitFlowProject.service.impl;

import jakarta.validation.ValidationException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;

final class HabitDates {
    private static final Set<String> TIME_ZONES = ZoneId.getAvailableZoneIds();

    private HabitDates() {}

    static LocalDate today(String timeZone) {
        if (timeZone == null || !TIME_ZONES.contains(timeZone)) {
            throw new ValidationException("Le fuseau horaire doit être un identifiant IANA valide.");
        }
        return LocalDate.now(ZoneId.of(timeZone));
    }
}
