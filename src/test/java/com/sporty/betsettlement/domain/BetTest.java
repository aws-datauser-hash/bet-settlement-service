package com.sporty.betsettlement.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BetTest {

    private static final Instant SETTLED_AT = Instant.parse("2026-12-31T12:00:00Z");

    @Test
    void newBetIsPending() {
        Bet bet = betOnLions();

        assertThat(bet.getStatus()).isEqualTo(BetStatus.PENDING);
        assertThat(bet.getSettledAt()).isNull();
    }

    @Test
    void betIsWonWhenTheBackedSelectionWins() {
        Bet bet = betOnLions();

        boolean settled = bet.settle(outcome("EVT-1", "LIONS"), SETTLED_AT);

        assertThat(settled).isTrue();
        assertThat(bet.getStatus()).isEqualTo(BetStatus.WON);
        assertThat(bet.getSettledAt()).isEqualTo(SETTLED_AT);
    }

    @Test
    void betIsLostWhenAnotherSelectionWins() {
        Bet bet = betOnLions();

        boolean settled = bet.settle(outcome("EVT-1", "TIGERS"), SETTLED_AT);

        assertThat(settled).isTrue();
        assertThat(bet.getStatus()).isEqualTo(BetStatus.LOST);
        assertThat(bet.getSettledAt()).isEqualTo(SETTLED_AT);
    }

    @Test
    void settlingAnAlreadySettledBetChangesNothing() {
        Bet bet = betOnLions();
        bet.settle(outcome("EVT-1", "LIONS"), SETTLED_AT);

        boolean settledAgain = bet.settle(outcome("EVT-1", "TIGERS"), SETTLED_AT.plusSeconds(60));

        assertThat(settledAgain).isFalse();
        assertThat(bet.getStatus()).isEqualTo(BetStatus.WON);
        assertThat(bet.getSettledAt()).isEqualTo(SETTLED_AT);
    }

    @Test
    void outcomeOfAnotherEventCannotSettleTheBet() {
        Bet bet = betOnLions();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> bet.settle(outcome("EVT-2", "LIONS"), SETTLED_AT))
                .withMessageContaining("EVT-2");
        assertThat(bet.getStatus()).isEqualTo(BetStatus.PENDING);
    }

    @Test
    void amountIsStoredWithTwoDecimals() {
        Bet bet = Bet.place("USER-1", "EVT-1", "MATCH_WINNER", "LIONS", new BigDecimal("10"));

        assertThat(bet.getBetAmount()).isEqualTo(new BigDecimal("10.00"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-5.00", "1.005", "123456789012345678"})
    void invalidAmountsAreRejected(String amount) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Bet.place("USER-1", "EVT-1", "MATCH_WINNER", "LIONS", new BigDecimal(amount)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void blankIdentifiersAreRejected(String blank) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Bet.place(blank, "EVT-1", "MATCH_WINNER", "LIONS", BigDecimal.TEN));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Bet.place("USER-1", "EVT-1", "MATCH_WINNER", blank, BigDecimal.TEN));
    }

    private static Bet betOnLions() {
        return Bet.place("USER-1", "EVT-1", "MATCH_WINNER", "LIONS", new BigDecimal("10.00"));
    }

    private static EventOutcome outcome(String eventId, String winnerId) {
        return new EventOutcome(eventId, "Lions vs Tigers", winnerId);
    }
}
