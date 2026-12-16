package com.businessmanagementplateform.backend.config;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.document.ReminderProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({CompanyProperties.class, ReminderProperties.class})
public class DocumentConfig {
}
