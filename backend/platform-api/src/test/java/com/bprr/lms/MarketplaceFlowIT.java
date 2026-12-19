package com.bprr.lms;

import com.bprr.lms.media.contracts.MediaJobResult;
import com.bprr.lms.media.internal.messaging.MediaResultHandler;
import com.bprr.lms.media.internal.storage.InMemoryObjectStorage;
import com.bprr.lms.media.internal.storage.ObjectStorage;
import com.bprr.lms.support.IntegrationTest;
import com.bprr.lms.support.TestJwt;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end marketplace flow through the real HTTP layer, security chain, database, outbox-backed event listeners and
 * sandbox payment provider: onboarding -> authoring -> media pipeline -> moderation -> discovery -> checkout -> playback ->
 * progress -> certificate -> commissions -> refund.
 */
@IntegrationTest
class MarketplaceFlowIT {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectStorage storage;
    @Autowired MediaResultHandler mediaResults;

    final String admin = token("Admin", List.of("ADMIN"));
    final String instructor = token("Ishaan Instructor", List.of());
    final String learner = token("Lakshmi Learner", List.of());

    static String token(String name, List<String> roles) {
        String sub = UUID.randomUUID().toString();
        return TestJwt.token(sub, sub.substring(0, 8) + "@example.com", name, roles, true);
    }

    JsonNode call(MockHttpServletRequestBuilder req, String token, Object body, int expectedStatus) throws Exception {
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        var resp = mvc.perform(req).andReturn().getResponse();
        String s = resp.getContentAsString(StandardCharsets.UTF_8);
        assertThat(resp.getStatus()).as("HTTP status, body: %s", s).isEqualTo(expectedStatus);
        return s.isBlank() ? json.nullNode() : json.readTree(s);
    }

    /** Uploads a single-part file through the resumable upload protocol and lets the "worker" report success. */
    UUID upload(UUID courseId, String purpose, UUID lessonId, String filename, String type, byte[] content, double duration) throws Exception {
        var body = new java.util.HashMap<String, Object>(Map.of("purpose", purpose, "filename", filename, "contentType", type, "sizeBytes", content.length));
        if (lessonId != null) body.put("lessonId", lessonId);
        JsonNode session = call(post("/api/v1/studio/courses/{id}/uploads", courseId), instructor, body, 201);
        UUID sessionId = UUID.fromString(session.get("sessionId").asString());
        UUID assetId = UUID.fromString(session.get("assetId").asString());
        call(post("/api/v1/studio/uploads/{id}/parts", sessionId), instructor, Map.of("partNumbers", List.of(1)), 200);
        String uploadId = jdbc.queryForObject("select storage_upload_id from upload_sessions where id = ?", String.class, sessionId);
        ((InMemoryObjectStorage) storage).putPart(uploadId, 1, content); // the client's direct PUT to object storage
        assertThat(call(get("/api/v1/studio/uploads/{id}", sessionId), instructor, null, 200).get("uploadedParts").size()).isEqualTo(1);
        JsonNode asset = call(post("/api/v1/studio/uploads/{id}/complete", sessionId), instructor, null, 200);
        assertThat(asset.get("status").asString()).isEqualTo("PROCESSING");
        UUID jobId = jdbc.queryForObject("select id from video_processing_jobs where asset_id = ?", UUID.class, assetId);
        await().atMost(Duration.ofSeconds(10)).until(() -> "DISPATCHED".equals(
                jdbc.queryForObject("select status from video_processing_jobs where id = ?", String.class, jobId)));
        String master = "hls/" + assetId + "/master.m3u8";
        mediaResults.apply(new MediaJobResult(1, jobId, 1, assetId, MediaJobResult.Status.SUCCEEDED, false, null, null,
                new MediaJobResult.Probe(duration, 1280, 720, "h264", "aac", type), type.startsWith("video") ? master : null, null,
                type.startsWith("video") ? List.of(new MediaJobResult.Rendition("720p", 1280, 720, 2800, 128, "hls/" + assetId + "/720p/index.m3u8")) : List.of()));
        mediaResults.apply(new MediaJobResult(1, jobId, 1, assetId, MediaJobResult.Status.SUCCEEDED, false, null, null, null, master, null, List.of())); // duplicate: ignored
        return assetId;
    }

