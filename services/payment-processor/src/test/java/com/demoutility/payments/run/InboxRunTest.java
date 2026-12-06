package com.demoutility.payments.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.azure.core.util.BinaryData;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.blob.models.BlobItem;
import com.demoutility.payments.source.BlobInbox;
import com.demoutility.payments.source.InboxRun;
import com.demoutility.payments.source.PaymentFile;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.testcontainers.azure.AzuriteContainer;

/**
 * NIS-20: fetch, run, archive against a real Azurite and the real processor (Harness: Postgres, Kafka, StubCis).
 * The class-3 rule under test: a blob is archived ONLY after a final exit 0, and the inbox copy is deleted only
 * if it is still the bytes that were processed.
 */
class InboxRunTest {

    static final AzuriteContainer AZURITE = new AzuriteContainer("mcr.microsoft.com/azure-storage/azurite:3.38.0")
            .withCommand("azurite-blob --blobHost 0.0.0.0 --loose --skipApiVersionCheck");
    static final String STAMP = "20261204T170000Z"; // Harness.DEC_4_NOON_NY

    Harness h;
    BlobInbox blobs;
    BlobContainerClient inbox;
    BlobContainerClient archive;

    @BeforeAll
    static void azurite() {
        AZURITE.start();
    }

    @BeforeEach
    void setUp() throws Exception {
        h = new Harness();
        var service = new BlobServiceClientBuilder().connectionString(AZURITE.getConnectionString()).buildClient();
        inbox = service.getBlobContainerClient("payments-inbox");
        archive = service.getBlobContainerClient("payments-archive");
        inbox.deleteIfExists();
        archive.deleteIfExists();
        blobs = BlobInbox.connect(AZURITE.getConnectionString(), "", "payments-inbox", "payments-archive");
        blobs.createContainers();
    }

    @AfterEach
    void tearDown() {
        h.cis.close();
    }

    private InboxRun run(PaymentPass pass) {
        return new InboxRun(pass, blobs, h.clock);
    }

    private PaymentPass realPass() {
        return new PaymentPass(h.service(3), h.relay);
    }

    private byte[] sample(String name) throws Exception {
        return Files.readAllBytes(Harness.SAMPLES.resolve(name));
    }

    private void drop(String name, byte[] bytes) {
        inbox.getBlobClient(name).upload(BinaryData.fromBytes(bytes), true);
    }

    private List<String> names(BlobContainerClient c) {
        return c.listBlobs().stream().map(BlobItem::getName).sorted().toList();
    }

    @Test
    void fetchReturnsTheBaseNameTheBlobsCreationTimeAndItsBytes() throws Exception {
        drop("PAY-20261206.csv", sample("PAY-20261206.csv"));
        var created = inbox.getBlobClient("PAY-20261206.csv").getProperties().getCreationTime().toInstant();

        BlobInbox.Fetched f = blobs.fetch("PAY-20261206.csv");

        assertThat(f.file().name()).isEqualTo("PAY-20261206.csv");
        assertThat(f.file().receivedAt()).isEqualTo(created);
        assertThat(f.file().bytes()).isEqualTo(sample("PAY-20261206.csv"));
        assertThat(f.etag()).isNotBlank();
    }

    @Test
    void exitZeroArchivesTheExactBytesAndEmptiesTheInbox_aBlobPathIsStripped() throws Exception {
        drop("PAY-20261204.csv", sample("PAY-20261204.csv"));

        int code = run(realPass()).process("/payments-inbox/PAY-20261204.csv"); // as the Azure job gets it

        assertThat(code).isZero();
        assertThat(h.run("PAY-20261204.csv").get("status")).isEqualTo("NEEDS_REVIEW");
        assertThat(names(inbox)).isEmpty();
        assertThat(names(archive)).containsExactly(STAMP + "/PAY-20261204.csv");
        assertThat(archive.getBlobClient(STAMP + "/PAY-20261204.csv").downloadContent().toBytes())
                .isEqualTo(sample("PAY-20261204.csv"));
    }

    @Test
    void aCisRefusalIsExitOneAndTheBlobStaysInTheInboxUnarchived() throws Exception {
        drop("PAY-20261204.csv", sample("PAY-20261204.csv"));
        h.cis.refuseWith = 422;

        int code = run(realPass()).process("PAY-20261204.csv");

        assertThat(code).isEqualTo(1);
        assertThat(h.run("PAY-20261204.csv").get("status")).isEqualTo("RUNNING");
        assertThat(names(inbox)).containsExactly("PAY-20261204.csv");
        assertThat(names(archive)).isEmpty();
    }

    @Test
    void aPassThatThrowsLeavesTheBlobInTheInbox() {
        drop("PAY-20261207.csv", "x".getBytes(StandardCharsets.UTF_8));
        PaymentPass crashing = new PaymentPass(null, null) {
            @Override
            public int run(FileReader reader) {
                throw new IllegalStateException("simulated crash");
            }
        };

        assertThat(run(crashing).process("PAY-20261207.csv")).isEqualTo(1);
        assertThat(names(inbox)).containsExactly("PAY-20261207.csv");
        assertThat(names(archive)).isEmpty();
    }

