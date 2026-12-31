package com.sporty.betsettlement.application;

import static com.sporty.betsettlement.domain.BetFixtures.MARKET;
import static com.sporty.betsettlement.domain.BetFixtures.STAKE;
import static com.sporty.betsettlement.domain.BetFixtures.pendingBet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sporty.betsettlement.application.BetSettlementService.SettlementResult;
import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.domain.BetSettlementMessage;
import com.sporty.betsettlement.domain.BetStatus;
import com.sporty.betsettlement.domain.EventOutcome;
import com.sporty.betsettlement.persistence.BetRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BetSettlementServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-31T12:00:00Z");

    private final BetRepository betRepository = mock(BetRepository.class);
    private final BetSettlementService service =
            new BetSettlementService(betRepository, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void settlesAPendingBetAgainstTheOutcome() {
        Bet bet = pendingBet(7L, "USER-1", "EVT-1", "LIONS");
        when(betRepository.findById(7L)).thenReturn(Optional.of(bet));

        SettlementResult result = service.settle(settlementOfBet(7L, "LIONS"));

        assertThat(result).isEqualTo(SettlementResult.SETTLED);
        assertThat(bet.getStatus()).isEqualTo(BetStatus.WON);
        assertThat(bet.getSettledAt()).isEqualTo(NOW);
        verify(betRepository).save(bet);
    }

    @Test
    void ignoresARepeatedRequestForAnAlreadySettledBet() {
        Bet bet = pendingBet(7L, "USER-1", "EVT-1", "LIONS");
        bet.settle(new EventOutcome("EVT-1", "Lions vs Tigers", "TIGERS"), NOW.minusSeconds(60));
        when(betRepository.findById(7L)).thenReturn(Optional.of(bet));

        SettlementResult result = service.settle(settlementOfBet(7L, "LIONS"));

        assertThat(result).isEqualTo(SettlementResult.ALREADY_SETTLED);
        assertThat(bet.getStatus()).isEqualTo(BetStatus.LOST);
        assertThat(bet.getSettledAt()).isEqualTo(NOW.minusSeconds(60));
        verify(betRepository, never()).save(any());
    }

    @Test
    void reportsARequestForAnUnknownBet() {
        when(betRepository.findById(99L)).thenReturn(Optional.empty());

        SettlementResult result = service.settle(settlementOfBet(99L, "LIONS"));

        assertThat(result).isEqualTo(SettlementResult.BET_NOT_FOUND);
        verify(betRepository, never()).save(any());
    }

    private static BetSettlementMessage settlementOfBet(long betId, String eventWinnerId) {
        return new BetSettlementMessage(betId, "USER-1", "EVT-1", MARKET, "Lions vs Tigers", eventWinnerId, STAKE);
    }
}
