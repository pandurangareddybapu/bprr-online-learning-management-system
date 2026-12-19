package com.bprr.lms.governance.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Housekeeping for the transactional outbox: completed event publications are kept 30 days for diagnostics. */
@Component
class RetentionJobs {
    private static final Logger log = LoggerFactory.getLogger(RetentionJobs.class);
    private final CompletedEventPublications completed;

    RetentionJobs(CompletedEventPublications completed) {
        this.completed = completed;
    }

    @Scheduled(cron = "0 15 3 * * *", zone = "UTC")
    void purgeCompletedPublications() {
        completed.deletePublicationsOlderThan(Duration.ofDays(30));
        log.info("Purged completed event publications older than 30 days");
    }
}
