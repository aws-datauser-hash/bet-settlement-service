package com.sporty.betsettlement.infrastructure.kafka;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sporty.betsettlement.application.port.MessagePublishingException;
import com.sporty.betsettlement.domain.EventOutcome;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

class KafkaEventOutcomePublisherTest {

    private static final EventOutcome OUTCOME = new EventOutcome("EVT-1", "Lions vs Tigers", "LIONS");

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, EventOutcome> kafkaTemplate = mock(KafkaTemplate.class);

    private final KafkaEventOutcomePublisher publisher = new KafkaEventOutcomePublisher(kafkaTemplate,
            new EventOutcomeKafkaProperties("event-outcomes", 1, (short) 1, Duration.ofMillis(200)));

    @Test
    void sendsTheOutcomeKeyedByEventId() {
        when(kafkaTemplate.send("event-outcomes", "EVT-1", OUTCOME))
                .thenReturn(CompletableFuture.completedFuture(sendResult()));

        publisher.publish(OUTCOME);

        verify(kafkaTemplate).send("event-outcomes", "EVT-1", OUTCOME);
    }

    @Test
    void failsWhenKafkaRejectsTheOutcome() {
        when(kafkaTemplate.send(anyString(), anyString(), any(EventOutcome.class)))
                .thenReturn(CompletableFuture.failedFuture(new TimeoutException("Kafka is down")));

        assertThatExceptionOfType(MessagePublishingException.class)
                .isThrownBy(() -> publisher.publish(OUTCOME))
                .withMessageContaining("EVT-1");
    }

    @Test
    void failsWhenKafkaCannotBeReachedAtAll() {
        // What KafkaTemplate does when the producer gets no metadata within max.block.ms.
        when(kafkaTemplate.send(anyString(), anyString(), any(EventOutcome.class))).thenThrow(
                new org.springframework.kafka.KafkaException("Send failed",
                        new TimeoutException("Topic event-outcomes not present in metadata after 5000 ms.")));

        assertThatExceptionOfType(MessagePublishingException.class)
                .isThrownBy(() -> publisher.publish(OUTCOME))
                .withMessageContaining("EVT-1");
    }

    @Test
    void failsWhenKafkaDoesNotAcknowledgeInTime() {
        when(kafkaTemplate.send(anyString(), anyString(), any(EventOutcome.class)))
                .thenReturn(new CompletableFuture<>());

        assertThatExceptionOfType(MessagePublishingException.class)
                .isThrownBy(() -> publisher.publish(OUTCOME))
                .withMessageContaining("EVT-1");
    }

    private static SendResult<String, EventOutcome> sendResult() {
        return new SendResult<>(new ProducerRecord<>("event-outcomes", "EVT-1", OUTCOME),
                new RecordMetadata(new TopicPartition("event-outcomes", 0), 42L, 0, 0L, 5, 60));
    }
}
