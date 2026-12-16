package com.businessmanagementplateform.backend.document;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Payment reminders (app.reminders.* / REMINDER_* variables).
 *
 * @param levelDays days after the due date from which each level is sent (level 1, 2, 3)
 * @param automatic whether the daily job sends the reminders that are due
 * @param from      sender address; the company e-mail when empty
 */
@ConfigurationProperties(prefix = "app.reminders")
public record ReminderProperties(List<Integer> levelDays, boolean automatic, String from) {

    public ReminderProperties {
        if (levelDays == null || levelDays.isEmpty()) {
            levelDays = List.of(1, 15, 30);
        }
        if (levelDays.size() != 3) {
            throw new IllegalArgumentException("app.reminders.level-days needs 3 values, one per level: " + levelDays);
        }
    }

    /** The highest level due after so many days of delay: 0 before the first threshold. */
    public int levelDueAfter(long daysLate) {
        int level = 0;
        for (int i = 0; i < levelDays.size(); i++) {
            if (daysLate >= levelDays.get(i)) {
                level = i + 1;
            }
        }
        return level;
    }
}
