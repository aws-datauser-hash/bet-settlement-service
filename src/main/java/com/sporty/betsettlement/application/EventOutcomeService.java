package com.sporty.betsettlement.application;

import com.sporty.betsettlement.application.port.EventOutcomePublisher;
import com.sporty.betsettlement.application.port.MessagePublishingException;
import com.sporty.betsettlement.domain.EventOutcome;
import org.springframework.stereotype.Service;

/**
 * Use case 1: publish a sports event outcome so the bets on that event get settled.
 */
@Service
public class EventOutcomeService {

    private final EventOutcomePublisher eventOutcomePublisher;

    public EventOutcomeService(EventOutcomePublisher eventOutcomePublisher) {
        this.eventOutcomePublisher = eventOutcomePublisher;
    }

    /**
     * Publishes the outcome. Matching and settling the bets happens asynchronously, after the
     * outcome has been consumed from Kafka.
     *
     * @throws MessagePublishingException if the outcome could not be handed over to the broker
     */
    public void publishOutcome(EventOutcome outcome) {
        eventOutcomePublisher.publish(outcome);
    }
}
