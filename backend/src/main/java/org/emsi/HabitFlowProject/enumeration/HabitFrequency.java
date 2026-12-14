package org.emsi.HabitFlowProject.enumeration;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum HabitFrequency {
    DAILY,
    WEEKLY;

    @JsonCreator
    public static HabitFrequency fromJson(String value) {
        return valueOf(value);
    }
}
