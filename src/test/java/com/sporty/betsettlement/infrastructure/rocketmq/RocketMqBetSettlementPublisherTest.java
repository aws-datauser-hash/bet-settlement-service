package com.sporty.betsettlement.infrastructure.rocketmq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sporty.betsettlement.application.port.MessagePublishingException;
import com.sporty.betsettlement.domain.BetSettlementMessage;
import java.math.BigDecimal;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageQueue;
import org.apache.rocketmq.remoting.exception.RemotingConnectException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

class RocketMqBetSettlementPublisherTest {

    private static final BetSettlementMessage SETTLEMENT = new BetSettlementMessage(
            7L, "USER-1", "EVT-1", "MATCH_WINNER", "Lions vs Tigers", "LIONS", new BigDecimal("10.00"));

    private final DefaultMQProducer producer = mock(DefaultMQProducer.class);
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final RocketMqBetSettlementPublisher publisher =
            new RocketMqBetSettlementPublisher(producer, jsonMapper, "bet-settlements");

    @Test
    void sendsOneJsonMessageKeyedByBetId() throws Exception {
        when(producer.send(any(Message.class))).thenReturn(sendResult(SendStatus.SEND_OK));

        publisher.publish(SETTLEMENT);

        ArgumentCaptor<Message> sent = ArgumentCaptor.forClass(Message.class);
        verify(producer).send(sent.capture());
        Message message = sent.getValue();
        assertThat(message.getTopic()).isEqualTo("bet-settlements");
        assertThat(message.getKeys()).isEqualTo("7");
        assertThat(message.getTags()).isEqualTo(RocketMqBetSettlementPublisher.TAG);
        assertThat(jsonMapper.readValue(message.getBody(), BetSettlementMessage.class)).isEqualTo(SETTLEMENT);
    }

    @Test
    void failsWhenTheBrokerDoesNotConfirmTheMessage() throws Exception {
        when(producer.send(any(Message.class))).thenReturn(sendResult(SendStatus.FLUSH_DISK_TIMEOUT));

        assertThatExceptionOfType(MessagePublishingException.class)
                .isThrownBy(() -> publisher.publish(SETTLEMENT))
                .withMessageContaining("FLUSH_DISK_TIMEOUT");
    }

    @Test
    void failsWhenTheBrokerCannotBeReached() throws Exception {
        when(producer.send(any(Message.class))).thenThrow(new RemotingConnectException("127.0.0.1:10911"));

        assertThatExceptionOfType(MessagePublishingException.class)
                .isThrownBy(() -> publisher.publish(SETTLEMENT))
                .withMessageContaining("bet 7")
                .withCauseInstanceOf(RemotingConnectException.class);
    }

    private static SendResult sendResult(SendStatus status) {
        return new SendResult(status, "msg-1", "offset-msg-1", new MessageQueue("bet-settlements", "broker-a", 0), 0L);
    }
}
