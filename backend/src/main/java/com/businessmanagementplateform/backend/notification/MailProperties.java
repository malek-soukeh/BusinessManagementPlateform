package com.businessmanagementplateform.backend.notification;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The e-mails to the customers (app.mail.* / MAIL_* variables).
 *
 * @param from sender address; the company e-mail when empty
 */
@ConfigurationProperties(prefix = "app.mail")
public record MailProperties(String from) {
}