    @Test
    void aFailedArchiveIsExitOneAndTheBlobStays_theReRunIsADuplicateRunThatArchives() throws Exception {
        drop("PAY-20261206.csv", sample("PAY-20261206.csv"));
        archive.delete(); // the archive write fails

        assertThat(run(realPass()).process("PAY-20261206.csv")).isEqualTo(1);
        assertThat(names(inbox)).containsExactly("PAY-20261206.csv");

        archive.create();
        assertThat(run(realPass()).process("PAY-20261206.csv")).isZero(); // DUPLICATE_RUN: nothing re-sent
        assertThat(names(inbox)).isEmpty();
        assertThat(names(archive)).containsExactly(STAMP + "/PAY-20261206.csv");
    }

    @Test
    void anArchiveNeverOverwritesAnEarlierArchiveCopy() throws Exception {
        drop("PAY-20261206.csv", sample("PAY-20261206.csv"));
        byte[] earlier = "an earlier archive copy".getBytes(StandardCharsets.UTF_8);
        archive.getBlobClient(STAMP + "/PAY-20261206.csv").upload(BinaryData.fromBytes(earlier));

        assertThat(run(realPass()).process("PAY-20261206.csv")).isEqualTo(1);
        assertThat(archive.getBlobClient(STAMP + "/PAY-20261206.csv").downloadContent().toBytes()).isEqualTo(earlier);
        assertThat(names(inbox)).containsExactly("PAY-20261206.csv");
    }

    @Test
    void aBlobReplacedAfterItWasReadIsNotDeleted() throws Exception {
        drop("PAY-20261207.csv", sample("PAY-20261207.csv"));
        byte[] replacement = sample("PAY-20261206.csv");
        PaymentPass replacingMidRun = new PaymentPass(null, null) {
            @Override
            public int run(FileReader reader) {
                try {
                    PaymentFile read = reader.read();
                    assertThat(read.bytes()).isEqualTo(sample("PAY-20261207.csv"));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
                drop("PAY-20261207.csv", replacement); // a re-drop lands while the run is finishing
                return 0;
            }
        };

        assertThat(run(replacingMidRun).process("PAY-20261207.csv")).isEqualTo(1);
        assertThat(inbox.getBlobClient("PAY-20261207.csv").downloadContent().toBytes()).isEqualTo(replacement);
    }


    /** Runs {@code body} and returns every log line it wrote (message plus throwable), from the root logger. */
    private static String logsOf(ThrowingRunnable body) throws Exception {
        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        root.addAppender(logs);
        try {
            body.run();
        } finally {
            root.detachAppender(logs);
        }
        StringBuilder all = new StringBuilder();
        for (ILoggingEvent e : logs.list) {
            all.append(e.getFormattedMessage()).append('\n');
            if (e.getThrowableProxy() != null) {
                all.append(e.getThrowableProxy().getMessage()).append('\n');
            }
        }
        return all.toString();
    }

    interface ThrowingRunnable {
        void run() throws Exception;
    }

    /** NIS-52: a failure names its HTTP status and storage error code, never the request URL or the key. */
    @Test
    void blobFailuresLogTheStatusAndErrorCodeButNoUrlOrKey() throws Exception {
        drop("PAY-20261206.csv", sample("PAY-20261206.csv"));
        archive.delete();

        String archiveLog = logsOf(() -> assertThat(run(realPass()).process("PAY-20261206.csv")).isEqualTo(1));
        String fetchLog = logsOf(() -> assertThatThrownBy(() -> blobs.fetch("PAY-20261231.csv")).isInstanceOf(IOException.class));

        assertThat(archiveLog).contains("archive failed for PAY-20261206.csv (BlobStorageException status=404 code=ContainerNotFound)");
        assertThat(fetchLog).contains("blob read failed for PAY-20261231.csv (BlobStorageException status=404 code=BlobNotFound)");
        String key = AZURITE.getConnectionString().replaceAll(".*AccountKey=([^;]+).*", "$1");
        assertThat(archiveLog + fetchLog).doesNotContain("http://").doesNotContain("https://").doesNotContain(key)
                .doesNotContain("RequestId"); // the service's raw error response (the exception's message) never reaches the log
    }

    @Test
    void storageNeedsExactlyOneCredentialAndNeverQuotesIt() {
        assertThatThrownBy(() -> BlobInbox.connect("", "", "i", "a")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("exactly one");
        assertThatThrownBy(() -> BlobInbox.connect(AZURITE.getConnectionString(), "https://acct.blob.core.windows.net", "i", "a"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("exactly one");
        assertThatThrownBy(() -> BlobInbox.connect("AccountName=x;AccountKey=secret-value-1;Garbage", "", "i", "a"))
                .isInstanceOf(IllegalStateException.class).hasNoCause()
                .message().doesNotContain("secret-value-1");
    }

    @Test
    void onlyNamesThatPassTheFileNameRuleAreLogged() {
        assertThat(InboxRun.loggable("/payments-inbox/PAY-20261204.csv")).isEqualTo("PAY-20261204.csv");
        assertThat(InboxRun.loggable("evil\nname.csv")).isEqualTo("<a name of length 13>");
    }
}
