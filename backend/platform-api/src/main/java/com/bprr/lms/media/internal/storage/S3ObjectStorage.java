package com.bprr.lms.media.internal.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.UploadPartPresignRequest;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class S3ObjectStorage implements ObjectStorage {
    private static final Logger log = LoggerFactory.getLogger(S3ObjectStorage.class);
    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;

    public S3ObjectStorage(StorageProperties p) {
        var creds = StaticCredentialsProvider.create(AwsBasicCredentials.create(p.accessKey(), p.secretKey()));
        var s3cfg = S3Configuration.builder().pathStyleAccessEnabled(p.pathStyle()).build();
        this.s3 = S3Client.builder().endpointOverride(URI.create(p.endpoint())).region(Region.of(p.region()))
                .credentialsProvider(creds).serviceConfiguration(s3cfg)
                // S3-compatible stores (SeaweedFS, MinIO) may not support the newer default integrity checksums.
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .build();
        this.presigner = S3Presigner.builder().endpointOverride(URI.create(p.publicEndpoint())).region(Region.of(p.region()))
                .credentialsProvider(creds).serviceConfiguration(s3cfg).build();
        this.bucket = p.bucket();
        ensureBucket();
    }

    private void ensureBucket() {
        try {
            s3.headBucket(b -> b.bucket(bucket));
        } catch (NoSuchBucketException e) {
            s3.createBucket(b -> b.bucket(bucket));
            log.info("Created private bucket {}", bucket);
        } catch (Exception e) {
            log.warn("Could not verify bucket {} at startup: {}", bucket, e.getMessage());
        }
    }

    @Override
    public String createMultipartUpload(String key, String contentType) {
        return s3.createMultipartUpload(b -> b.bucket(bucket).key(key).contentType(contentType)).uploadId();
    }

    @Override
    public String presignUploadPart(String key, String uploadId, int partNumber, Duration ttl) {
        return presigner.presignUploadPart(UploadPartPresignRequest.builder().signatureDuration(ttl)
                .uploadPartRequest(UploadPartRequest.builder().bucket(bucket).key(key).uploadId(uploadId).partNumber(partNumber).build())
                .build()).url().toString();
    }

    @Override
    public List<Part> listParts(String key, String uploadId) {
        List<Part> parts = new ArrayList<>();
        Integer marker = null;
        while (true) {
            Integer m = marker;
            ListPartsResponse r = s3.listParts(b -> b.bucket(bucket).key(key).uploadId(uploadId).partNumberMarker(m));
            r.parts().forEach(p -> parts.add(new Part(p.partNumber(), p.eTag(), p.size())));
            if (!Boolean.TRUE.equals(r.isTruncated())) break;
            marker = r.nextPartNumberMarker();
        }
        parts.sort(Comparator.comparingInt(Part::partNumber));
        return parts;
    }

    @Override
    public void completeMultipartUpload(String key, String uploadId, List<Part> parts) {
        var completed = parts.stream().map(p -> CompletedPart.builder().partNumber(p.partNumber()).eTag(p.etag()).build()).toList();
        s3.completeMultipartUpload(b -> b.bucket(bucket).key(key).uploadId(uploadId)
                .multipartUpload(CompletedMultipartUpload.builder().parts(completed).build()));
    }

    @Override
    public void abortMultipartUpload(String key, String uploadId) {
        try {
            s3.abortMultipartUpload(b -> b.bucket(bucket).key(key).uploadId(uploadId));
        } catch (NoSuchUploadException ignored) {
            // already gone
        }
    }

    @Override
    public Optional<Long> size(String key) {
        try {
            return Optional.of(s3.headObject(b -> b.bucket(bucket).key(key)).contentLength());
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            if (e.statusCode() == 404) return Optional.empty();
            throw e;
        }
    }

    @Override
    public byte[] readHead(String key, int bytes) {
        return s3.getObjectAsBytes(b -> b.bucket(bucket).key(key).range("bytes=0-" + (bytes - 1))).asByteArray();
    }

    @Override
    public Optional<StoredObject> get(String key) {
        try {
            ResponseInputStream<GetObjectResponse> in = s3.getObject(b -> b.bucket(bucket).key(key));
            return Optional.of(new StoredObject(in, in.response().contentLength(), in.response().contentType()));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        }
    }

    @Override
    public String presignGet(String key, Duration ttl, String downloadFilename) {
        return presigner.presignGetObject(GetObjectPresignRequest.builder().signatureDuration(ttl)
                .getObjectRequest(g -> {
                    g.bucket(bucket).key(key);
                    if (downloadFilename != null)
                        g.responseContentDisposition("attachment; filename=\"" + downloadFilename.replaceAll("[\"\\\\\\r\\n]", "_") + "\"");
                }).build()).url().toString();
    }

    @Override
    public void deletePrefix(String prefix) {
        String token = null;
        do {
            String t = token;
            ListObjectsV2Response r = s3.listObjectsV2(b -> b.bucket(bucket).prefix(prefix).continuationToken(t));
            if (!r.contents().isEmpty()) {
                var ids = r.contents().stream().map(o -> ObjectIdentifier.builder().key(o.key()).build()).toList();
                s3.deleteObjects(b -> b.bucket(bucket).delete(d -> d.objects(ids)));
            }
            token = Boolean.TRUE.equals(r.isTruncated()) ? r.nextContinuationToken() : null;
        } while (token != null);
    }
}
