package com.demoutility.payments.source;

import com.demoutility.payments.run.PaymentPass;
import com.demoutility.payments.run.PaymentRunService;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fetch, run, archive: the one path for an inbox blob, used by the Azure job (PAYMENT_SOURCE=blob) and the
 * local watcher alike. The blob is archived ONLY when the pass's final code is 0; any other code, an
 * exception, or a failed archive leaves it in the inbox and returns 1 (class 3: every row of a file gets an
 * outcome, so a file is never put away before its run has finished).
 */
public class InboxRun {

    private static final Logger log = LoggerFactory.getLogger(InboxRun.class);

    private final PaymentPass pass;
    private final BlobInbox inbox;
    private final Clock clock;

    public InboxRun(PaymentPass pass, BlobInbox inbox, Clock clock) {
        this.pass = pass;
        this.inbox = inbox;
        this.clock = clock;
    }

    /** {@code path} is a blob name, or a blob path (the job's PAYMENT_FILE) whose last segment names it. */
    public int process(String path) {
        String name = BlobInbox.baseName(path);
        BlobInbox.Fetched[] fetched = new BlobInbox.Fetched[1];
        int code;
        try {
            code = pass.run(() -> {
                fetched[0] = inbox.fetch(name);
                return fetched[0].file();
            });
        } catch (RuntimeException e) {
            log.warn("pass failed for {} ({}); left in the inbox", loggable(name), e.getClass().getSimpleName());
            return 1;
        }
        if (code != 0) {
            return code;
        }
        try {
            inbox.archive(fetched[0], clock.instant());
            return 0;
        } catch (RuntimeException e) {
            log.warn("archive failed for {} ({}); left in the inbox, the next pass is a duplicate run", loggable(name),
                    e.getClass().getSimpleName());
            return 1;
        }
    }

    /** A name is logged only once it passes the file-name rule (as PaymentRunService does): otherwise its length. */
    public static String loggable(String name) {
        String base = BlobInbox.baseName(name);
        return PaymentRunService.FILE_NAME.matcher(base).matches() ? base : "<a name of length " + base.length() + ">";
    }
}
