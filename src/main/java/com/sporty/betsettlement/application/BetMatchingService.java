package com.sporty.betsettlement.application;

import com.sporty.betsettlement.application.port.BetSettlementPublisher;
import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.domain.BetSettlementMessage;
import com.sporty.betsettlement.domain.BetStatus;
import com.sporty.betsettlement.domain.EventOutcome;
import com.sporty.betsettlement.persistence.BetRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Use case 3: matches an event outcome to the bets that need to be settled. It then hands each bet over
 * for settlement (use case 4).
 */
@Service
public class BetMatchingService {

    private static final Logger log = LoggerFactory.getLogger(BetMatchingService.class);

    private final BetRepository betRepository;
    private final BetSettlementPublisher settlementPublisher;

    public BetMatchingService(BetRepository betRepository, BetSettlementPublisher settlementPublisher) {
        this.betRepository = betRepository;
        this.settlementPublisher = settlementPublisher;
    }

    /**
     * Publishes one settlement request for every pending bet on the outcome's event.
     *
     * <p>If publishing fails part-way, the exception makes Kafka redeliver the outcome and the bets are
     * matched again. That is safe: bets settled in the meantime are no longer pending, and duplicate
     * requests are ignored when they are consumed.
     *
     * @return the number of settlement requests published
     */
    public int dispatchSettlements(EventOutcome outcome) {
        List<Bet> pendingBets = betRepository.findByEventIdAndStatus(outcome.eventId(), BetStatus.PENDING);
        if (pendingBets.isEmpty()) {
            log.info("No pending bets on event {}; nothing to settle", outcome.eventId());
            return 0;
        }
        log.info("Event {} was won by {}: dispatching settlement of {} pending bet(s)", outcome.eventId(),
                outcome.eventWinnerId(), pendingBets.size());
        pendingBets.forEach(bet -> settlementPublisher.publish(BetSettlementMessage.of(bet, outcome)));
        return pendingBets.size();
    }
}
