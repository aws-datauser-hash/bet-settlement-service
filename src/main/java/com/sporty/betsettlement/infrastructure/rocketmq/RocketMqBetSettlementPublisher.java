package com.sporty.betsettlement.infrastructure.rocketmq;

import com.sporty.betsettlement.application.port.BetSettlementPublisher;
import com.sporty.betsettlement.application.port.MessagePublishingException;
import com.sporty.betsettlement.domain.BetSettlementMessage;
import org.apache.rocketmq.client.exception.MQBrokerException;
import org.apache.rocketmq.client.exception.MQClientException;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.remoting.exception.RemotingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * Use case 4: sends settlement requests to the {@code bet-settlements} topic, one JSON message per bet.
 * The bet ID is the message key, so a bet's messages can be looked up in RocketMQ (for example with
 * {@code mqadmin queryMsgByKey}).
 */
class RocketMqBetSettlementPublisher implements BetSettlementPublisher {

    static final String TAG = "SETTLE_BET";

    private static final Logger log = LoggerFactory.getLogger(RocketMqBetSettlementPublisher.class);

    private final DefaultMQProducer producer;
    private final JsonMapper jsonMapper;
    private final String topic;

    RocketMqBetSettlementPublisher(DefaultMQProducer producer, JsonMapper jsonMapper, String topic) {
        this.producer = producer;
        this.jsonMapper = jsonMapper;
        this.topic = topic;
    }

    /**
     * Sends synchronously and only returns once the broker has stored the message. Any other outcome
     * throws, so the event outcome is redelivered by Kafka and the bet is matched again.
     */
    @Override
    public void publish(BetSettlementMessage settlement) {
        Message message = new Message(topic, TAG, String.valueOf(settlement.betId()),
                jsonMapper.writeValueAsBytes(settlement));
        SendResult result;
        try {
            result = producer.send(message);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MessagePublishingException(
                    "Interrupted while sending the settlement of bet " + settlement.betId(), e);
        } catch (MQClientException | RemotingException | MQBrokerException e) {
            throw new MessagePublishingException(
                    "Could not send the settlement of bet " + settlement.betId() + " to RocketMQ", e);
        }
        if (result.getSendStatus() != SendStatus.SEND_OK) {
            throw new MessagePublishingException("RocketMQ did not confirm the settlement of bet "
                    + settlement.betId() + ": " + result.getSendStatus());
        }
        log.info("Sent settlement of bet {} to RocketMQ topic {} (msgId {})", settlement.betId(), topic,
                result.getMsgId());
    }
}
