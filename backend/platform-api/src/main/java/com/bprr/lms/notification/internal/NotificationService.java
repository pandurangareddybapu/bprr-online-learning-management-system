package com.bprr.lms.notification.internal;

import com.bprr.lms.assessment.CertificateIssued;
import com.bprr.lms.assessment.SubmissionGraded;
import com.bprr.lms.catalog.*;
import com.bprr.lms.commerce.OrderPaid;
import com.bprr.lms.commerce.RefundDecided;
import com.bprr.lms.engagement.AnnouncementPosted;
import com.bprr.lms.engagement.ReviewPosted;
import com.bprr.lms.identity.IdentityApi;
import com.bprr.lms.identity.UserAccountDeleted;
import com.bprr.lms.identity.UserSummary;
import com.bprr.lms.instructor.InstructorApproved;
import com.bprr.lms.instructor.InstructorRejected;
import com.bprr.lms.learning.EnrollmentCreated;
import com.bprr.lms.learning.LearningApi;
import com.bprr.lms.learning.LearningReminderDue;
import com.bprr.lms.media.MediaAssetFailed;
import com.bprr.lms.payment.PaymentFailed;
import com.bprr.lms.payment.PaymentReference;
import com.bprr.lms.revenue.PayoutStatusChanged;
import com.bprr.lms.shared.domain.Ids;
import com.bprr.lms.subscription.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

/**
 * Turns domain events into notifications. Listeners run asynchronously after the originating transaction commits and
 * are backed by the event publication registry, so a failed email is retried without affecting the business flow.
 */
@Service
@Transactional
class NotificationService {
    private final NotificationRepository notifications;
    private final DeviceTokenRepository devices;
    private final PreferenceRepository preferences;
    private final IdentityApi identity;
    private final LearningApi learning;
    private final CatalogApi catalog;
    private final Channels channels;
    private final String web;

    NotificationService(NotificationRepository notifications, DeviceTokenRepository devices, PreferenceRepository preferences, IdentityApi identity,
                        LearningApi learning, CatalogApi catalog, Channels channels, @Value("${lms.web-base-url}") String web) {
        this.notifications = notifications;
        this.devices = devices;
        this.preferences = preferences;
        this.identity = identity;
        this.learning = learning;
        this.catalog = catalog;
        this.channels = channels;
        this.web = web.replaceAll("/+$", "");
    }

    static String inr(long minor) {
        return NumberFormat.getCurrencyInstance(Locale.of("en", "IN")).format(minor / 100.0);
    }

    static String date(java.time.Instant t) {
        return t == null ? "" : DateTimeFormatter.ofPattern("d MMM yyyy").withZone(ZoneId.of("Asia/Kolkata")).format(t);
    }

    NotificationPreference prefs(UUID userId) {
        return preferences.findById(userId).orElseGet(() -> preferences.save(new NotificationPreference(userId)));
    }

    /** Idempotent on dedupeKey: a redelivered event never produces a second notification or email. */
    void notify(UUID userId, String type, String title, String body, String link, String dedupeKey, boolean email) {
        if (dedupeKey != null && notifications.existsByDedupeKey(dedupeKey)) return;
        UserSummary user = identity.findUser(userId).orElse(null);
        if (user == null || "DELETED".equals(user.status())) return;
        notifications.save(new Notification(Ids.newId(), userId, type, title, body, link, dedupeKey));
        NotificationPreference p = prefs(userId);
        if (email && p.emailEnabled) channels.email(user.email(), title, "Hi " + user.displayName() + ",\n\n" + body + (link == null ? "" : "\n\n" + web + link));
        if (p.pushEnabled) channels.push(devices.findByUserId(userId).stream().map(d -> d.token).toList(), title, body, link);
    }

    @ApplicationModuleListener
    void on(InstructorApproved e) {
        notify(e.userId(), "INSTRUCTOR_APPROVED", "You're approved to teach!", "Your instructor application was approved. Start creating your first course.",
                "/studio", "instr-approved:" + e.userId(), true);
    }

