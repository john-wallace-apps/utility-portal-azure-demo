package com.demoutility.messaging;

import com.demoutility.contracts.events.Topics;
import org.apache.kafka.common.TopicPartition;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer.HeaderNames.HeadersToAdd;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.BackOffExecution;
import org.springframework.util.backoff.FixedBackOff;

/**
 * events.md "Poison messages": after 3 failed attempts a consumer writes the record to {@code <topic>.dlt}
 * (Topics.deadLetter; Spring's own default suffix is ".DLT", which no topic is created for) on the same
 * partition, and moves on. The ops console's dead-letter tile counts it.
 *
 * <p>Class 4: the dead-letter record carries NO exception message or stack-trace header (NIS-17 counsel,
 * Risk F1). A message can quote customer data whatever the consumer throws: the Postgres driver's "Failing
 * row contains (...)", a parser quoting its input, a client quoting a response body. The record keeps the
 * class names only: {@code kafka_dlt-exception-fqcn} (Spring's listener wrapper) and
 * {@code kafka_dlt-exception-cause-fqcn} (the root cause, e.g. Refused: the header that says why), plus the
 * original topic, partition and offset.
 */
public final class DeadLetters {

    /** 3 attempts in all: the first and 2 retries, 1 s apart. */
    public static final int ATTEMPTS = 3;

    /** events.md: a failed lookup is retried 1 s, 10 s, 60 s, then every 60 s, outside the 3 attempts. */
    private static final long[] TRANSIENT_STEPS_MS = {1_000L, 10_000L, 60_000L};

    public static DefaultErrorHandler errorHandler(KafkaOperations<?, ?> template) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(template,
                (record, e) -> new TopicPartition(Topics.deadLetter(record.topic()), record.partition()));
        recoverer.excludeHeader(HeadersToAdd.EX_MSG, HeadersToAdd.EX_STACKTRACE);
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, ATTEMPTS - 1));
    }

    /**
     * As {@link #errorHandler(KafkaOperations)}, but a failure caused by {@code transientType} (a dependency
     * that is down, not a bad record) is retried 1 s, 10 s, 60 s and then every 60 s for as long as it
     * lasts, and never dead-lettered. The partition waits meanwhile, so per-key order holds. A record whose
     * failure changes kind starts its count again (resetStateOnExceptionChange), so a dependency that comes
     * back and answers "unknown" still sends the record to the dead-letter topic after 3 attempts.
     */
    public static DefaultErrorHandler errorHandler(KafkaOperations<?, ?> template, Class<? extends Exception> transientType) {
        return errorHandler(template, transientType, TRANSIENT_STEPS_MS);
    }

    /** As above with other steps (tests shorten them); the last step repeats forever. */
    public static DefaultErrorHandler errorHandler(KafkaOperations<?, ?> template, Class<? extends Exception> transientType,
            long... stepsMs) {
        if (stepsMs.length == 0) {
            throw new IllegalArgumentException("at least one retry step");
        }
        long[] steps = stepsMs.clone();
        DefaultErrorHandler handler = errorHandler(template);
        handler.setResetStateOnExceptionChange(true);
        handler.setBackOffFunction((record, e) -> causedBy(e, transientType) ? untilItWorks(steps) : null);
        return handler;
    }

    /** The listener's exception arrives wrapped (ListenerExecutionFailedException): look down the cause chain. */
    static boolean causedBy(Throwable e, Class<? extends Exception> type) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }

    /** Each step in turn, then the last forever: never STOP, so never recovered to the dead-letter topic. */
    static BackOff untilItWorks(long[] steps) {
        return () -> new BackOffExecution() {
            private int step;

            @Override
            public long nextBackOff() {
                return steps[Math.min(step++, steps.length - 1)];
            }
        };
    }

    private DeadLetters() {}
}
