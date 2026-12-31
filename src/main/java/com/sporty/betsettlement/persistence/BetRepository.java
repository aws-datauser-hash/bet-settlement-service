package com.sporty.betsettlement.persistence;

import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.domain.BetStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BetRepository extends JpaRepository<Bet, Long> {

    /**
     * The bets on an event that are in the given status. With {@link BetStatus#PENDING} these are the
     * bets that still need to be settled. The query uses the {@code idx_bets_event_status} index.
     */
    List<Bet> findByEventIdAndStatus(String eventId, BetStatus status);

    List<Bet> findByEventIdOrderByIdAsc(String eventId);
}
