package com.bprr.lms.notification.internal;

import com.bprr.lms.shared.domain.Ids;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.shared.web.PageResponse;
import com.bprr.lms.shared.web.Paging;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "Notifications")
class NotificationController {
    private final NotificationRepository notifications;
    private final DeviceTokenRepository devices;
    private final NotificationService service;

    NotificationController(NotificationRepository notifications, DeviceTokenRepository devices, NotificationService service) {
        this.notifications = notifications;
        this.devices = devices;
        this.service = service;
    }

    record NotificationView(UUID id, String type, String title, String body, String link, boolean read, Instant createdAt) {}

    record Preferences(boolean emailEnabled, boolean pushEnabled, boolean smsEnabled, boolean remindersEnabled) {}

    record DeviceRequest(@NotBlank @Size(max = 300) String token, @NotBlank @Pattern(regexp = "ios|android|web") String platform) {}

    @GetMapping("/notifications")
    @Transactional(readOnly = true)
    PageResponse<NotificationView> list(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(notifications.findByUserId(user.id(), Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))),
                n -> new NotificationView(n.id, n.type, n.title, n.body, n.link, n.readAt != null, n.createdAt));
    }

    @GetMapping("/notifications/unread-count")
    @Transactional(readOnly = true)
    Map<String, Long> unread(@AuthenticationPrincipal AuthenticatedUser user) {
        return Map.of("unread", notifications.countByUserIdAndReadAtIsNull(user.id()));
    }

    @PostMapping("/notifications/{id}/read")
    @Transactional
    ResponseEntity<Void> read(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        Notification n = notifications.findById(id).filter(x -> x.userId.equals(user.id())).orElseThrow(() -> ApiException.notFound("Notification", id));
        if (n.readAt == null) n.readAt = Instant.now();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/notifications/read-all")
    @Transactional
    Map<String, Integer> readAll(@AuthenticationPrincipal AuthenticatedUser user) {
        return Map.of("updated", notifications.markAllRead(user.id(), Instant.now()));
    }

    @GetMapping("/notification-preferences")
    @Transactional
    Preferences prefs(@AuthenticationPrincipal AuthenticatedUser user) {
        var p = service.prefs(user.id());
        return new Preferences(p.emailEnabled, p.pushEnabled, p.smsEnabled, p.remindersEnabled);
    }

    @PutMapping("/notification-preferences")
    @Transactional
    Preferences update(@AuthenticationPrincipal AuthenticatedUser user, @RequestBody Preferences req) {
        var p = service.prefs(user.id());
        p.emailEnabled = req.emailEnabled();
        p.pushEnabled = req.pushEnabled();
        p.smsEnabled = req.smsEnabled();
        p.remindersEnabled = req.remindersEnabled();
        p.updatedAt = Instant.now();
        return req;
    }

    @PostMapping("/devices")
    @Transactional
    ResponseEntity<Void> register(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody DeviceRequest req) {
        devices.findByToken(req.token()).ifPresent(devices::delete); // token moves to the latest signed-in user
        devices.flush();
        devices.save(new DeviceToken(Ids.newId(), user.id(), req.token(), req.platform()));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/devices")
    @Transactional
    ResponseEntity<Void> unregister(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam String token) {
        devices.findByToken(token).filter(d -> d.userId.equals(user.id())).ifPresent(devices::delete);
        return ResponseEntity.noContent().build();
    }
}
