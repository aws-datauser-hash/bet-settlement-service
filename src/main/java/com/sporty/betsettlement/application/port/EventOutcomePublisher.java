package com.sporty.betsettlement.application.port;

import com.sporty.betsettlement.domain.EventOutcome;
import com.sporty.betsettlement.exceptions.MessagePublishingException;

/**
 * Outbound port: hands an event outcome over to the messaging infrastructure. Implemented with Kafka.
 */
public interface EventOutcomePublisher {

    /**
     * Publishes the outcome and returns once the broker has acknowledged it.
     *
     * @throws MessagePublishingException if the outcome could not be published
     */
    void publish(EventOutcome outcome);
}
