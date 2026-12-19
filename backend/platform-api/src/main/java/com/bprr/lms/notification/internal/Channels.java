package com.bprr.lms.notification.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/** Outbound delivery channels. Commercial providers (SMTP relay, Expo/FCM/APNs, SMS gateways) sit behind these adapters. */
@Component
class Channels {
    private static final Logger log = LoggerFactory.getLogger(Channels.class);
    private final ObjectProvider<JavaMailSender> mail;
    private final boolean emailEnabled;
    private final boolean pushEnabled;
    private final String from;
    private final RestClient expo;

    Channels(ObjectProvider<JavaMailSender> mail, RestClient.Builder rest, @Value("${lms.notifications.email-enabled}") boolean emailEnabled,
             @Value("${lms.notifications.push-enabled}") boolean pushEnabled, @Value("${lms.notifications.from}") String from) {
        this.mail = mail;
        this.emailEnabled = emailEnabled;
        this.pushEnabled = pushEnabled;
        this.from = from;
        this.expo = rest.baseUrl("https://exp.host").build();
    }

    void email(String to, String subject, String body) {
        if (!emailEnabled || to == null || to.endsWith("@invalid.local") || to.endsWith(".noemail.local")) return;
        JavaMailSender sender = mail.getIfAvailable();
        if (sender == null) return;
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(to);
        m.setSubject(subject);
        m.setText(body + "\n\n--\nYou can change notification preferences in your account settings.");
        sender.send(m); // exceptions propagate so the event publication is retried
    }

    /** Expo push service (fronts FCM and APNs for the Expo mobile app). */
    void push(List<String> tokens, String title, String body, String link) {
        if (!pushEnabled || tokens.isEmpty()) return;
        var messages = tokens.stream().map(t -> Map.of("to", t, "title", title, "body", body, "data", Map.of("link", link == null ? "" : link))).toList();
        try {
            expo.post().uri("/--/api/v2/push/send").contentType(MediaType.APPLICATION_JSON).body(messages).retrieve().toBodilessEntity();
        } catch (RuntimeException e) {
            log.warn("Push delivery failed: {}", e.getMessage()); // best effort; in-app notification is the system of record
        }
    }
}
