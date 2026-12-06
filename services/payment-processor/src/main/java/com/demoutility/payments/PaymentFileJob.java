package com.demoutility.payments;

import com.demoutility.payments.outbox.OutboxRelay;
import com.demoutility.payments.outbox.OutboxRelay.Drained;
import com.demoutility.payments.run.PaymentRunService;
import com.demoutility.payments.run.RunResult;
import com.demoutility.payments.source.LocalFileSource;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * The job (a Container Apps job in Azure, `docker compose run` locally). Flyway has migrated by now.
 * It drains the outbox (events left by an earlier run), processes PAYMENT_FILE if set, drains again,
 * logs one summary line and sets the exit code: 0 when nothing is left undone (finished, a duplicate run,
 * or no file), 1 otherwise (re-run the same file to finish). See the module README.
 */
@Component
public class PaymentFileJob implements ApplicationRunner, ExitCodeGenerator {

    private static final Logger log = LoggerFactory.getLogger(PaymentFileJob.class);

    private final PaymentRunService runs;
    private final OutboxRelay relay;
    private final String paymentFile;
    private int exitCode;

    public PaymentFileJob(PaymentRunService runs, OutboxRelay relay, @Value("${payments.file:}") String paymentFile) {
        this.runs = runs;
        this.relay = relay;
        this.paymentFile = paymentFile;
    }

    @Override
    public void run(ApplicationArguments args) {
        exitCode = execute();
    }

    int execute() {
        Drained before = relay.drain();
        RunResult result = null;
        int code = 0;
        if (paymentFile != null && !paymentFile.isBlank()) {
            try {
                result = runs.process(LocalFileSource.read(Path.of(paymentFile)));
                code = result.kind().exitCode;
            } catch (java.io.IOException e) {
                log.warn("payment file could not be read ({})", e.getClass().getSimpleName());
                code = 1;
            }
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

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
