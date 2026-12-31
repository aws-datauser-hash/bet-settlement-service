package com.sporty.betsettlement.infrastructure.rocketmq;

import com.sporty.betsettlement.application.BetSettlementService;
import com.sporty.betsettlement.domain.BetSettlementMessage;
import java.util.List;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyContext;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.common.message.MessageExt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Use case 5: consumes settlement requests from {@code bet-settlements} and settles the bets.
 *
 * <ul>
 *   <li>Success acknowledges the message.</li>
 *   <li>A failure asks RocketMQ to redeliver the message later, with increasing delays. After the last
 *       retry the broker moves it to the consumer group's dead-letter queue.</li>
 *   <li>A message that cannot be read goes straight to the dead-letter queue, because redelivering it
 *       cannot help.</li>
 * </ul>
 */
class BetSettlementMessageListener implements MessageListenerConcurrently {

    /** Delay level -1 tells the broker to skip the retries and dead-letter the message at once. */
    static final int STRAIGHT_TO_DEAD_LETTER_QUEUE = -1;

    private static final Logger log = LoggerFactory.getLogger(BetSettlementMessageListener.class);

    private final JsonMapper jsonMapper;
    private final BetSettlementService betSettlementService;

    BetSettlementMessageListener(JsonMapper jsonMapper, BetSettlementService betSettlementService) {
        this.jsonMapper = jsonMapper;
        this.betSettlementService = betSettlementService;
    }

    @Override
    public ConsumeConcurrentlyStatus consumeMessage(List<MessageExt> messages, ConsumeConcurrentlyContext context) {
        // The consumer receives one message per call (batch size 1), so a failure only redelivers that one.
        for (MessageExt message : messages) {
            BetSettlementMessage settlement = read(message);
            if (settlement == null) {
                context.setDelayLevelWhenNextConsume(STRAIGHT_TO_DEAD_LETTER_QUEUE);
                return ConsumeConcurrentlyStatus.RECONSUME_LATER;
            }
            try {
                betSettlementService.settle(settlement);
            } catch (RuntimeException e) {
                log.warn("Settling bet {} failed on attempt {}; RocketMQ will redeliver the message",
                        settlement.betId(), message.getReconsumeTimes() + 1, e);
                return ConsumeConcurrentlyStatus.RECONSUME_LATER;
            }
        }
        return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
    }

    /** Returns the settlement request in the message, or {@code null} if the message cannot be read. */
    private BetSettlementMessage read(MessageExt message) {
        try {
            BetSettlementMessage settlement = jsonMapper.readValue(message.getBody(), BetSettlementMessage.class);
            if (settlement != null) {
                return settlement;
            }
            log.error("Moving message {} (key {}) to the dead-letter queue: it carries no settlement request",
                    message.getMsgId(), message.getKeys());
        } catch (JacksonException e) {
            log.error("Moving unreadable message {} (key {}) to the dead-letter queue: {}", message.getMsgId(),
                    message.getKeys(), e.getMessage());
        }
        return null;
    }
}