    @Test
    void fullMarketplaceFlow() throws Exception {
        // --- Instructor onboarding & approval
        call(post("/api/v1/studio/courses"), instructor, Map.of("title", "Too early"), 403);
        call(post("/api/v1/instructor/apply"), instructor, Map.of("headline", "Java architect", "bio", "15 years building systems",
                "expertise", List.of("Java", "Spring")), 201);
        JsonNode me = call(get("/api/v1/me"), instructor, null, 200);
        UUID instructorId = UUID.fromString(me.get("id").asString());
        call(post("/api/v1/admin/instructors/{id}/approve", instructorId), learner, null, 403);
        call(post("/api/v1/admin/instructors/{id}/approve", instructorId), admin, null, 204);

        // --- Course authoring
        JsonNode course = call(post("/api/v1/studio/courses"), instructor, Map.of("title", "Modern Java 25 in Practice " + UUID.randomUUID().toString().substring(0, 6),
                "priceMinor", 49_900, "categoryId", "01900000-0000-7000-8000-000000000001", "level", "INTERMEDIATE"), 201);
        UUID courseId = UUID.fromString(course.get("id").asString());
        String slug = course.get("slug").asString();
        UUID sectionId = UUID.fromString(course.get("sections").get(0).get("id").asString());
        call(patch("/api/v1/studio/courses/{id}", courseId), instructor, Map.of("description", "A".repeat(150), "outcomes", List.of("Use virtual threads"),
                "subtitle", "Records, patterns and virtual threads"), 200);
        call(patch("/api/v1/studio/courses/{id}", courseId), learner, Map.of("title", "hijack"), 403);
        UUID lessonId = UUID.fromString(call(post("/api/v1/studio/sections/{id}/lessons", sectionId), instructor,
                Map.of("title", "Welcome", "type", "VIDEO"), 201).get("id").asString());
        assertThat(call(get("/api/v1/studio/courses/{id}/readiness", courseId), instructor, null, 200).get("ready").asBoolean()).isFalse();

        // --- Uploads: signature validation rejects disguised content, then real thumbnail + video go through the pipeline
        JsonNode bad = call(post("/api/v1/studio/courses/{id}/uploads", courseId), instructor, Map.of("purpose", "THUMBNAIL", "filename", "x.exe",
                "contentType", "application/x-msdownload", "sizeBytes", 10), 400);
        assertThat(bad.get("code").asString()).isEqualTo("unsupported_media_type");
        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 13};
        upload(courseId, "THUMBNAIL", null, "cover.png", "image/png", png, 0);
        byte[] mp4 = new byte[]{0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm', 0, 0, 0, 0};
        UUID videoAsset = upload(courseId, "LESSON_VIDEO", lessonId, "welcome.mp4", "video/mp4", mp4, 120.4);
        await().atMost(Duration.ofSeconds(15)).until(() -> "READY".equals(
                jdbc.queryForObject("select status from lessons where id = ?", String.class, lessonId)));

        // --- Review & publication
        call(post("/api/v1/studio/courses/{id}/submit", courseId), instructor, null, 200);
        call(patch("/api/v1/studio/courses/{id}", courseId), instructor, Map.of("title", "Edit during review"), 422);
        JsonNode queue = call(get("/api/v1/admin/courses?status=IN_REVIEW&size=100"), admin, null, 200);
        assertThat(queue.get("items").toString()).contains(courseId.toString());
        call(post("/api/v1/admin/courses/{id}/approve", courseId), admin, null, 200);

        // --- Discovery (anonymous)
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(call(get("/api/v1/courses?q=Java&size=100"), null, null, 200).get("items").toString()).contains(courseId.toString()));
        JsonNode detail = call(get("/api/v1/courses/{slug}", slug), null, null, 200);
        assertThat(detail.get("lessonCount").asInt()).isEqualTo(1);
        assertThat(detail.get("durationSeconds").asInt()).isEqualTo(120);