    @ApplicationModuleListener
    void on(InstructorRejected e) {
        notify(e.userId(), "INSTRUCTOR_REJECTED", "Instructor application update", "Your application was not approved: " + e.reason(),
                "/teach", "instr-rejected:" + e.userId() + ":" + e.reason().hashCode(), true);
    }

    @ApplicationModuleListener
    void on(CoursePublished e) {
        notify(e.instructorId(), "COURSE_PUBLISHED", "Course published", "'" + e.title() + "' is now live (version " + e.version() + ").",
                "/studio/courses/" + e.courseId(), "course-published:" + e.courseId() + ":" + e.version(), true);
    }

    @ApplicationModuleListener
    void on(CourseRejected e) {
        notify(e.instructorId(), "COURSE_REJECTED", "Course review: changes needed", "'" + e.title() + "' needs changes: " + e.reason(),
                "/studio/courses/" + e.courseId(), null, true);
    }

    @ApplicationModuleListener
    void on(CourseUnpublished e) {
        notify(e.instructorId(), "COURSE_UNPUBLISHED", "Course unpublished", "'" + e.title() + "' was unpublished: " + e.reason(),
                "/studio/courses/" + e.courseId(), null, true);
    }

    @ApplicationModuleListener
    void on(MediaAssetFailed e) {
        notify(e.ownerId(), "MEDIA_FAILED", "Upload could not be processed", e.reason(),
                e.courseId() == null ? "/studio" : "/studio/courses/" + e.courseId(), "media-failed:" + e.assetId(), false);
    }

    @ApplicationModuleListener
    void on(EnrollmentCreated e) {
        String title = catalog.findCourse(e.courseId()).map(CourseInfo::title).orElse("your course");
        notify(e.userId(), "ENROLLED", "You're enrolled in " + title, "Start learning whenever you're ready.", "/learn/" + e.courseId(),
                "enrolled:" + e.enrollmentId(), false);
    }

    @ApplicationModuleListener
    void on(OrderPaid e) {
        StringBuilder body = new StringBuilder("Thank you for your purchase. Order " + e.orderNumber() + "\n");
        e.lines().forEach(l -> body.append("\n - ").append(l.title()).append(": ").append(inr(l.finalPriceMinor())));
        body.append("\n\nTotal (incl. GST): ").append(inr(e.totalMinor()));
        notify(e.userId(), "ORDER_PAID", "Your receipt for order " + e.orderNumber(), body.toString(), "/account/orders/" + e.orderId(),
                "order-paid:" + e.orderId(), true);
    }

    @ApplicationModuleListener
    void on(PaymentFailed e) {
        if (e.reference() != PaymentReference.ORDER) return;
        notify(e.userId(), "PAYMENT_FAILED", "Payment unsuccessful", "Your payment could not be completed" + (e.reason() == null ? "." : ": " + e.reason())
                + " No money was taken for this order.", "/cart", "payment-failed:" + e.paymentId(), false);
    }

    @ApplicationModuleListener
    void on(RefundDecided e) {
        String body = switch (e.status()) {
            case "PROCESSED" -> "Your refund of " + inr(e.amountMinor()) + " has been processed. It may take 5-7 business days to appear.";
            case "REJECTED" -> "Your refund request was declined: " + e.note();
            default -> "Your refund could not be processed. Our team will contact you.";
        };
        notify(e.userId(), "REFUND_" + e.status(), "Refund update", body, "/account/orders/" + e.orderId(), "refund:" + e.refundId() + ":" + e.status(), true);
    }

    @ApplicationModuleListener
    void on(CertificateIssued e) {
        notify(e.userId(), "CERTIFICATE", "Congratulations! Certificate earned", "You completed '" + e.courseTitle() + "'. Certificate ID: " + e.serial(),
                "/certificates/" + e.serial(), "certificate:" + e.certificateId(), true);
    }

