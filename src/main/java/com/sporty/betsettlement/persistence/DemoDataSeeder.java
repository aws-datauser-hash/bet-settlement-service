package com.sporty.betsettlement.persistence;

import com.sporty.betsettlement.domain.Bet;
import java.math.BigDecimal;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Loads a few pending bets on startup so the flow can be tried straight away. The database is in-memory,
 * so it starts empty on every run. Turn this off with {@code app.demo-data.enabled=false}.
 */
@Component
@ConditionalOnProperty(name = "app.demo-data.enabled", havingValue = "true")
class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final String MATCH_WINNER = "MATCH_WINNER";

    private final BetRepository betRepository;

    DemoDataSeeder(BetRepository betRepository) {
        this.betRepository = betRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (betRepository.count() > 0) {
            return;
        }
        List<Bet> bets = betRepository.saveAll(List.of(
                Bet.place("USER-1", "EVT-1", MATCH_WINNER, "LIONS", new BigDecimal("10.00")),
                Bet.place("USER-2", "EVT-1", MATCH_WINNER, "TIGERS", new BigDecimal("25.50")),
                Bet.place("USER-3", "EVT-1", MATCH_WINNER, "LIONS", new BigDecimal("5.00")),
                Bet.place("USER-1", "EVT-2", MATCH_WINNER, "WOLVES", new BigDecimal("40.00")),
                Bet.place("USER-4", "EVT-2", MATCH_WINNER, "EAGLES", new BigDecimal("15.00"))));
        log.info("Seeded {} demo bets:", bets.size());
        bets.forEach(bet -> log.info("  {}", bet));
    }
}
