package com.sporty.betsettlement.domain;

import org.springframework.util.Assert;

/**
 * The result of a sports event: which selection (team or player) won it.
 * This is also the payload of the {@code event-outcomes} Kafka topic.
 *
 * @param eventId       identifier of the finished event
 * @param eventName     human-readable name of the event, e.g. "Lions vs Tigers"
 * @param eventWinnerId identifier of the selection that won the event
 */
public record EventOutcome(String eventId, String eventName, String eventWinnerId) {

    public EventOutcome {
        Assert.hasText(eventId, "eventId must not be blank");
        Assert.hasText(eventName, "eventName must not be blank");
        Assert.hasText(eventWinnerId, "eventWinnerId must not be blank");
    }
}
