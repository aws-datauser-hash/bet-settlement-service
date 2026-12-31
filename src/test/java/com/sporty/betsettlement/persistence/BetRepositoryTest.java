package com.sporty.betsettlement.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.domain.BetStatus;
import com.sporty.betsettlement.domain.EventOutcome;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

@DataJpaTest
class BetRepositoryTest {

    @Autowired
    private BetRepository betRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void findsOnlyThePendingBetsOfTheGivenEvent() {
        Bet pendingOnEvent1 = betRepository.save(bet("USER-1", "EVT-1", "LIONS"));
        Bet settledOnEvent1 = bet("USER-2", "EVT-1", "TIGERS");
        settledOnEvent1.settle(new EventOutcome("EVT-1", "Lions vs Tigers", "LIONS"), Instant.now());
        betRepository.save(settledOnEvent1);
        betRepository.save(bet("USER-3", "EVT-2", "WOLVES"));

        assertThat(betRepository.findByEventIdAndStatus("EVT-1", BetStatus.PENDING))
                .extracting(Bet::getId)
                .containsExactly(pendingOnEvent1.getId());
    }

    @Test
    void persistsAllBetFields() {
        Bet loaded = entityManager.persistFlushFind(bet("USER-1", "EVT-1", "LIONS"));

        assertThat(loaded.getId()).isNotNull();
        assertThat(loaded.getUserId()).isEqualTo("USER-1");
        assertThat(loaded.getEventId()).isEqualTo("EVT-1");
        assertThat(loaded.getEventMarketId()).isEqualTo("MATCH_WINNER");
        assertThat(loaded.getEventWinnerId()).isEqualTo("LIONS");
        assertThat(loaded.getBetAmount()).isEqualByComparingTo("12.50");
        assertThat(loaded.getStatus()).isEqualTo(BetStatus.PENDING);
    }

    private static Bet bet(String userId, String eventId, String backedWinnerId) {
        return Bet.place(userId, eventId, "MATCH_WINNER", backedWinnerId, new BigDecimal("12.50"));
    }
}
