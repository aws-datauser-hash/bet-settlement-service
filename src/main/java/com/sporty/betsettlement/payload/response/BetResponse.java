package com.sporty.betsettlement.payload.response;

import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.domain.BetStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * A bet as the API returns it. {@code settledAt} is {@code null} while the bet is pending.
 */
public record BetResponse(
        Long betId,
        String userId,
        String eventId,
        String eventMarketId,
        String eventWinnerId,
        BigDecimal betAmount,
        BetStatus status,
        Instant settledAt) {

    public static BetResponse from(Bet bet) {
        return new BetResponse(bet.getId(), bet.getUserId(), bet.getEventId(), bet.getEventMarketId(),
                bet.getEventWinnerId(), bet.getBetAmount(), bet.getStatus(), bet.getSettledAt());
    }
}
