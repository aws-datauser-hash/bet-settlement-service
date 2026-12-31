package com.sporty.betsettlement.domain;

import java.math.BigDecimal;
import org.springframework.util.Assert;

/**
 * Request to settle one bet against the outcome of its event: the payload of the
 * {@code bet-settlements} RocketMQ topic.
 *
 * <p>Settlement only needs the bet ID and the outcome. The bet's user, market and amount are included
 * too, so downstream consumers (a wallet service, for example) do not have to look the bet up.
 *
 * @param betId         the bet to settle
 * @param userId        owner of the bet
 * @param eventId       event the bet is on
 * @param eventMarketId market the bet is on
 * @param eventName     name of the event
 * @param eventWinnerId the actual winner, as reported by the event outcome
 * @param betAmount     the stake
 */
public record BetSettlementMessage(
        Long betId,
        String userId,
        String eventId,
        String eventMarketId,
        String eventName,
        String eventWinnerId,
        BigDecimal betAmount) {

    public BetSettlementMessage {
        Assert.notNull(betId, "betId must not be null");
        Assert.hasText(eventId, "eventId must not be blank");
        Assert.hasText(eventName, "eventName must not be blank");
        Assert.hasText(eventWinnerId, "eventWinnerId must not be blank");
    }

    /**
     * Builds the settlement request for a bet that the outcome of its event has to settle.
     */
    public static BetSettlementMessage of(Bet bet, EventOutcome outcome) {
        Assert.isTrue(bet.getEventId().equals(outcome.eventId()),
                () -> "Bet " + bet.getId() + " is not on event " + outcome.eventId());
        return new BetSettlementMessage(bet.getId(), bet.getUserId(), bet.getEventId(), bet.getEventMarketId(),
                outcome.eventName(), outcome.eventWinnerId(), bet.getBetAmount());
    }

    /**
     * The event outcome to settle the bet against.
     */
    public EventOutcome toEventOutcome() {
        return new EventOutcome(eventId, eventName, eventWinnerId);
    }
}
