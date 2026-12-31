package com.sporty.betsettlement.infrastructure.rocketmq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.junit.jupiter.api.Test;

class RocketMqBetSettlementConsumerTest {

    @Test
    void failsToStartWithAnActionableMessageWhenTheNameServerIsUnreachable() throws IOException {
        RocketMqProperties properties = new RocketMqProperties("127.0.0.1:" + portWithNothingListening(),
                "bet-settlements", "unreachable-test-producer", "unreachable-test-consumer", Duration.ofSeconds(1));
        RocketMqBetSettlementConsumer consumer = new RocketMqBetSettlementConsumer(properties,
                (messages, context) -> ConsumeConcurrentlyStatus.CONSUME_SUCCESS);

        assertThatIllegalStateException()
                .isThrownBy(consumer::start)
                .withMessageContaining("bet-settlements")
                .withMessageContaining(properties.nameServer())
                .withMessageContaining("--app.settlement.transport=in-memory");
        assertThat(consumer.isRunning()).isFalse();
    }

    private static int portWithNothingListening() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
