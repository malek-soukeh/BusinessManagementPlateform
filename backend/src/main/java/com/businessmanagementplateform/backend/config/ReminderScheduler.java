package com.businessmanagementplateform.backend.config;

import com.businessmanagementplateform.backend.service.PaymentReminderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ReminderScheduler {

    private final PaymentReminderService reminderService;

    /**
     * Every day at 9:00 (Tunis time), after the invoices were flagged overdue during the night.
     * Not at startup: a restart must not send e-mails at an unexpected hour.
     */
    @Scheduled(cron = "0 0 9 * * *", zone = "Africa/Tunis")
    public void sendDueReminders() {
        int count = reminderService.sendDueReminders();
        log.info("Payment reminders sent: {}", count);
    }
}
