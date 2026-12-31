package com.sporty.betsettlement.application.port;

import com.sporty.betsettlement.domain.BetSettlementMessage;
import com.sporty.betsettlement.exceptions.MessagePublishingException;

/**
 * Outbound port: hands a bet settlement request over to the messaging infrastructure. Implemented with
 * RocketMQ, or in-memory when no RocketMQ broker is available ({@code app.settlement.transport}).
 */
public interface BetSettlementPublisher {

    /**
     * Publishes the settlement request and returns once the transport has accepted it.
     *
     * @throws MessagePublishingException if the request could not be published
     */
    void publish(BetSettlementMessage settlement);
}
