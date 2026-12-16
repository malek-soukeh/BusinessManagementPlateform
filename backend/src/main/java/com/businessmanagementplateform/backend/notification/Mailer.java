package com.businessmanagementplateform.backend.notification;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * Sends the e-mails of the application. Without mail server (MAIL_HOST empty) it is "not configured":
 * the callers then do not try to send anything.
 */
@Component
public class Mailer {

    private final ObjectProvider<JavaMailSender> senders;

    public Mailer(ObjectProvider<JavaMailSender> senders) {
        this.senders = senders;
    }

    /** An e-mail to send, with an optional attachment (a PDF). */
    public record Mail(String from, String to, String subject, String text,
                       String attachmentName, byte[] attachment) {
    }

    /** Thrown when the mail server refused or could not be reached. */
    public static class MailFailedException extends RuntimeException {
        public MailFailedException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public boolean isConfigured() {
        JavaMailSender sender = senders.getIfAvailable();
        if (sender == null) {
            return false;
        }
        // The host is given as an empty string when MAIL_HOST is not set.
        return !(sender instanceof JavaMailSenderImpl impl) || (impl.getHost() != null && !impl.getHost().isBlank());
    }

    public void send(Mail mail) {
        JavaMailSender sender = senders.getIfAvailable();
        if (sender == null || !isConfigured()) {
            throw new IllegalStateException("No mail server is configured");
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, mail.attachment() != null, "UTF-8");
            if (mail.from() != null && !mail.from().isBlank()) {
                helper.setFrom(mail.from());
            }
            helper.setTo(mail.to());
            helper.setSubject(mail.subject());
            helper.setText(mail.text(), false);
            if (mail.attachment() != null) {
                helper.addAttachment(mail.attachmentName(), new ByteArrayResource(mail.attachment()), "application/pdf");
            }
            sender.send(message);
        } catch (MessagingException | MailException ex) {
            throw new MailFailedException(ex.getMessage(), ex);
        }
    }
}