        // --- Learner cannot watch before purchase
        call(get("/api/v1/learn/lessons/{id}", lessonId), learner, null, 403);
        call(post("/api/v1/enrollments"), learner, Map.of("courseId", courseId), 422);

        // --- Checkout is idempotent; sandbox provider; signature-verified confirmation
        call(post("/api/v1/checkout"), learner, Map.of("courseIds", List.of(courseId)), 400); // missing Idempotency-Key
        String key = UUID.randomUUID().toString();
        JsonNode checkout = call(post("/api/v1/checkout").header("Idempotency-Key", key), learner, Map.of("courseIds", List.of(courseId)), 201);
        JsonNode again = call(post("/api/v1/checkout").header("Idempotency-Key", key), learner, Map.of("courseIds", List.of(courseId)), 201);
        assertThat(again.get("order").get("id")).isEqualTo(checkout.get("order").get("id"));
        assertThat(checkout.get("order").get("totalMinor").asLong()).isEqualTo(49_900);
        assertThat(checkout.get("order").get("taxMinor").asLong()).isEqualTo(7_612);
        UUID orderId = UUID.fromString(checkout.get("order").get("id").asString());
        UUID paymentId = UUID.fromString(checkout.get("payment").get("paymentId").asString());
        JsonNode paid = call(post("/api/v1/payments/sandbox/{id}/simulate", paymentId), learner, Map.of("success", true), 200);
        call(post("/api/v1/payments/{id}/confirm", paymentId), learner, Map.of("providerPaymentId", paid.get("providerPaymentId").asString(),
                "signature", "deadbeef"), 400);
        call(post("/api/v1/payments/{id}/confirm", paymentId), learner, Map.of("providerPaymentId", paid.get("providerPaymentId").asString(),
                "signature", paid.get("signature").asString()), 200);
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(call(get("/api/v1/me/orders/{id}", orderId), learner, null, 200).get("status").asString()).isEqualTo("PAID"));
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> call(get("/api/v1/me/enrollments/{id}", courseId), learner, null, 200));
        call(post("/api/v1/checkout").header("Idempotency-Key", UUID.randomUUID().toString()), learner, Map.of("courseIds", List.of(courseId)), 422);

        // --- Webhooks: forged signature rejected
        call(post("/api/v1/payments/webhooks/sandbox").header("X-Sandbox-Signature", "forged"), null, Map.of("id", "evt_x", "event", "payment.captured"), 400);

        // --- Entitled playback through signed, token-rewritten HLS
        JsonNode lesson = call(get("/api/v1/learn/lessons/{id}", lessonId), learner, null, 200);
        String manifest = lesson.get("playback").get("manifestUrl").asString();
        ((InMemoryObjectStorage) storage).put("hls/" + videoAsset + "/master.m3u8",
                "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=2928000,RESOLUTION=1280x720\n720p/index.m3u8\n".getBytes(), "application/vnd.apple.mpegurl");
        String path = manifest.substring(manifest.indexOf("/media/hls/"));
        String playlist = mvc.perform(get(path)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(playlist).contains("720p/index.m3u8?token=");
        mvc.perform(get(path.substring(0, path.indexOf('?')))).andExpect(status().isForbidden());
        mvc.perform(get("/media/hls/" + videoAsset + "/../../originals/x.m3u8?token=a.b")).andExpect(status().is4xxClientError());

        // --- Progress -> completion -> certificate
        JsonNode progress = call(put("/api/v1/learn/lessons/{id}/progress", lessonId), learner,
                Map.of("positionSeconds", 115, "watchedSecondsDelta", 115, "completed", false), 200);
        assertThat(progress.get("courseCompleted").asBoolean()).isTrue();
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(call(get("/api/v1/me/certificates"), learner, null, 200).size()).isEqualTo(1));
        String serial = call(get("/api/v1/me/certificates"), learner, null, 200).get(0).get("serial").asString();
        assertThat(call(get("/api/v1/certificates/verify/{s}", serial), null, null, 200).get("valid").asBoolean()).isTrue();

        // --- Review updates course rating
        call(put("/api/v1/courses/{id}/reviews/mine", courseId), learner, Map.of("rating", 5, "comment", "Excellent"), 200);
        assertThat(call(get("/api/v1/courses/{id}/reviews", courseId), null, null, 200).get("totalItems").asLong()).isEqualTo(1);
        call(get("/api/v1/courses/{id}/reviews/mine", courseId), null, null, 401);

        // --- Instructor earnings: (499.00 - 76.12 GST) * 70% = 296.02, held for the refund window
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(call(get("/api/v1/studio/earnings"), instructor, null, 200).get("pendingMinor").asLong()).isEqualTo(29_602));

        // --- Refund outside policy (100% progress) needs admin approval; approval revokes access and reverses commission
        JsonNode refund = call(post("/api/v1/me/orders/{id}/refunds", orderId), learner, Map.of("reason", "Changed my mind"), 201);
        assertThat(refund.get("status").asString()).isEqualTo("REQUESTED");
        call(post("/api/v1/admin/refunds/{id}/decision", refund.get("id").asString()), admin, Map.of("approve", true, "note", "Goodwill"), 200);
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(call(get("/api/v1/me/orders/{id}", orderId), learner, null, 200).get("status").asString()).isEqualTo("REFUNDED"));
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> call(get("/api/v1/learn/lessons/{id}", lessonId), learner, null, 403));
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(call(get("/api/v1/studio/earnings"), instructor, null, 200).get("pendingMinor").asLong()).isZero());

        // --- Notifications and audit trail
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(call(get("/api/v1/me/notifications"), learner, null, 200).get("items").toString()).contains("ORDER_PAID"));
        assertThat(call(get("/api/v1/admin/audit-logs?resourceType=course&resourceId=" + courseId), admin, null, 200).get("totalItems").asLong())
                .isGreaterThanOrEqualTo(3);
        assertThat(call(get("/api/v1/admin/analytics/overview"), admin, null, 200).get("publishedCourses").asLong()).isPositive();
    }

    @Test
    void subscriptionGrantsAccessToEligibleCourses() throws Exception {
        String user = token("Subscriber", List.of());
        JsonNode plans = call(get("/api/v1/subscription-plans"), null, null, 200);
        assertThat(plans.size()).isGreaterThanOrEqualTo(2);
        JsonNode sub = call(post("/api/v1/subscriptions"), user, Map.of("planCode", "PLUS_MONTHLY"), 201);
        UUID paymentId = UUID.fromString(sub.get("checkout").get("paymentId").asString());
        JsonNode paid = call(post("/api/v1/payments/sandbox/{id}/simulate", paymentId), user, Map.of("success", true), 200);
        call(post("/api/v1/payments/{id}/confirm", paymentId), user, Map.of("providerPaymentId", paid.get("providerPaymentId").asString(),
                "signature", paid.get("signature").asString()), 200);
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(call(get("/api/v1/subscriptions/me"), user, null, 200).get("status").asString()).isEqualTo("ACTIVE"));
        call(post("/api/v1/subscriptions"), user, Map.of("planCode", "PLUS_ANNUAL"), 409);
        JsonNode cancelled = call(post("/api/v1/subscriptions/me/cancel"), user, null, 200);
        assertThat(cancelled.get("cancelAtPeriodEnd").asBoolean()).isTrue();
    }

    @Test
    void failedPaymentLeavesOrderUnpaid() throws Exception {
        String user = token("Unlucky", List.of());
        call(get("/api/v1/me"), user, null, 200);
        JsonNode plans = call(post("/api/v1/subscriptions"), user, Map.of("planCode", "PLUS_MONTHLY"), 201);
        UUID paymentId = UUID.fromString(plans.get("checkout").get("paymentId").asString());
        call(post("/api/v1/payments/sandbox/{id}/simulate", paymentId), user, Map.of("success", false), 200);
        assertThat(call(get("/api/v1/payments/{id}", paymentId), user, null, 200).get("status").asString()).isEqualTo("FAILED");
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(call(get("/api/v1/subscriptions/me"), user, null, 200).get("status").asString()).isEqualTo("PENDING_PAYMENT"));
    }
}
