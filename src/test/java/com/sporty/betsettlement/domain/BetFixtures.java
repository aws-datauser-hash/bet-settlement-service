package com.sporty.betsettlement.domain;

import java.math.BigDecimal;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Bets as they would come out of the database, for tests that do not use one.
 */
public final class BetFixtures {

    public static final String MARKET = "MATCH_WINNER";
    public static final BigDecimal STAKE = new BigDecimal("10.00");

    private BetFixtures() {
    }

    public static Bet pendingBet(long id, String userId, String eventId, String backedWinnerId) {
        Bet bet = Bet.place(userId, eventId, MARKET, backedWinnerId, STAKE);
        ReflectionTestUtils.setField(bet, "id", id);
        return bet;
    }
}
