package com.medicare.backend.features.careagent.draft;

import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Marks overdue drafts as expired and empties the health details of old ones. */
@Slf4j
@Component
@RequiredArgsConstructor
public class ActionDraftRetentionJob {

    private static final Limit BATCH = Limit.of(200);
    private static final Duration KEEP_CONTENT = Duration.ofDays(7);

    private final ActionDraftRepository drafts;

    @Scheduled(cron = "${app.care-agent.draft-retention.cron:0 45 * * * *}")
    @Transactional
    public void run() {
        Instant now = Instant.now();
        var overdue = drafts.findOverdueForUpdate(ActionDraftStatus.PENDING, now, BATCH);
        overdue.forEach(draft -> draft.setStatus(ActionDraftStatus.EXPIRED));
        var old = drafts.findUnpurgedForUpdate(now.minus(KEEP_CONTENT), BATCH);
        old.forEach(draft -> {
            draft.setPayload(new ActionDraftPayload(null, null));
            draft.setConfirmedCheck(null);
            draft.setContentPurgedAt(now);
        });
        if (!overdue.isEmpty() || !old.isEmpty()) {
            log.info("Action draft retention completed expiredCount={} purgedCount={}", overdue.size(), old.size());
        }
    }
}
