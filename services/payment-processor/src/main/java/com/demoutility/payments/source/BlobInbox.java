package com.demoutility.payments.source;

import com.azure.core.exception.HttpResponseException;
import com.azure.core.util.BinaryData;
import com.azure.core.util.Context;
import com.azure.identity.DefaultAzureCredentialBuilder;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.blob.models.BlobItem;
import com.azure.storage.blob.models.BlobProperties;
import com.azure.storage.blob.models.BlobRequestConditions;
import com.azure.storage.blob.models.BlobStorageException;
import com.azure.storage.blob.models.DownloadRetryOptions;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The payment containers in Blob storage (Azurite locally): read one inbox blob as a {@link PaymentFile}, and
 * archive it. Credentials come from configuration: a connection string (local only) or an endpoint with the
 * managed identity (Azure, where no connection string is allowed in app settings). Exactly one must be set.
 */
public final class BlobInbox {

    private static final Logger log = LoggerFactory.getLogger(BlobInbox.class);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    /** One inbox blob as it was read: the file and the ETag of exactly those bytes. */
    public record Fetched(PaymentFile file, String etag) {}

    private final BlobContainerClient inbox;
    private final BlobContainerClient archive;
    private final boolean local;

    /** For tests: a client built elsewhere (e.g. with a failing HttpClient or credential). */
    static BlobInbox using(BlobServiceClient service, String inbox, String archive) {
        return new BlobInbox(service, inbox, archive, false);
    }

    BlobInbox(BlobServiceClient service, String inbox, String archive, boolean local) {
        this.inbox = service.getBlobContainerClient(inbox);
        this.archive = service.getBlobContainerClient(archive);
        this.local = local;
    }

    /** Builds from configuration. Never logs or rethrows a credential value. */
    public static BlobInbox connect(String connectionString, String endpoint, String inbox, String archive) {
        boolean hasConnection = connectionString != null && !connectionString.isBlank();
        boolean hasEndpoint = endpoint != null && !endpoint.isBlank();
        if (hasConnection == hasEndpoint) {
            throw new IllegalStateException(
                    "set exactly one of PAYMENT_STORAGE_CONNECTION_STRING (local) or PAYMENT_STORAGE_ENDPOINT (Azure, managed identity)");
        }
        BlobServiceClient service;
        if (hasConnection) {
            try {
                service = new BlobServiceClientBuilder().connectionString(connectionString).buildClient();
            } catch (RuntimeException e) {
                throw new IllegalStateException("PAYMENT_STORAGE_CONNECTION_STRING could not be parsed"); // no cause: it may quote the key
            }
        } else {
            service = new BlobServiceClientBuilder().endpoint(endpoint)
                    .credential(new DefaultAzureCredentialBuilder().build()).buildClient();
        }
        log.info("blob storage: auth={} inbox={} archive={}", hasConnection ? "connection-string" : "managed-identity", inbox, archive);
        return new BlobInbox(service, inbox, archive, hasConnection);
    }

    /** True for a connection string (local): only then does the watcher create the containers. */
    public boolean local() {
        return local;
    }

    /** Local only: in Azure the containers are Bicep's (NIS-25), and the job has no right to create them. */
    public void createContainers() {
        inbox.createIfNotExists();
        archive.createIfNotExists();
    }

    public List<String> names() {
        return inbox.listBlobs().stream().map(BlobItem::getName).toList();
    }

    /**
     * Reads one blob: its creation time is the file's receivedAt, and the download is pinned to the ETag the
     * properties returned, so the name, time and bytes are one version of the blob.
     */
    public Fetched fetch(String name) throws IOException {
        try {
            BlobClient blob = inbox.getBlobClient(name);
            BlobProperties props = blob.getProperties();
            byte[] bytes = blob.downloadContentWithResponse(new DownloadRetryOptions(),
                    new BlobRequestConditions().setIfMatch(props.getETag()), null, Context.NONE).getValue().toBytes();
            Instant receivedAt = props.getCreationTime().toInstant();
            return new Fetched(new PaymentFile(baseName(name), receivedAt, bytes), props.getETag());
        } catch (RuntimeException e) {
            // Storage, transport (RuntimeException <- IOException) and identity (<- ClientAuthenticationException) failures
            // all become an IOException, so PaymentPass still drains the outbox and logs its summary (exit 1).
            // PaymentPass logs only an IOException's class, so the reason is logged here.
            log.warn("blob read failed for {} ({})", InboxRun.loggable(name), describe(e));
            throw new IOException("blob read failed: " + e.getClass().getSimpleName());
        }
    }

    /**
     * Archives a fetched blob: the exact bytes that were processed go to {@code <archive>/<UTC stamp>/<name>}
     * (never overwriting), then the inbox blob is deleted only if its ETag is unchanged. A blob replaced
     * since the fetch is left in the inbox for the next pass. Throws if either step fails.
     */
    public void archive(Fetched fetched, Instant now) {
        String name = fetched.file().name();
        archive.getBlobClient(STAMP.format(now) + "/" + name).upload(BinaryData.fromBytes(fetched.file().bytes()), false);
        inbox.getBlobClient(name).deleteWithResponse(null, new BlobRequestConditions().setIfMatch(fetched.etag()), null,
                Context.NONE);
    }

    /**
     * An exception for a log line: for a storage failure, its HTTP status and error code (so a missing role,
     * a changed ETag and a missing container read differently); for any other HTTP failure (an identity 401,
     * say), its status. Never the message: it carries the service's raw error response (request id, time,
     * detail text), which has no place in our logs.
     */
    public static String describe(Throwable e) {
        // The SDK wraps some failures (a transport error arrives as RuntimeException <- IOException):
        // describe the first HTTP failure in the cause chain, else name the chain's classes.
        StringBuilder chain = new StringBuilder();
        for (Throwable t = e; t != null && chain.length() < 200; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof BlobStorageException b) {
                return "BlobStorageException status=" + b.getStatusCode() + " code=" + b.getErrorCode();
            }
            if (t instanceof HttpResponseException h && h.getResponse() != null) {
                return t.getClass().getSimpleName() + " status=" + h.getResponse().getStatusCode();
            }
            chain.append(chain.length() == 0 ? "" : " <- ").append(t.getClass().getSimpleName());
        }
        return chain.toString();
    }

    /** payment-file.md: the file name is the base name; a blob path's container and folders are stripped. */
    public static String baseName(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }
}
