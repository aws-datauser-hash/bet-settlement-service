package com.sporty.betsettlement.infrastructure.rocketmq;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * RocketMQ settings ({@code app.rocketmq.*}).
 *
 * @param nameServer    address of the RocketMQ name server, e.g. {@code localhost:9876}
 * @param topic         topic carrying the settlement requests ({@code bet-settlements})
 * @param producerGroup producer group of this service
 * @param consumerGroup consumer group of this service. Its offsets and its dead-letter queue
 *                      ({@code %DLQ%<group>}) are kept by the broker.
 * @param sendTimeout   how long a send waits for the broker
 */
@ConfigurationProperties("app.rocketmq")
public record RocketMqProperties(
        String nameServer,
        String topic,
        String producerGroup,
        String consumerGroup,
        Duration sendTimeout) {
}
