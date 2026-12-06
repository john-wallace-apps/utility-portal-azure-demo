package com.demoutility.payments.run;

import com.demoutility.payments.outbox.OutboxRelay;
import com.demoutility.payments.outbox.OutboxRelay.Drained;
import com.demoutility.payments.source.PaymentFile;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * One pass over one file, whatever its source: drain the outbox (events an earlier run left), process the
 * file if there is one, drain again, log one summary line, and return the exit code. 0 means nothing is left
 * undone (finished, a duplicate run, or no file); 1 means re-run the same bytes. This code is the ONLY
 * decider of "finished": the job's exit code and the blob archive both read it (module README).
 */
@Component
public class PaymentPass {

    private static final Logger log = LoggerFactory.getLogger("com.demoutility.payments.PaymentFileJob");

    /** Reads the file for this pass; returns null when there is no file. */
    @FunctionalInterface
    public interface FileReader {
        PaymentFile read() throws IOException;
    }

    private final PaymentRunService runs;
    private final OutboxRelay relay;

    public PaymentPass(PaymentRunService runs, OutboxRelay relay) {
        this.runs = runs;
        this.relay = relay;
    }

    public int run(FileReader reader) {
        Drained before = relay.drain();
        RunResult result = null;
        int code = 0;
        try {
            PaymentFile file = reader.read();
            if (file != null) {
                result = runs.process(file);
                code = result.kind().exitCode;
            }
        } catch (IOException e) {
            log.warn("payment file could not be read ({})", e.getClass().getSimpleName());
            code = 1;
        }
        Drained after = relay.drain();
        if (after.pending() > 0) {
            code = 1; // events not delivered yet: a retry drains them first
        }
        log.info("payment job: result={} run={} status={} rows={} posted={} quarantined={} events_published={} events_pending={} exit={}",
                result == null ? "NO_FILE" : result.kind(), result == null ? "-" : result.runId(),
                result == null ? "-" : result.status(), result == null ? 0 : result.total(),
                result == null ? 0 : result.posted(), result == null ? 0 : result.quarantined(),
                before.published() + after.published(), after.pending(), code);
        return code;
    }
}
