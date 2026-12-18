package com.bprr.lms.media.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface MediaAssetRepository extends JpaRepository<MediaAsset, UUID> {
    @Query("select coalesce(sum(a.sizeBytes), 0) from MediaAsset a where a.ownerId = :ownerId and a.status <> com.bprr.lms.media.internal.MediaAsset.Status.DELETED")
    long usedBytes(@Param("ownerId") UUID ownerId);

    List<MediaAsset> findByIdIn(Collection<UUID> ids);
}

interface UploadSessionRepository extends JpaRepository<UploadSession, UUID> {
    List<UploadSession> findTop100ByStatusAndExpiresAtBefore(UploadSession.Status status, Instant before);
}

interface ProcessingJobRepository extends JpaRepository<ProcessingJob, UUID> {
    List<ProcessingJob> findTop50ByStatusAndNextAttemptAtBefore(ProcessingJob.Status status, Instant before);

    List<ProcessingJob> findTop50ByStatusAndDispatchedAtBefore(ProcessingJob.Status status, Instant before);

    Optional<ProcessingJob> findFirstByAssetIdOrderByCreatedAtDesc(UUID assetId);
}

interface RenditionRepository extends JpaRepository<Rendition, UUID> {
    List<Rendition> findByAssetIdOrderByHeightAsc(UUID assetId);

    @Modifying
    @Query("delete from Rendition r where r.assetId = :assetId")
    void deleteByAssetId(@Param("assetId") UUID assetId);
}

interface SubtitleRepository extends JpaRepository<Subtitle, UUID> {
    List<Subtitle> findByAssetId(UUID assetId);

    Optional<Subtitle> findByAssetIdAndLanguage(UUID assetId, String language);
}
