package com.medicare.backend.features.family.job;

import com.medicare.backend.features.family.enums.InvitationStatus;
import jakarta.annotation.PostConstruct;
import com.medicare.backend.features.family.repository.FamilyInvitationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class FamilyInvitationRetentionJob {

    private final FamilyInvitationRepository familyInvitationRepository;

    @Value("${app.family.invitation-retention.post-expiry-hours:24}")
    private long postExpiryHours = 24L;

    @PostConstruct
    void validateRetentionWindow() {
        if (postExpiryHours <= 0) {
            throw new IllegalStateException("app.family.invitation-retention.post-expiry-hours must be positive");
        }
    }

    @Scheduled(cron = "${app.family.invitation-retention.cron:0 15 * * * *}")
    @Transactional
    public void expireAndPurgeInvitations() {
        Instant now = Instant.now();
        int expiredCount = familyInvitationRepository.markPendingInvitationsExpired(
                now,
                InvitationStatus.PENDING,
                InvitationStatus.EXPIRED
        );
        Instant purgeBefore = now.minus(Duration.ofHours(postExpiryHours));
        int purgedCount = familyInvitationRepository.purgeExpiredInvitations(
                purgeBefore,
                InvitationStatus.EXPIRED
        );
        if (expiredCount > 0 || purgedCount > 0) {
            log.info("Family invitation retention completed expiredCount={} purgedCount={}",
                    expiredCount, purgedCount);
        }
    }
}