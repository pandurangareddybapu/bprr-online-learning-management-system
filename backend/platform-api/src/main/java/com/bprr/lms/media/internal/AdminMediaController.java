package com.bprr.lms.media.internal;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/media")
@Tag(name = "Admin - Media")
class AdminMediaController {
    private final MediaService media;

    AdminMediaController(MediaService media) {
        this.media = media;
    }

    record JobView(UUID jobId, UUID assetId, String type, String status, int attempts, int maxAttempts, String lastErrorCode,
                   String lastError, Instant createdAt) {}

    @GetMapping("/jobs")
    List<JobView> jobs(@RequestParam(defaultValue = "FAILED") ProcessingJob.Status status) {
        return media.jobsByStatus(status).stream().map(j -> new JobView(j.getId(), j.getAssetId(), j.getJobType().name(), j.getStatus().name(),
                j.getAttempts(), j.getMaxAttempts(), j.getLastErrorCode(), j.getLastError(), j.getCreatedAt())).toList();
    }
}
