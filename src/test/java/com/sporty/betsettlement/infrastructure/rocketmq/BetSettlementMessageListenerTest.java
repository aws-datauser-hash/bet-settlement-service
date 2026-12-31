package com.sporty.betsettlement.infrastructure.rocketmq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.sporty.betsettlement.application.BetSettlementService;
import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.domain.BetSettlementMessage;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyContext;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.common.message.MessageQueue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import tools.jackson.databind.json.JsonMapper;

class BetSettlementMessageListenerTest {

    private static final BetSettlementMessage SETTLEMENT = new BetSettlementMessage(
            7L, "USER-1", "EVT-1", "MATCH_WINNER", "Lions vs Tigers", "LIONS", new BigDecimal("10.00"));

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final BetSettlementService settlementService = mock(BetSettlementService.class);
    private final BetSettlementMessageListener listener = new BetSettlementMessageListener(jsonMapper, settlementService);
    private final ConsumeConcurrentlyContext context =
            new ConsumeConcurrentlyContext(new MessageQueue("bet-settlements", "broker-a", 0));

    @Test
    void settlesTheBetAndAcknowledgesTheMessage() {
        ConsumeConcurrentlyStatus status =
                listener.consumeMessage(List.of(message(jsonMapper.writeValueAsBytes(SETTLEMENT))), context);

        assertThat(status).isEqualTo(ConsumeConcurrentlyStatus.CONSUME_SUCCESS);
        verify(settlementService).settle(SETTLEMENT);
    }

    @Test
    void asksForRedeliveryWhenSettlementFails() {
        when(settlementService.settle(any())).thenThrow(new ObjectOptimisticLockingFailureException(Bet.class, 7L));

        ConsumeConcurrentlyStatus status =
                listener.consumeMessage(List.of(message(jsonMapper.writeValueAsBytes(SETTLEMENT))), context);

        assertThat(status).isEqualTo(ConsumeConcurrentlyStatus.RECONSUME_LATER);
        assertThat(context.getDelayLevelWhenNextConsume()).isZero(); // the broker's normal retry schedule
    }

    @ParameterizedTest
    @ValueSource(strings = {"{this is not json", "{\"eventId\": \"EVT-1\"}", "null", ""})
    void sendsAnUnreadableMessageStraightToTheDeadLetterQueue(String body) {
        ConsumeConcurrentlyStatus status =
                listener.consumeMessage(List.of(message(body.getBytes(StandardCharsets.UTF_8))), context);

        assertThat(status).isEqualTo(ConsumeConcurrentlyStatus.RECONSUME_LATER);
        assertThat(context.getDelayLevelWhenNextConsume())
                .isEqualTo(BetSettlementMessageListener.STRAIGHT_TO_DEAD_LETTER_QUEUE);
        verifyNoInteractions(settlementService);
    }

    private static MessageExt message(byte[] body) {
        MessageExt message = new MessageExt();
        message.setTopic("bet-settlements");
        message.setKeys("7");
        message.setMsgId("msg-1");
        message.setBody(body);
        return message;
    }
}
