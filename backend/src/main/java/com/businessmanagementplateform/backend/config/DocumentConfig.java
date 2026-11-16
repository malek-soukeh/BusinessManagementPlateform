package com.businessmanagementplateform.backend.config;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(CompanyProperties.class)
public class DocumentConfig {
}
