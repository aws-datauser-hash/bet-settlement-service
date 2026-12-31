package com.sporty.betsettlement.payload.response;

import com.sporty.betsettlement.domain.EventOutcome;

/**
 * The event outcome that was accepted for publishing.
 */
public record EventOutcomeResponse(String eventId, String eventName, String eventWinnerId) {

    public static EventOutcomeResponse from(EventOutcome outcome) {
        return new EventOutcomeResponse(outcome.eventId(), outcome.eventName(), outcome.eventWinnerId());
    }
}
