package com.sporty.betsettlement.payload.request;

import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.domain.EventOutcome;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/event-outcomes}.
 */
public record PublishEventOutcomeRequest(
        @NotBlank @Size(max = Bet.MAX_ID_LENGTH) String eventId,
        @NotBlank @Size(max = 255) String eventName,
        @NotBlank @Size(max = Bet.MAX_ID_LENGTH) String eventWinnerId) {

    public EventOutcome toEventOutcome() {
        return new EventOutcome(eventId, eventName, eventWinnerId);
    }
}
