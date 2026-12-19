package com.bprr.lms.worker;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

@Configuration(proxyBeanMethods = false)
class StorageAdapters {
    @Bean
    WorkerStorage workerStorage(WorkerProperties props) {
        var s = props.storage();
        if ("local".equals(s.type())) return new LocalStorage(s.localRoot());
        S3Client s3 = S3Client.builder().endpointOverride(URI.create(s.endpoint())).region(Region.of(s.region()))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(s.accessKey(), s.secretKey())))
                .forcePathStyle(true)
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED).build();
        return new WorkerStorage() {
            @Override
            public void download(String key, Path target) {
                s3.getObject(b -> b.bucket(s.bucket()).key(key), target);
            }

            @Override
            public void upload(Path source, String key, String contentType) {
                s3.putObject(b -> b.bucket(s.bucket()).key(key).contentType(contentType), RequestBody.fromFile(source));
            }
        };
    }

    /** Filesystem storage for tests and single-host development. */
    record LocalStorage(Path root) implements WorkerStorage {
        @Override
        public void download(String key, Path target) throws IOException {
            Files.copy(resolve(key), target, StandardCopyOption.REPLACE_EXISTING);
        }

        @Override
        public void upload(Path source, String key, String contentType) throws IOException {
            Path dest = resolve(key);
            Files.createDirectories(dest.getParent());
            Files.copy(source, dest, StandardCopyOption.REPLACE_EXISTING);
        }

        private Path resolve(String key) {
            Path p = root.resolve(key).normalize();
            if (!p.startsWith(root)) throw new IllegalArgumentException("Key escapes storage root");
            return p;
        }
    }
}
