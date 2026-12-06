package com.demoutility.messaging;

import com.demoutility.contracts.events.Topics;
import org.apache.kafka.common.TopicPartition;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * events.md "Poison messages": after 3 failed attempts a consumer writes the record to {@code <topic>.dlt}
 * (Topics.deadLetter; Spring's own default suffix is ".DLT", which no topic is created for) on the same
 * partition, and moves on. The ops console's dead-letter tile counts it.
 *
 * <p>Class 4: Spring adds the exception message and stack trace to the dead-letter record's headers.
 * Consumers throw exceptions whose messages carry ids only (never a payload or a parser message).
 */
public final class DeadLetters {

    /** 3 attempts in all: the first and 2 retries, 1 s apart. */
    public static final int ATTEMPTS = 3;

    public static DefaultErrorHandler errorHandler(KafkaOperations<?, ?> template) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(template,
                (record, e) -> new TopicPartition(Topics.deadLetter(record.topic()), record.partition()));
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, ATTEMPTS - 1));
    }

    private DeadLetters() {}
}
