package com.demoutility.payments.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.azure.core.exception.ClientAuthenticationException;
import com.azure.core.exception.HttpResponseException;
import com.azure.core.http.HttpClient;
import com.azure.core.http.HttpHeaders;
import com.azure.core.http.HttpRequest;
import com.azure.core.http.HttpResponse;
import com.azure.core.credential.TokenCredential;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.common.StorageSharedKeyCredential;
import com.azure.storage.common.policy.RequestRetryOptions;
import com.azure.storage.common.policy.RetryPolicyType;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * NIS-61: a blob read that fails below the storage layer (transport, identity) still becomes an IOException
 * with a reason in the log, so the pass finishes its drain and summary (exit 1). No network: the HttpClient
 * and the credential are fakes that fail.
 */
class BlobInboxFailureTest {

    private static final RequestRetryOptions ONE_TRY = new RequestRetryOptions(RetryPolicyType.FIXED, 1, (Integer) null, null, null, null);

    private static final HttpClient REFUSED = request -> Mono.error(new UncheckedIOException(new IOException("connection refused")));

    private static String logOf(BlobServiceClient service, String name) {
        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        root.addAppender(logs);
        try {
            BlobInbox inbox = BlobInbox.using(service, "payments-inbox", "payments-archive");
            assertThatThrownBy(() -> inbox.fetch(name)).isInstanceOf(IOException.class);
        } finally {
            root.detachAppender(logs);
        }
        StringBuilder all = new StringBuilder();
        // Our own lines only: the SDK's loggers (com.azure.*) are its own business.
        logs.list.stream().filter(e -> e.getLoggerName().startsWith("com.demoutility"))
                .forEach(e -> all.append(e.getFormattedMessage()).append('\n'));
        return all.toString();
    }

    @Test
    void aTransportFailureBecomesAnIOExceptionWithItsClassInTheLog() {
        BlobServiceClient service = new BlobServiceClientBuilder().endpoint("http://127.0.0.1:1/devstoreaccount1")
                .credential(new StorageSharedKeyCredential("devstoreaccount1", "a2V5"))
                .httpClient(REFUSED).retryOptions(ONE_TRY).buildClient();

        assertThat(logOf(service, "PAY-20261204.csv")).contains("blob read failed for PAY-20261204.csv (RuntimeException <- IOException)");
    }

    @Test
    void anIdentityFailureBecomesAnIOExceptionWithItsClassInTheLog() {
        TokenCredential noToken = request -> Mono.error(new ClientAuthenticationException("no managed identity", null));
        BlobServiceClient service = new BlobServiceClientBuilder().endpoint("https://acct.blob.core.windows.net")
                .credential(noToken).httpClient(REFUSED).retryOptions(ONE_TRY).buildClient();

        String log = logOf(service, "PAY-20261204.csv");

        assertThat(log).contains("blob read failed for PAY-20261204.csv (RuntimeException <- ClientAuthenticationException)");
        assertThat(log).doesNotContain("no managed identity"); // our lines never carry the message
    }

    @Test
    void anHttpFailureOtherThanStorageIsDescribedWithItsStatus() {
        HttpResponse unauthorized = new HttpResponse(null) {
            public int getStatusCode() { return 401; }
            public String getHeaderValue(String name) { return null; }
            public HttpHeaders getHeaders() { return new HttpHeaders(); }
            public Flux<ByteBuffer> getBody() { return Flux.empty(); }
            public Mono<byte[]> getBodyAsByteArray() { return Mono.empty(); }
            public Mono<String> getBodyAsString() { return Mono.empty(); }
            public Mono<String> getBodyAsString(Charset charset) { return Mono.empty(); }
        };

        assertThat(BlobInbox.describe(new ClientAuthenticationException("AADSTS700016 detail text", unauthorized)))
                .isEqualTo("ClientAuthenticationException status=401");
        // The form a real identity failure takes: the SDK wraps it in a plain RuntimeException.
        assertThat(BlobInbox.describe(new RuntimeException(new ClientAuthenticationException("AADSTS700016 detail text", unauthorized))))
                .isEqualTo("ClientAuthenticationException status=401");
        assertThat(BlobInbox.describe(new HttpResponseException("x", null))).isEqualTo("HttpResponseException");
    }
}
