package com.demoutility.payments;

import com.demoutility.payments.run.PaymentPass;
import com.demoutility.payments.source.BlobInbox;
import com.demoutility.payments.source.InboxRun;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Blob storage, wired only when it is used: the job with PAYMENT_SOURCE=blob, or the watcher. */
@Configuration
@ConditionalOnExpression("'${payments.source}' == 'blob' or '${payments.watch}' == 'true'")
class BlobConfig {

    @Bean
    BlobInbox blobInbox(@Value("${payments.storage.connection-string:}") String connectionString,
            @Value("${payments.storage.endpoint:}") String endpoint,
            @Value("${payments.storage.inbox}") String inbox,
            @Value("${payments.storage.archive}") String archive) {
        return BlobInbox.connect(connectionString, endpoint, inbox, archive);
    }

    @Bean
    InboxRun inboxRun(PaymentPass pass, BlobInbox inbox, Clock clock) {
        return new InboxRun(pass, inbox, clock);
    }
}
