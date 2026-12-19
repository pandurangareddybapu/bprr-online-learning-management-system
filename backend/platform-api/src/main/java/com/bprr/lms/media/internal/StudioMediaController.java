package com.bprr.lms.media.internal;

import com.bprr.lms.media.MediaAssetInfo;
import com.bprr.lms.media.PlaybackGrant;
import com.bprr.lms.media.UploadSessionView;
import com.bprr.lms.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Resumable multipart upload protocol:
 * 1. POST /api/v1/studio/courses/{courseId}/uploads (catalog module, verifies ownership) -> session
 * 2. POST .../uploads/{id}/parts  -> presigned PUT URLs; client PUTs each chunk directly to object storage
 * 3. GET  .../uploads/{id}        -> parts already stored (resume after interruption)
 * 4. POST .../uploads/{id}/complete -> server assembles, validates signature/size and enqueues processing
 */
@RestController
@RequestMapping("/api/v1/studio")
@PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
@Tag(name = "Studio - Media")
class StudioMediaController {
    private final MediaService media;

    StudioMediaController(MediaService media) {
        this.media = media;
    }

    record SessionStatus(UploadSessionView session, List<Integer> uploadedParts) {}

    record PartsRequest(@NotEmpty @Size(max = 100) List<@NotNull @Min(1) Integer> partNumbers) {}

    record PartUrl(int partNumber, String url) {}

    record AssetDetail(MediaAssetInfo asset, String jobStatus, int attempts, String lastError, Integer width, Integer height,
                       List<String> renditions, List<String> subtitleLanguages) {}

    record SubtitleRequest(@NotNull UUID subtitleAssetId, @NotBlank @Pattern(regexp = "^[a-z]{2,3}(-[A-Z]{2})?$") String language,
                           @NotBlank @Size(max = 60) String label, boolean isDefault) {}

    @GetMapping("/uploads/{sessionId}")
    SessionStatus status(@PathVariable UUID sessionId, @AuthenticationPrincipal AuthenticatedUser user) {
        return media.sessionStatus(sessionId, user.id());
    }

    @PostMapping("/uploads/{sessionId}/parts")
    List<PartUrl> parts(@PathVariable UUID sessionId, @Valid @RequestBody PartsRequest req, @AuthenticationPrincipal AuthenticatedUser user) {
        return media.presignParts(sessionId, user.id(), req.partNumbers());
    }

    @PostMapping("/uploads/{sessionId}/complete")
    MediaAssetInfo complete(@PathVariable UUID sessionId, @AuthenticationPrincipal AuthenticatedUser user) {
        return media.complete(sessionId, user.id());
    }

    @DeleteMapping("/uploads/{sessionId}")
    ResponseEntity<Void> abort(@PathVariable UUID sessionId, @AuthenticationPrincipal AuthenticatedUser user) {
        media.abort(sessionId, user.id());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/media/{assetId}")
    AssetDetail detail(@PathVariable UUID assetId, @AuthenticationPrincipal AuthenticatedUser user) {
        return media.detail(assetId, user.id(), user.isAdmin());
    }

    @PostMapping("/media/{assetId}/retry")
    MediaAssetInfo retry(@PathVariable UUID assetId, @AuthenticationPrincipal AuthenticatedUser user) {
        return media.retry(assetId, user.id(), user.isAdmin());
    }

    @GetMapping("/media/{assetId}/preview")
    PlaybackGrant preview(@PathVariable UUID assetId, @AuthenticationPrincipal AuthenticatedUser user) {
        media.ownedAsset(assetId, user.id(), user.isAdmin());
        return media.issuePlayback(assetId, user.id());
    }

    @PostMapping("/media/{assetId}/subtitles")
    ResponseEntity<Void> subtitles(@PathVariable UUID assetId, @Valid @RequestBody SubtitleRequest req, @AuthenticationPrincipal AuthenticatedUser user) {
        media.attachSubtitle(assetId, req.subtitleAssetId(), req.language(), req.label(), req.isDefault(), user.id());
        return ResponseEntity.noContent().build();
    }
}
