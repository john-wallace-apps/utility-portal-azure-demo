package com.demoutility.messaging;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.support.ProducerListener;

/**
 * Replaces Spring Kafka's default producer listener, which logs the record key (an account id) and the
 * payload on a failed send (NIS-19 review F7, class 4). Logs the topic and the exception class only.
 * Register it as a bean: Spring Boot's KafkaTemplate, and so the dead-letter recoverer, picks it up.
 */
public class QuietProducerListener implements ProducerListener<Object, Object> {

    private static final Logger log = LoggerFactory.getLogger(QuietProducerListener.class);

    @Override
    public void onError(ProducerRecord<Object, Object> record, RecordMetadata metadata, Exception e) {
        log.warn("send to {} failed ({})", record.topic(), e.getClass().getSimpleName());
    }
}
