package com.sporty.betsettlement.infrastructure.rocketmq;

import java.time.Duration;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.exception.MQClientException;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/**
 * Owns the RocketMQ push consumer of {@code bet-settlements}. It runs as a {@link SmartLifecycle}, so
 * it starts once the application context is fully initialised and stops before the beans it calls
 * (the settlement service and the database) are destroyed.
 */
class RocketMqBetSettlementConsumer implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(RocketMqBetSettlementConsumer.class);
    private static final Duration SHUTDOWN_TIMEOUT = Duration.ofSeconds(5);

    private final RocketMqProperties properties;
    private final MessageListenerConcurrently listener;
    private DefaultMQPushConsumer consumer;

    RocketMqBetSettlementConsumer(RocketMqProperties properties, MessageListenerConcurrently listener) {
        this.properties = properties;
        this.listener = listener;
    }

    @Override
    public synchronized void start() {
        if (consumer != null) {
            return;
        }
        DefaultMQPushConsumer pushConsumer = new DefaultMQPushConsumer(properties.consumerGroup());
        pushConsumer.setNamesrvAddr(properties.nameServer());
        // A new consumer group starts from the beginning of the topic, so no settlement request is missed.
        pushConsumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_FIRST_OFFSET);
        // One message per delivery: a failure then only redelivers that message.
        pushConsumer.setConsumeMessageBatchMaxSize(1);
        // On shutdown, let settlements in progress finish while the database is still there.
        pushConsumer.setAwaitTerminationMillisWhenShutdown(SHUTDOWN_TIMEOUT.toMillis());
        try {
            pushConsumer.subscribe(properties.topic(), "*");
            pushConsumer.registerMessageListener(listener);
            pushConsumer.start();
        } catch (MQClientException | IllegalStateException e) {
            pushConsumer.shutdown();
            throw new IllegalStateException("Could not start the RocketMQ consumer of topic '" + properties.topic()
                    + "' using name server " + properties.nameServer() + ". Start RocketMQ (docker compose up -d) "
                    + "or run with --app.settlement.transport=in-memory.", e);
        }
        consumer = pushConsumer;
        log.info("RocketMQ consumer group '{}' subscribed to topic '{}' (name server {})",
                properties.consumerGroup(), properties.topic(), properties.nameServer());
    }

    @Override
    public synchronized void stop() {
        if (consumer == null) {
            return;
        }
        consumer.shutdown();
        consumer = null;
        log.info("RocketMQ consumer group '{}' stopped", properties.consumerGroup());
    }

    @Override
    public synchronized boolean isRunning() {
        return consumer != null;
    }
}
