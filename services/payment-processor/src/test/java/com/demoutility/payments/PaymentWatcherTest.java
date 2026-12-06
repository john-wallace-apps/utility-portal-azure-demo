package com.demoutility.payments;

import static org.assertj.core.api.Assertions.assertThat;

import com.azure.core.util.BinaryData;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.demoutility.payments.run.PaymentPass;
import com.demoutility.payments.source.BlobInbox;
import com.demoutility.payments.source.InboxRun;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.testcontainers.azure.AzuriteContainer;

/** NIS-20: what the watcher takes from the inbox, and how the job routes PAYMENT_SOURCE=blob. */
class PaymentWatcherTest {

    static final AzuriteContainer AZURITE = new AzuriteContainer("mcr.microsoft.com/azure-storage/azurite:3.38.0")
            .withCommand("azurite-blob --blobHost 0.0.0.0 --loose --skipApiVersionCheck");

    @BeforeAll
    static void azurite() {
        AZURITE.start();
    }

    /** Records what it was asked to run, and answers with a fixed code. */
    static final class RecordingRun extends InboxRun {
        final List<String> ran = new ArrayList<>();
        final int code;

        RecordingRun(int code) {
            super(null, null, null);
            this.code = code;
        }

        @Override
        public int process(String path) {
            ran.add(path);
            return code;
        }
    }

    @Test
    void theWatcherRunsOnlyPaymentFileNames_neverAPartUploadOrAnotherName() {
        BlobInbox blobs = BlobInbox.connect(AZURITE.getConnectionString(), "", "watch-inbox", "watch-archive");
        blobs.createContainers();
        BlobContainerClient inbox = new BlobServiceClientBuilder().connectionString(AZURITE.getConnectionString())
                .buildClient().getBlobContainerClient("watch-inbox");
        for (String name : List.of(".PAY-20261206.csv.part", "notes.txt", "PAY-2026120.csv", "PAY-20261207.csv",
                "PAY-20261206.csv")) {
            inbox.getBlobClient(name).upload(BinaryData.fromString("x"), true);
        }
        RecordingRun run = new RecordingRun(0);

        int ran = new PaymentWatcher(blobs, run, Duration.ofSeconds(2)).pollOnce();

        assertThat(ran).isEqualTo(2);
        assertThat(run.ran).containsExactly("PAY-20261206.csv", "PAY-20261207.csv");
    }

    @Test
    void theJobWithBlobSourceHandsPaymentFileToTheInboxRunAndExitsWithItsCode() {
        RecordingRun run = new RecordingRun(1);
        var provider = new StaticListableBeanFactory(Map.of("inboxRun", run)).getBeanProvider(InboxRun.class);
        PaymentPass unused = new PaymentPass(null, null) {
            @Override
            public int run(FileReader reader) {
                throw new AssertionError("blob source must go through the InboxRun");
            }
        };

        int code = new PaymentFileJob(unused, provider, "/payments-inbox/PAY-20261204.csv", "blob").execute();

        assertThat(code).isEqualTo(1);
        assertThat(run.ran).containsExactly("/payments-inbox/PAY-20261204.csv");
    }
}
