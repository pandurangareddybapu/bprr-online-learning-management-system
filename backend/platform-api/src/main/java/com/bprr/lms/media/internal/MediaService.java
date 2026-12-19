package com.bprr.lms.media.internal;

import com.bprr.lms.media.*;
import com.bprr.lms.media.contracts.FileSignatures;
import com.bprr.lms.media.contracts.MediaJobRequest;
import com.bprr.lms.media.contracts.MediaJobResult;
import com.bprr.lms.media.contracts.MediaJobType;
import com.bprr.lms.media.internal.messaging.MediaJobPublisher;
import com.bprr.lms.media.internal.messaging.MediaResultHandler;
import com.bprr.lms.media.internal.storage.ObjectStorage;
import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.domain.Ids;
import com.bprr.lms.shared.error.ApiException;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
class MediaService implements MediaApi, MediaResultHandler {
    private static final Logger log = LoggerFactory.getLogger(MediaService.class);

    /** Allowed declared content types and file extensions per media kind (validated again by signature after upload). */
    static final Map<MediaKind, Map<String, Set<String>>> ALLOWED = Map.of(
            MediaKind.VIDEO, Map.of("video/mp4", Set.of("mp4", "m4v"), "video/quicktime", Set.of("mov"),
                    "video/webm", Set.of("webm"), "video/x-matroska", Set.of("mkv")),
            MediaKind.IMAGE, Map.of("image/jpeg", Set.of("jpg", "jpeg"), "image/png", Set.of("png"), "image/webp", Set.of("webp")),
            MediaKind.DOCUMENT, Map.of("application/pdf", Set.of("pdf"), "application/zip", Set.of("zip"),
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document", Set.of("docx"),
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation", Set.of("pptx"),
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", Set.of("xlsx")),
            MediaKind.SUBTITLE, Map.of("text/vtt", Set.of("vtt")));

    private final MediaAssetRepository assets;
    private final UploadSessionRepository sessions;
    private final ProcessingJobRepository jobs;
    private final RenditionRepository renditions;
    private final SubtitleRepository subtitles;
    private final ObjectStorage storage;
    private final MediaJobPublisher publisher;
    private final PlaybackTokens tokens;
    private final MediaProperties props;
    private final ApplicationEventPublisher events;
    private final Auditor auditor;
    private final MeterRegistry meters;
    private final String publicBaseUrl;

    MediaService(MediaAssetRepository assets, UploadSessionRepository sessions, ProcessingJobRepository jobs, RenditionRepository renditions,
                 SubtitleRepository subtitles, ObjectStorage storage, MediaJobPublisher publisher, PlaybackTokens tokens, MediaProperties props,
                 ApplicationEventPublisher events, Auditor auditor, MeterRegistry meters, @Value("${lms.public-base-url}") String publicBaseUrl) {
        this.assets = assets;
        this.sessions = sessions;
        this.jobs = jobs;
        this.renditions = renditions;
        this.subtitles = subtitles;
        this.storage = storage;
        this.publisher = publisher;
        this.tokens = tokens;
        this.props = props;
        this.events = events;
        this.auditor = auditor;
        this.meters = meters;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
    }

    static MediaAssetInfo info(MediaAsset a) {
        return new MediaAssetInfo(a.getId(), a.getOwnerId(), a.getCourseId(), a.getKind(), a.getStatus().name(), a.getOriginalFilename(),
                a.getContentType(), a.getSizeBytes(), a.durationWholeSeconds(), a.getFailureReason());
    }

    // ---------------------------------------------------------------- upload sessions

    @Override
    public UploadSessionView createUploadSession(UUID ownerId, UUID courseId, MediaKind kind, String filename, String contentType, long sizeBytes) {
        String safeName = sanitizeFilename(filename);
        String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT).split(";")[0].trim();
        Set<String> exts = ALLOWED.get(kind).get(type);
        if (exts == null) throw ApiException.badRequest("unsupported_media_type", "Content type " + type + " is not allowed for " + kind);
        String ext = safeName.contains(".") ? safeName.substring(safeName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        if (!exts.contains(ext)) throw ApiException.badRequest("extension_mismatch", "File extension ." + ext + " does not match " + type);
        long max = kind == MediaKind.VIDEO ? props.maxVideoBytes() : props.maxFileBytes();
        if (sizeBytes <= 0 || sizeBytes > max) throw ApiException.badRequest("file_too_large", "File size must be between 1 byte and " + max + " bytes");
        if (assets.usedBytes(ownerId) + sizeBytes > props.instructorQuotaBytes())
            throw ApiException.rule("quota_exceeded", "Storage quota exceeded");

        MediaAsset asset = assets.save(new MediaAsset(ownerId, courseId, kind, safeName, type, sizeBytes));
        String uploadId = storage.createMultipartUpload(asset.getSourceKey(), type);
        long partSize = props.partSizeBytes();
        int totalParts = (int) Math.max(1, (sizeBytes + partSize - 1) / partSize);
        if (totalParts > 10_000) throw ApiException.badRequest("too_many_parts", "File requires more than 10,000 parts");
        UploadSession s = sessions.save(new UploadSession(asset.getId(), ownerId, uploadId, partSize, totalParts,
                Instant.now().plus(props.uploadSessionTtl())));
        auditor.record("media.upload_started", "media_asset", asset.getId(), kind + " " + sizeBytes + " bytes");
        return view(s, asset);
    }

    private static UploadSessionView view(UploadSession s, MediaAsset a) {
        return new UploadSessionView(s.getId(), s.getAssetId(), a.getKind(), s.getStatus().name(), s.getPartSize(), s.getTotalParts(),
                a.getSizeBytes(), s.getExpiresAt());
    }

    UploadSession ownedSession(UUID sessionId, UUID userId) {
        UploadSession s = sessions.findById(sessionId).orElseThrow(() -> ApiException.notFound("Upload session", sessionId));
        if (!s.getOwnerId().equals(userId)) throw ApiException.notFound("Upload session", sessionId);
        return s;
    }

    @Transactional(readOnly = true)
    StudioMediaController.SessionStatus sessionStatus(UUID sessionId, UUID userId) {
        UploadSession s = ownedSession(sessionId, userId);
        MediaAsset a = assets.getReferenceById(s.getAssetId());
        List<ObjectStorage.Part> parts = s.getStatus() == UploadSession.Status.ACTIVE
                ? storage.listParts(a.getSourceKey(), s.getStorageUploadId()) : List.of();
        return new StudioMediaController.SessionStatus(view(s, a), parts.stream().map(ObjectStorage.Part::partNumber).toList());
    }

    @Transactional(readOnly = true)
    List<StudioMediaController.PartUrl> presignParts(UUID sessionId, UUID userId, List<Integer> partNumbers) {
        UploadSession s = ownedSession(sessionId, userId);
        if (!s.isActive(Instant.now())) throw ApiException.rule("session_inactive", "Upload session is " + s.getStatus() + " or expired");
        MediaAsset a = assets.getReferenceById(s.getAssetId());
        return partNumbers.stream().distinct().map(n -> {
            if (n < 1 || n > s.getTotalParts()) throw ApiException.badRequest("invalid_part", "Part number " + n + " is out of range");
            return new StudioMediaController.PartUrl(n, storage.presignUploadPart(a.getSourceKey(), s.getStorageUploadId(), n, props.presignTtl()));
        }).toList();
    }

    MediaAssetInfo complete(UUID sessionId, UUID userId) {
        UploadSession s = ownedSession(sessionId, userId);
        MediaAsset a = assets.findById(s.getAssetId()).orElseThrow();
        if (s.getStatus() == UploadSession.Status.COMPLETED) return info(a); // idempotent completion
        if (!s.isActive(Instant.now())) throw ApiException.rule("session_inactive", "Upload session is " + s.getStatus() + " or expired");

        List<ObjectStorage.Part> parts = storage.listParts(a.getSourceKey(), s.getStorageUploadId());
        if (parts.size() != s.getTotalParts())
            throw ApiException.rule("upload_incomplete", "Uploaded " + parts.size() + " of " + s.getTotalParts() + " parts");
        storage.completeMultipartUpload(a.getSourceKey(), s.getStorageUploadId(), parts);
        s.complete();

        long actual = storage.size(a.getSourceKey()).orElse(-1L);
        Optional<String> detected = FileSignatures.detect(storage.readHead(a.getSourceKey(), 64));
        String rejection = null;
        if (actual != a.getSizeBytes()) rejection = "Uploaded size " + actual + " does not match declared size " + a.getSizeBytes();
        else if (detected.isEmpty() || !FileSignatures.compatible(a.getContentType(), detected.get()))
            rejection = "File content does not match declared type " + a.getContentType();
        if (rejection != null) {
            a.fail(rejection);
            storage.deletePrefix(a.getSourceKey());
            auditor.record("media.upload_rejected", "media_asset", a.getId(), rejection);
            events.publishEvent(new MediaAssetFailed(a.getId(), a.getOwnerId(), a.getCourseId(), a.getKind(), rejection));
            meters.counter("lms.media.uploads", "result", "rejected").increment();
            return info(a);
        }
        a.processing(detected.get());
        enqueue(a);
        meters.counter("lms.media.uploads", "result", "accepted", "kind", a.getKind().name()).increment();
        return info(a);
    }

    void abort(UUID sessionId, UUID userId) {
        UploadSession s = ownedSession(sessionId, userId);
        if (s.getStatus() != UploadSession.Status.ACTIVE) return;
        MediaAsset a = assets.findById(s.getAssetId()).orElseThrow();
        storage.abortMultipartUpload(a.getSourceKey(), s.getStorageUploadId());
        s.abort();
        a.delete();
    }

    private void enqueue(MediaAsset a) {
        MediaJobType type = a.getKind() == MediaKind.VIDEO ? MediaJobType.TRANSCODE_VIDEO : MediaJobType.SCAN_FILE;
        ProcessingJob job = jobs.save(new ProcessingJob(a.getId(), type, props.jobMaxAttempts()));
        events.publishEvent(new MediaJobQueued(job.getId()));
    }

    /** Dispatches committed jobs to the broker. Backed by the event publication registry, so it is retried if the broker is down. */
    @ApplicationModuleListener
    void dispatch(MediaJobQueued event) {
        ProcessingJob job = jobs.findById(event.jobId()).orElse(null);
        if (job == null || job.getStatus() != ProcessingJob.Status.QUEUED) return;
        MediaAsset a = assets.findById(job.getAssetId()).orElseThrow();
        publisher.publish(new MediaJobRequest(MediaJobRequest.CURRENT_SCHEMA, job.getId(), job.getAttempts(), a.getId(), job.getJobType(),
                a.getSourceKey(), a.getContentType(), a.hlsPrefix()));
        jobs.markDispatched(job.getId(), job.getAttempts(), Instant.now());
    }

    // ---------------------------------------------------------------- worker results

    @Override
    public void apply(MediaJobResult r) {
        ProcessingJob job = jobs.findById(r.jobId()).orElse(null);
        if (job == null) {
            log.warn("Result for unknown job {}", r.jobId());
            return;
        }
        if (job.isFinal() || r.attempt() != job.getAttempts()) {
            log.info("Ignoring duplicate/stale result for job {} attempt {}", r.jobId(), r.attempt());
            return;
        }
        MediaAsset a = assets.findById(job.getAssetId()).orElseThrow();
        if (a.getStatus() == MediaAsset.Status.DELETED) {
            job.succeeded();
            return;
        }
        if (r.status() == MediaJobResult.Status.SUCCEEDED) {
            renditions.deleteByAssetId(a.getId());
            if (r.renditions() != null) r.renditions().forEach(x -> renditions.save(new Rendition(Ids.newId(), a.getId(), x.name(), x.width(),
                    x.height(), x.videoBitrateKbps(), x.audioBitrateKbps(), x.playlistKey())));
            var p = r.probe();
            a.ready(p == null ? null : BigDecimal.valueOf(p.durationSeconds()), p == null ? null : p.width(), p == null ? null : p.height(),
                    p == null ? null : p.videoCodec(), p == null ? null : p.audioCodec(), r.masterPlaylistKey(), r.thumbnailKey());
            job.succeeded();
            meters.counter("lms.media.jobs", "result", "succeeded", "type", job.getJobType().name()).increment();
            events.publishEvent(new MediaAssetReady(a.getId(), a.getOwnerId(), a.getCourseId(), a.getKind(), a.durationWholeSeconds()));
        } else {
            boolean retrying = job.failed(r.retryable(), r.errorCode(), r.errorMessage());
            meters.counter("lms.media.jobs", "result", retrying ? "retry" : "failed", "type", job.getJobType().name()).increment();
            if (!retrying) {
                String reason = r.errorCode() + ": " + Objects.requireNonNullElse(r.errorMessage(), "processing failed");
                a.fail(reason);
                events.publishEvent(new MediaAssetFailed(a.getId(), a.getOwnerId(), a.getCourseId(), a.getKind(), reason));
            }
        }
    }

    @Scheduled(fixedDelayString = "PT30S", initialDelayString = "PT20S")
    void requeueDueRetries() {
        Instant now = Instant.now();
        for (ProcessingJob job : jobs.findTop50ByStatusAndNextAttemptAtBefore(ProcessingJob.Status.RETRY_SCHEDULED, now)) {
            job.requeue();
            events.publishEvent(new MediaJobQueued(job.getId()));
        }
        // Worker crash safety net: dispatched jobs without any result for 3h are treated as a retryable failure.
        for (ProcessingJob job : jobs.findTop50ByStatusAndDispatchedAtBefore(ProcessingJob.Status.DISPATCHED, now.minus(Duration.ofHours(3)))) {
            MediaAsset a = assets.findById(job.getAssetId()).orElseThrow();
            apply(MediaJobResult.failure(new MediaJobRequest(1, job.getId(), job.getAttempts(), a.getId(), job.getJobType(), a.getSourceKey(),
                    a.getContentType(), a.hlsPrefix()), true, "timeout", "No result from worker within 3 hours"));
        }
    }

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT1M")
    void expireUploadSessions() {
        for (UploadSession s : sessions.findTop100ByStatusAndExpiresAtBefore(UploadSession.Status.ACTIVE, Instant.now())) {
            assets.findById(s.getAssetId()).ifPresent(a -> {
                storage.abortMultipartUpload(a.getSourceKey(), s.getStorageUploadId());
                a.delete();
            });
            s.expire();
        }
    }

    MediaAssetInfo retry(UUID assetId, UUID userId, boolean admin) {
        MediaAsset a = ownedAsset(assetId, userId, admin);
        if (a.getStatus() != MediaAsset.Status.FAILED || a.getDetectedType() == null)
            throw ApiException.rule("not_retryable", "Only processing failures can be retried");
        a.processing(a.getDetectedType());
        enqueue(a);
        return info(a);
    }

    // ---------------------------------------------------------------- queries & playback

    MediaAsset ownedAsset(UUID assetId, UUID userId, boolean admin) {
        MediaAsset a = assets.findById(assetId).orElseThrow(() -> ApiException.notFound("Media asset", assetId));
        if (!admin && !a.getOwnerId().equals(userId)) throw ApiException.notFound("Media asset", assetId);
        return a;
    }

    @Transactional(readOnly = true)
    StudioMediaController.AssetDetail detail(UUID assetId, UUID userId, boolean admin) {
        MediaAsset a = ownedAsset(assetId, userId, admin);
        var job = jobs.findFirstByAssetIdOrderByCreatedAtDesc(assetId).orElse(null);
        return new StudioMediaController.AssetDetail(info(a), job == null ? null : job.getStatus().name(), job == null ? 0 : job.getAttempts(),
                job == null ? null : job.getLastError(), a.getWidth(), a.getHeight(),
                renditions.findByAssetIdOrderByHeightAsc(assetId).stream().map(Rendition::getName).toList(),
                subtitles.findByAssetId(assetId).stream().map(Subtitle::getLanguage).toList());
    }

    void attachSubtitle(UUID videoAssetId, UUID subtitleAssetId, String language, String label, boolean isDefault, UUID userId) {
        MediaAsset video = ownedAsset(videoAssetId, userId, false);
        MediaAsset sub = ownedAsset(subtitleAssetId, userId, false);
        if (video.getKind() != MediaKind.VIDEO || sub.getKind() != MediaKind.SUBTITLE || sub.getStatus() != MediaAsset.Status.READY)
            throw ApiException.rule("invalid_subtitle", "Subtitle must be a READY WebVTT asset attached to a video");
        subtitles.findByAssetIdAndLanguage(videoAssetId, language).ifPresent(subtitles::delete);
        subtitles.flush();
        subtitles.save(new Subtitle(videoAssetId, language, label, sub.getSourceKey(), isDefault));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MediaAssetInfo> find(UUID assetId) {
        return assets.findById(assetId).map(MediaService::info);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, MediaAssetInfo> findAll(Collection<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        return assets.findByIdIn(new HashSet<>(ids)).stream().map(MediaService::info).collect(Collectors.toMap(MediaAssetInfo::id, Function.identity()));
    }

    @Override
    @Transactional(readOnly = true)
    public PlaybackGrant issuePlayback(UUID assetId, UUID userId) {
        MediaAsset a = assets.findById(assetId).orElseThrow(() -> ApiException.notFound("Media asset", assetId));
        if (a.getKind() != MediaKind.VIDEO || a.getStatus() != MediaAsset.Status.READY || a.getHlsMasterKey() == null)
            throw ApiException.rule("media_not_ready", "Video is not ready for playback");
        Instant exp = Instant.now().plus(props.playbackTokenTtl());
        String token = tokens.issue(assetId, userId, exp);
        String base = publicBaseUrl + "/media/hls/" + assetId;
        var captions = subtitles.findByAssetId(assetId).stream().map(s -> new PlaybackGrant.Caption(s.getLanguage(), s.getLabel(),
                base + "/captions/" + s.getLanguage() + ".vtt?token=" + token, s.isDefault())).toList();
        meters.counter("lms.playback.grants").increment();
        return new PlaybackGrant(assetId, base + "/master.m3u8?token=" + token,
                a.getThumbnailKey() == null ? null : publicImageUrl(assetId), exp, a.durationWholeSeconds(), captions);
    }

    @Override
    @Transactional(readOnly = true)
    public String presignDownload(UUID assetId, Duration ttl) {
        MediaAsset a = assets.findById(assetId).orElseThrow(() -> ApiException.notFound("Media asset", assetId));
        if (a.getStatus() != MediaAsset.Status.READY || a.getKind() == MediaKind.VIDEO)
            throw ApiException.rule("media_not_ready", "Resource is not available for download");
        return storage.presignGet(a.getSourceKey(), ttl, a.getOriginalFilename());
    }

    @Override
    public String publicImageUrl(UUID assetId) {
        return publicBaseUrl + "/media/public/" + assetId;
    }

    @Override
    public void retire(UUID assetId) {
        assets.findById(assetId).ifPresent(a -> {
            if (a.getStatus() == MediaAsset.Status.DELETED) return;
            a.delete();
            storage.deletePrefix(a.getSourceKey());
            storage.deletePrefix(a.hlsPrefix());
            auditor.record("media.retired", "media_asset", assetId, null);
        });
    }

    @Transactional(readOnly = true)
    Optional<PlaybackTokens.Claims> verifyToken(UUID assetId, String token) {
        return tokens.verify(token, Instant.now()).filter(c -> c.assetId().equals(assetId));
    }

    @Transactional(readOnly = true)
    Optional<String> hlsKey(UUID assetId, String relativePath) {
        return assets.findById(assetId).filter(a -> a.getStatus() == MediaAsset.Status.READY).map(a -> a.hlsPrefix() + relativePath);
    }

    @Transactional(readOnly = true)
    Optional<String> captionKey(UUID assetId, String language) {
        return subtitles.findByAssetIdAndLanguage(assetId, language).map(Subtitle::getStorageKey);
    }

    /** Storage key served publicly: READY images, or the poster thumbnail of a READY video. */
    @Transactional(readOnly = true)
    Optional<String> publicImageKey(UUID assetId) {
        return assets.findById(assetId).filter(a -> a.getStatus() == MediaAsset.Status.READY).map(a -> switch (a.getKind()) {
            case IMAGE -> a.getSourceKey();
            case VIDEO -> a.getThumbnailKey();
            default -> null;
        });
    }

    @Transactional(readOnly = true)
    List<ProcessingJob> jobsByStatus(ProcessingJob.Status status) {
        return jobs.findAll().stream().filter(j -> j.getStatus() == status).limit(200).toList();
    }

    static String sanitizeFilename(String name) {
        if (name == null || name.isBlank()) throw ApiException.badRequest("invalid_filename", "Filename is required");
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (base.isEmpty() || base.length() > 200) throw ApiException.badRequest("invalid_filename", "Invalid filename");
        return base;
    }
}
