package com.sporty.betsettlement.application;

import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.exceptions.BetNotFoundException;
import com.sporty.betsettlement.persistence.BetRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Places bets and looks them up, so the settlement flow can be tried out and its result seen.
 */
@Service
public class BetService {

    private static final Logger log = LoggerFactory.getLogger(BetService.class);

    private final BetRepository betRepository;

    public BetService(BetRepository betRepository) {
        this.betRepository = betRepository;
    }

    /** Stores a newly placed bet and returns it with its ID. */
    @Transactional
    public Bet placeBet(Bet bet) {
        Bet placed = betRepository.save(bet);
        log.info("Placed {}", placed);
        return placed;
    }

    /**
     * @throws BetNotFoundException if there is no bet with this ID
     */
    @Transactional(readOnly = true)
    public Bet getBet(long betId) {
        return betRepository.findById(betId).orElseThrow(() -> new BetNotFoundException(betId));
    }

    /** All bets, in the order they were placed. */
    @Transactional(readOnly = true)
    public List<Bet> findAllBets() {
        return betRepository.findAll(Sort.by("id"));
    }

    /** The bets on one event, in the order they were placed. */
    @Transactional(readOnly = true)
    public List<Bet> findBetsOnEvent(String eventId) {
        return betRepository.findByEventIdOrderByIdAsc(eventId);
    }
}
