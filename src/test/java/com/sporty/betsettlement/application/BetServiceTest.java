package com.sporty.betsettlement.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.domain.BetFixtures;
import com.sporty.betsettlement.domain.BetStatus;
import com.sporty.betsettlement.exceptions.BetNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import(BetService.class)
class BetServiceTest {

    @Autowired
    private BetService betService;

    @Test
    void placesBetsAndListsThemInTheOrderTheyWerePlaced() {
        Bet first = betService.placeBet(bet("USER-1", "EVT-1", "LIONS"));
        Bet second = betService.placeBet(bet("USER-2", "EVT-2", "WOLVES"));
        Bet third = betService.placeBet(bet("USER-3", "EVT-1", "TIGERS"));

        assertThat(betService.getBet(first.getId()).getStatus()).isEqualTo(BetStatus.PENDING);
        assertThat(betService.findBetsOnEvent("EVT-1"))
                .extracting(Bet::getId)
                .containsExactly(first.getId(), third.getId());
        assertThat(betService.findAllBets())
                .extracting(Bet::getId)
                .containsExactly(first.getId(), second.getId(), third.getId());
    }

    @Test
    void failsToGetABetThatDoesNotExist() {
        assertThatExceptionOfType(BetNotFoundException.class)
                .isThrownBy(() -> betService.getBet(999))
                .withMessage("Bet 999 does not exist");
    }

    private static Bet bet(String userId, String eventId, String backedWinnerId) {
        return Bet.place(userId, eventId, BetFixtures.MARKET, backedWinnerId, BetFixtures.STAKE);
    }
}
