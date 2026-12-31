package com.sporty.betsettlement.infrastructure.kafka;

import com.sporty.betsettlement.application.port.EventOutcomePublisher;
import com.sporty.betsettlement.application.port.MessagePublishingException;
import com.sporty.betsettlement.domain.EventOutcome;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.KafkaException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes event outcomes to the {@code event-outcomes} topic as JSON.
 */
@Component
class KafkaEventOutcomePublisher implements EventOutcomePublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventOutcomePublisher.class);

    private final KafkaTemplate<String, EventOutcome> kafkaTemplate;
    private final EventOutcomeKafkaProperties properties;

    KafkaEventOutcomePublisher(KafkaTemplate<String, EventOutcome> kafkaTemplate,
            EventOutcomeKafkaProperties properties) {
        this.kafkaTemplate = kafkaTemplate;
        this.properties = properties;
    }

    /**
     * Sends the outcome keyed by its event ID, so every outcome of an event lands on the same partition
     * and keeps its order. Waits for the broker's acknowledgement, so the API only reports success once
     * Kafka has stored the outcome.
     */
    @Override
    public void publish(EventOutcome outcome) {
        try {
            RecordMetadata metadata = kafkaTemplate.send(properties.topic(), outcome.eventId(), outcome)
                    .get(properties.sendTimeout().toMillis(), TimeUnit.MILLISECONDS)
                    .getRecordMetadata();
            log.info("Published outcome of event {} (winner {}) to {}-{} at offset {}", outcome.eventId(),
                    outcome.eventWinnerId(), metadata.topic(), metadata.partition(), metadata.offset());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MessagePublishingException(
                    "Interrupted while publishing the outcome of event " + outcome.eventId(), e);
        } catch (ExecutionException | TimeoutException | KafkaException
                | org.springframework.kafka.KafkaException e) {
            // KafkaTemplate throws Spring's KafkaException ("Send failed") when the producer fails at once,
            // e.g. when Kafka is unreachable and no metadata arrives within max.block.ms. The producer's
            // own KafkaException covers failures such as a closed producer.
            throw new MessagePublishingException(
                    "Could not publish the outcome of event " + outcome.eventId() + " to Kafka", e);
        }
    }
}
