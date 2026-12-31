package com.sporty.betsettlement.payload.request;

import com.sporty.betsettlement.domain.Bet;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Body of {@code POST /api/v1/bets}. {@code eventWinnerId} is the selection the user backs to win the event.
 */
public record PlaceBetRequest(
        @NotBlank @Size(max = Bet.MAX_ID_LENGTH) String userId,
        @NotBlank @Size(max = Bet.MAX_ID_LENGTH) String eventId,
        @NotBlank @Size(max = Bet.MAX_ID_LENGTH) String eventMarketId,
        @NotBlank @Size(max = Bet.MAX_ID_LENGTH) String eventWinnerId,
        @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal betAmount) {

    public Bet toBet() {
        return Bet.place(userId, eventId, eventMarketId, eventWinnerId, betAmount);
    }
}
