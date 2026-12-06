package com.demoutility.cis.workqueue;

import com.demoutility.contracts.events.Enums.ConfirmedBy;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * ADR-007's auto-confirm for unattended demos: when the stored switch is on, a PENDING item is confirmed
 * (confirmedBy AUTO) once it has waited the stored delay since it arrived; when off, never (AC #3). Each
 * item is its own transaction, through the same decide-once update as the clerk's, so a clerk who decides
 * first wins and one bad item never holds back the rest.
 */
@Component
public class AutoConfirm {

    static final int BATCH = 50;
    private static final Logger log = LoggerFactory.getLogger(AutoConfirm.class);

    private final WorkQueue queue;
    private final OpsSettings settings;
    private final Clock clock;

    public AutoConfirm(WorkQueue queue, OpsSettings settings, Clock clock) {
        this.queue = queue;
        this.settings = settings;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${demo.auto-confirm.poll-ms}")
    public void tick() {
        OpsSettings.Values s = settings.get();
        if (!s.autoConfirm()) {
            return;
        }
        Instant now = clock.instant();
        for (String requestId : queue.dueBefore(now.minusSeconds(s.autoConfirmDelaySeconds()), BATCH)) {
            try {
                if (queue.confirm(requestId, ConfirmedBy.AUTO, now) instanceof WorkQueue.Decided) {
                    log.info("auto-confirm: confirmed request {}", requestId);
                }
            } catch (RuntimeException e) {
                log.warn("auto-confirm: request {} failed ({}); next tick retries it", requestId, e.getClass().getSimpleName());
            }
        }
    }
}
