package com.bprr.lms.notification.internal;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notifications")
class Notification {
    @Id UUID id;
    @Column(name = "user_id") UUID userId;
    String type;
    String title;
    String body;
    String link;
    @Column(name = "dedupe_key") String dedupeKey;
    @Column(name = "read_at") Instant readAt;
    @Column(name = "created_at") Instant createdAt;

    protected Notification() {}

    Notification(UUID id, UUID userId, String type, String title, String body, String link, String dedupeKey) {
        this.id = id;
        this.userId = userId;
        this.type = type;
        this.title = title;
        this.body = body;
        this.link = link;
        this.dedupeKey = dedupeKey;
        this.createdAt = Instant.now();
    }
}

@Entity
@Table(name = "device_tokens")
class DeviceToken {
    @Id UUID id;
    @Column(name = "user_id") UUID userId;
    String token;
    String platform;
    @Column(name = "created_at") Instant createdAt;

    protected DeviceToken() {}

    DeviceToken(UUID id, UUID userId, String token, String platform) {
        this.id = id;
        this.userId = userId;
        this.token = token;
        this.platform = platform;
        this.createdAt = Instant.now();
    }
}

@Entity
@Table(name = "notification_preferences")
class NotificationPreference {
    @Id @Column(name = "user_id") UUID userId;
    @Column(name = "email_enabled") boolean emailEnabled = true;
    @Column(name = "push_enabled") boolean pushEnabled = true;
    @Column(name = "sms_enabled") boolean smsEnabled;
    @Column(name = "reminders_enabled") boolean remindersEnabled = true;
    @Column(name = "updated_at") Instant updatedAt = Instant.now();

    protected NotificationPreference() {}

    NotificationPreference(UUID userId) { this.userId = userId; }
}
