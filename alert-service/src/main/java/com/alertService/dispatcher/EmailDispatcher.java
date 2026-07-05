package com.alertService.dispatcher;

import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;

/**
 * Sends an email when a rule with channel = EMAIL fires.
 *
 * <p>JavaMailSender is auto-configured by Spring Boot only when {@code spring.mail.host} is set.
 * To keep the service runnable without SMTP, we inject it as optional and only fail at
 * dispatch time. Webhook/Slack rules keep working regardless.
 */
@Slf4j
@Service
public class EmailDispatcher {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String fromAddress;

    public EmailDispatcher(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${logmind.alert.from-address}") String fromAddress) {
        this.mailSenderProvider = mailSenderProvider;
        this.fromAddress = fromAddress;
    }

    public void send(String toAddress, Map<String, Object> payload) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            throw new IllegalStateException(
                    "Email dispatch requested but no JavaMailSender is configured. "
                            + "Set spring.mail.host (and friends) in application.yml to enable email notifications.");
        }
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(toAddress);
            helper.setSubject("[LogMind " + payload.get("severity") + "] Anomaly in " + payload.get("serviceId"));
            helper.setText(String.valueOf(payload), false);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new RuntimeException("Email dispatch failed: " + e.getMessage(), e);
        }
    }
}

