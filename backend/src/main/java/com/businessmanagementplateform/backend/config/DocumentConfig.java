package com.businessmanagementplateform.backend.config;

import com.businessmanagementplateform.backend.notification.MailProperties;
import com.businessmanagementplateform.backend.document.CompanyProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({CompanyProperties.class, MailProperties.class})
public class DocumentConfig {
}
