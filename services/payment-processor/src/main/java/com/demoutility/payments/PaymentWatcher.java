package com.demoutility.payments;

import com.demoutility.payments.run.PaymentRunService;
import com.demoutility.payments.source.BlobInbox;
import com.demoutility.payments.source.InboxRun;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Local only (PAYMENT_WATCH=true; ADR-003: no Logic Apps runtime locally): polls the inbox container and runs
 * each payment file through {@link InboxRun}, the same path the Azure job takes for one blob. It takes only
 * names that pass the file-name rule, so an upload still under its {@code .PAY-….csv.part} name is never
 * read (a partial file must not become a run: its missing rows would then never post).
 */
@Component
@ConditionalOnProperty(name = "payments.watch", havingValue = "true")
public class PaymentWatcher implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PaymentWatcher.class);

    private final BlobInbox inbox;
    private final InboxRun inboxRun;
    private final Duration interval;

    public PaymentWatcher(BlobInbox inbox, InboxRun inboxRun, @Value("${payments.watch-interval}") Duration interval) {
        this.inbox = inbox;
        this.inboxRun = inboxRun;
        this.interval = interval;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (inbox.local()) {
            inbox.createContainers();
        }
        log.info("watcher: polling every {}", interval);
        while (!Thread.currentThread().isInterrupted()) {
            try {
                pollOnce();
            } catch (RuntimeException e) {
                log.warn("watcher: poll failed ({})", e.getClass().getSimpleName());
            }
            try {
                Thread.sleep(interval);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** One poll: every payment file in the inbox, in name order. Returns how many were run. */
    int pollOnce() {
        int ran = 0;
        for (String name : inbox.names().stream().sorted().toList()) {
            if (!PaymentRunService.FILE_NAME.matcher(name).matches()) {
                continue; // a .part upload, or a name the contract refuses: never read
            }
            int code = inboxRun.process(name);
            log.info("watcher: file={} exit={} outcome={}", name, code, code == 0 ? "ARCHIVED" : "LEFT_IN_INBOX");
            ran++;
        }
        return ran;
    }
}
