package com.businessmanagementplateform.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** The e-mails to the customers leave in the background: a slow mail server never delays a delivery. */
@Configuration
@EnableAsync
public class AsyncConfig {
}
