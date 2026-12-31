package com.sporty.betsettlement.application;

import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.domain.BetSettlementMessage;
import com.sporty.betsettlement.persistence.BetRepository;
import java.time.Clock;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case 5: settles one bet.
 *
 * <p>Settlement requests are delivered at least once, so this is idempotent: a request for a bet that
 * is already settled changes nothing. If two requests for the same bet race, optimistic locking on
 * {@link Bet} makes one of them fail, and its redelivery is then ignored as a duplicate.
 */
@Service
public class BetSettlementService {

    private static final Logger log = LoggerFactory.getLogger(BetSettlementService.class);

    private final BetRepository betRepository;
    private final Clock clock;

    public BetSettlementService(BetRepository betRepository, Clock clock) {
        this.betRepository = betRepository;
        this.clock = clock;
    }

    @Transactional
    public SettlementResult settle(BetSettlementMessage settlement) {
        Optional<Bet> found = betRepository.findById(settlement.betId());
        if (found.isEmpty()) {
            log.warn("Cannot settle bet {}: no such bet", settlement.betId());
            return SettlementResult.BET_NOT_FOUND;
        }
        Bet bet = found.get();
        if (!bet.settle(settlement.toEventOutcome(), clock.instant())) {
            log.info("Bet {} is already settled as {}; ignoring duplicate settlement request", bet.getId(),
                    bet.getStatus());
            return SettlementResult.ALREADY_SETTLED;
        }
        betRepository.save(bet);
        log.info("Bet {} settled as {}: user {} backed {} on event {}, winner was {}, stake {}", bet.getId(),
                bet.getStatus(), bet.getUserId(), bet.getEventWinnerId(), bet.getEventId(),
                settlement.eventWinnerId(), bet.getBetAmount());
        return SettlementResult.SETTLED;
    }

    /**
     * What {@link #settle(BetSettlementMessage)} did.
     */
    public enum SettlementResult {
        SETTLED,
        ALREADY_SETTLED,
        BET_NOT_FOUND
    }
}