    @ApplicationModuleListener
    void on(SubmissionGraded e) {
        notify(e.userId(), "GRADED", "Assessment graded", "'" + e.assessmentTitle() + "': " + e.percent() + "% - " + (e.passed() ? "passed" : "not passed"),
                "/learn/" + e.courseId(), "graded:" + e.submissionId(), false);
    }

    @ApplicationModuleListener
    void on(AnnouncementPosted e) {
        for (UUID learner : learning.activeLearners(e.courseId(), 10_000))
            notify(learner, "ANNOUNCEMENT", e.courseTitle() + ": " + e.title(), "Your instructor posted an announcement.", "/learn/" + e.courseId(),
                    "announcement:" + e.announcementId() + ":" + learner, false);
    }

    @ApplicationModuleListener
    void on(ReviewPosted e) {
        notify(e.instructorId(), "REVIEW", "New " + e.rating() + "-star review", "A learner reviewed '" + e.courseTitle() + "'.",
                "/studio/courses/" + e.courseId(), "review:" + e.reviewId(), false);
    }

    @ApplicationModuleListener
    void on(SubscriptionActivated e) {
        notify(e.userId(), "SUBSCRIPTION_ACTIVE", "Subscription active", e.planName() + " is active until " + date(e.periodEnd()) + ".",
                "/account/subscription", "sub-active:" + e.subscriptionId() + ":" + e.periodEnd(), true);
    }

    @ApplicationModuleListener
    void on(SubscriptionRenewalDue e) {
        notify(e.userId(), "SUBSCRIPTION_RENEWAL", "Your subscription renews soon", e.planName() + " ends on " + date(e.periodEnd())
                + ". Renew to keep uninterrupted access.", "/account/subscription", "sub-renewal:" + e.subscriptionId() + ":" + e.periodEnd(), true);
    }

    @ApplicationModuleListener
    void on(SubscriptionPastDue e) {
        notify(e.userId(), "SUBSCRIPTION_PAST_DUE", "Subscription payment due", "Your subscription period ended. Renew before " + date(e.graceUntil())
                + " to keep access.", "/account/subscription", "sub-pastdue:" + e.subscriptionId() + ":" + e.graceUntil(), true);
    }

    @ApplicationModuleListener
    void on(SubscriptionEnded e) {
        notify(e.userId(), "SUBSCRIPTION_ENDED", "Subscription ended", "Your subscription has " + e.reason() + ". You can resubscribe anytime.",
                "/subscriptions", "sub-ended:" + e.subscriptionId(), true);
    }

    @ApplicationModuleListener
    void on(SubscriptionPaymentFailed e) {
        notify(e.userId(), "SUBSCRIPTION_PAYMENT_FAILED", "Subscription payment failed", "We couldn't process your subscription payment. Please try again.",
                "/account/subscription", null, true);
    }

    @ApplicationModuleListener
    void on(PayoutStatusChanged e) {
        notify(e.instructorId(), "PAYOUT_" + e.status(), "Payout " + e.status().toLowerCase(Locale.ROOT),
                "Payout of " + inr(e.amountMinor()) + " is " + e.status().toLowerCase(Locale.ROOT) + (e.reason() == null ? "." : ": " + e.reason()),
                "/studio/earnings", "payout:" + e.payoutId() + ":" + e.status(), true);
    }

    @ApplicationModuleListener
    void on(LearningReminderDue e) {
        if (!prefs(e.userId()).remindersEnabled) return;
        String title = catalog.findCourse(e.courseId()).map(CourseInfo::title).orElse("your course");
        notify(e.userId(), "REMINDER", "Keep going with " + title, "You're " + e.progressPercent() + "% through. Pick up where you left off.",
                "/learn/" + e.courseId(), "reminder:" + e.userId() + ":" + e.courseId() + ":" + java.time.LocalDate.now(), true);
    }

    @ApplicationModuleListener
    void on(UserAccountDeleted e) {
        devices.deleteByUserId(e.userId());
        notifications.deleteByUserId(e.userId());
    }
}
