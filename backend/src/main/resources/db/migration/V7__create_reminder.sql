CREATE TABLE reminder (
                          id            UUID PRIMARY KEY,
                          habit_id      UUID         NOT NULL REFERENCES habit (id) ON DELETE CASCADE,
                          reminder_time TIME         NOT NULL,
                          time_zone     VARCHAR(64)  NOT NULL,
                          enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
                          created_at    TIMESTAMP(6) NOT NULL,
                          updated_at    TIMESTAMP(6) NOT NULL
);

CREATE INDEX idx_reminder_habit ON reminder (habit_id);

CREATE TABLE reminder_day (
                              reminder_id UUID        NOT NULL REFERENCES reminder (id) ON DELETE CASCADE,
                              day_of_week VARCHAR(9)  NOT NULL,
                              PRIMARY KEY (reminder_id, day_of_week)
);