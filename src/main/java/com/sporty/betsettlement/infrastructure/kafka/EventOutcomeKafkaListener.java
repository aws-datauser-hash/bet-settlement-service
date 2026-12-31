package com.sporty.betsettlement.infrastructure.kafka;

import com.sporty.betsettlement.application.BetMatchingService;
import com.sporty.betsettlement.domain.EventOutcome;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Use case 2: consumes event outcomes from the {@code event-outcomes} topic and hands them to bet
 * matching. Failures go to the container's error handler, which retries and then gives up (see
 * {@link KafkaConfig#kafkaErrorHandler()}).
 */
@Component
class EventOutcomeKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(EventOutcomeKafkaListener.class);

    private final BetMatchingService betMatchingService;

    EventOutcomeKafkaListener(BetMatchingService betMatchingService) {
        this.betMatchingService = betMatchingService;
    }

    @KafkaListener(topics = "${app.kafka.event-outcomes.topic}")
    void onEventOutcome(ConsumerRecord<String, EventOutcome> record) {
        EventOutcome outcome = record.value();
        if (outcome == null) {
            log.warn("Ignoring empty record {}-{}@{} (key {})", record.topic(), record.partition(),
                    record.offset(), record.key());
            return;
        }
        log.info("Received outcome of event {} from {}-{} at offset {}", outcome.eventId(), record.topic(),
                record.partition(), record.offset());
        betMatchingService.dispatchSettlements(outcome);
    }
}
