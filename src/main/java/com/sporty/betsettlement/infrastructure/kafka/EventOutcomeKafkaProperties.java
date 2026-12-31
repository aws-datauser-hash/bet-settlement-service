package com.sporty.betsettlement.infrastructure.kafka;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the {@code event-outcomes} topic ({@code app.kafka.event-outcomes.*}).
 *
 * @param topic       name of the topic
 * @param partitions  partitions to create the topic with. Outcomes are keyed by event ID, so all
 *                    outcomes of one event go to the same partition and keep their order.
 * @param replicas    replication factor to create the topic with (1 for the local single broker)
 * @param sendTimeout how long publishing waits for the broker's acknowledgement
 */
@ConfigurationProperties("app.kafka.event-outcomes")
public record EventOutcomeKafkaProperties(String topic, int partitions, short replicas, Duration sendTimeout) {
}
