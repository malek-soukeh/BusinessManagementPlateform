package com.businessmanagementplateform.backend.config;

import com.businessmanagementplateform.backend.service.DeliveryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class DeliveryScheduler {

    private final DeliveryService deliveryService;

    /** Every 15 minutes, starting a minute after startup: cancels the orders whose failed delivery waited too long. */
    @Scheduled(fixedDelayString = "PT15M", initialDelayString = "PT1M")
    public void cancelExpiredFailures() {
        int count = deliveryService.cancelExpiredFailures();
        if (count > 0) {
            log.info("Orders cancelled after a failed delivery: {}", count);
        }
    }
}
