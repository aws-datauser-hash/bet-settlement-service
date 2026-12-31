package com.sporty.betsettlement.infrastructure.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

@Configuration(proxyBeanMethods = false)
class KafkaConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaConfig.class);

    /**
     * Declares the {@code event-outcomes} topic. Spring's {@code KafkaAdmin} creates it on startup if it
     * does not exist yet.
     */
    @Bean
    NewTopic eventOutcomesTopic(EventOutcomeKafkaProperties properties) {
        return TopicBuilder.name(properties.topic())
                .partitions(properties.partitions())
                .replicas(properties.replicas())
                .build();
    }

    /**
     * Retries a failing outcome four times with exponential backoff (about 7.5 seconds in total), then
     * logs it and moves on, so one bad record cannot block its partition. Records that cannot be
     * deserialised are not retried at all.
     *
     * <p>A production setup would publish the given-up record to a dead-letter topic. Here its bets
     * simply stay pending, and posting the outcome again settles them.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler() {
        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(4);
        backOff.setInitialInterval(500);
        backOff.setMultiplier(2.0);
        backOff.setMaxInterval(5_000);
        return new DefaultErrorHandler((record, exception) -> log.error(
                "Giving up on record {}-{}@{} (key {}): {}", record.topic(), record.partition(), record.offset(),
                record.key(), NestedExceptionUtils.getMostSpecificCause(exception).getMessage(), exception), backOff);
    }
}
