package com.businessmanagementplateform.backend.config;

import com.businessmanagementplateform.backend.service.QuoteService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class QuoteScheduler {

    private final QuoteService quoteService;

    /** Runs every day at 00:10 (Tunis time), and once at startup in case the app was down. */
    @Scheduled(cron = "0 10 0 * * *", zone = "Africa/Tunis")
    @EventListener(ApplicationReadyEvent.class)
    public void expireOutdatedQuotes() {
        int count = quoteService.expireOutdated();
        log.info("Expired quotes flagged: {}", count);
    }
}
