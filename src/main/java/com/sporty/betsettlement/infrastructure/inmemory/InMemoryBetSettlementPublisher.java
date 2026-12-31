package com.sporty.betsettlement.infrastructure.inmemory;

import com.sporty.betsettlement.application.BetSettlementService;
import com.sporty.betsettlement.application.port.BetSettlementPublisher;
import com.sporty.betsettlement.domain.BetSettlementMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Settlement transport for running without a RocketMQ broker ({@code app.settlement.transport=in-memory}),
 * as the assignment allows. It logs the payload that would be sent to {@code bet-settlements}, then
 * hands it straight to the settlement use case, as the RocketMQ consumer would.
 */
@Component
@ConditionalOnProperty(name = "app.settlement.transport", havingValue = "in-memory")
class InMemoryBetSettlementPublisher implements BetSettlementPublisher {

    private static final Logger log = LoggerFactory.getLogger(InMemoryBetSettlementPublisher.class);

    private final BetSettlementService betSettlementService;
    private final JsonMapper jsonMapper;

    InMemoryBetSettlementPublisher(BetSettlementService betSettlementService, JsonMapper jsonMapper) {
        this.betSettlementService = betSettlementService;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void publish(BetSettlementMessage settlement) {
        log.info("[in-memory transport] bet-settlements <- {}", jsonMapper.writeValueAsString(settlement));
        betSettlementService.settle(settlement);
    }
}
