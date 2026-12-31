package com.sporty.betsettlement.infrastructure.rocketmq;

import com.sporty.betsettlement.application.BetSettlementService;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * Wires the RocketMQ settlement transport, the default ({@code app.settlement.transport=rocketmq}).
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.settlement.transport", havingValue = "rocketmq", matchIfMissing = true)
class RocketMqConfig {

    /**
     * Starting the producer does not contact the broker yet: routes are fetched on the first send.
     */
    @Bean(initMethod = "start", destroyMethod = "shutdown")
    DefaultMQProducer betSettlementProducer(RocketMqProperties properties) {
        DefaultMQProducer producer = new DefaultMQProducer(properties.producerGroup());
        producer.setNamesrvAddr(properties.nameServer());
        producer.setSendMsgTimeout(Math.toIntExact(properties.sendTimeout().toMillis()));
        producer.setRetryTimesWhenSendFailed(2);
        return producer;
    }

    @Bean
    RocketMqBetSettlementPublisher rocketMqBetSettlementPublisher(DefaultMQProducer betSettlementProducer,
            JsonMapper jsonMapper, RocketMqProperties properties) {
        return new RocketMqBetSettlementPublisher(betSettlementProducer, jsonMapper, properties.topic());
    }

    @Bean
    RocketMqBetSettlementConsumer rocketMqBetSettlementConsumer(RocketMqProperties properties,
            JsonMapper jsonMapper, BetSettlementService betSettlementService) {
        return new RocketMqBetSettlementConsumer(properties,
                new BetSettlementMessageListener(jsonMapper, betSettlementService));
    }
}
