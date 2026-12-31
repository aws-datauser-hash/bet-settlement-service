package com.sporty.betsettlement.infrastructure.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration(proxyBeanMethods = false)
class KafkaConfig {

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
}
