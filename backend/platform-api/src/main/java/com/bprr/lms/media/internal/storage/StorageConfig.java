package com.bprr.lms.media.internal.storage;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class StorageConfig {
    @Bean
    ObjectStorage objectStorage(StorageProperties props) {
        return switch (props.type()) {
            case "memory" -> new InMemoryObjectStorage();
            case "s3" -> new S3ObjectStorage(props);
            default -> throw new IllegalStateException("Unknown lms.storage.type " + props.type());
        };
    }
}
