package com.demoutility.payments;

import com.demoutility.payments.run.PaymentPass;
import com.demoutility.payments.source.InboxRun;
import com.demoutility.payments.source.LocalFileSource;
import java.nio.file.Path;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * The job (a Container Apps job in Azure, `docker compose run` locally). Flyway has migrated by now. It runs
 * one {@link PaymentPass} and sets the exit code: 0 when nothing is left undone (finished, a duplicate run,
 * or no file), 1 otherwise (re-run the same file to finish). PAYMENT_SOURCE picks where PAYMENT_FILE is read:
 * {@code local} (the default) reads a path; {@code blob} reads the inbox blob its last segment names and
 * archives it on 0 ({@link InboxRun}). Off when the process runs as the watcher. See the module README.
 */
@Component
@ConditionalOnProperty(name = "payments.watch", havingValue = "false", matchIfMissing = true)
public class PaymentFileJob implements ApplicationRunner, ExitCodeGenerator {

    private final PaymentPass pass;
    private final ObjectProvider<InboxRun> inboxRun;
    private final String paymentFile;
    private final boolean blob;
    private int exitCode;

    public PaymentFileJob(PaymentPass pass, ObjectProvider<InboxRun> inboxRun,
            @Value("${payments.file:}") String paymentFile, @Value("${payments.source}") String source) {
        if (!source.equals("local") && !source.equals("blob")) {
            throw new IllegalStateException("PAYMENT_SOURCE must be local or blob");
        }
        this.pass = pass;
        this.inboxRun = inboxRun;
        this.paymentFile = paymentFile;
        this.blob = source.equals("blob");
    }

    @Override
    public void run(ApplicationArguments args) {
        exitCode = execute();
    }

    int execute() {
        if (paymentFile == null || paymentFile.isBlank()) {
            return pass.run(() -> null);
        }
        if (blob) {
            return inboxRun.getObject().process(paymentFile);
        }
        return pass.run(() -> LocalFileSource.read(Path.of(paymentFile)));
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
