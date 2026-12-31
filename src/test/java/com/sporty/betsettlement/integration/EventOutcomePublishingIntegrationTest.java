package com.sporty.betsettlement.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Use case 1 against a real (embedded) Kafka broker: the API publishes the outcome to
 * {@code event-outcomes} as plain JSON, keyed by event ID.
 */
@SpringBootTest(properties = {"app.demo-data.enabled=false", "app.settlement.transport=in-memory"})
@AutoConfigureMockMvc
@EmbeddedKafka(bootstrapServersProperty = "spring.kafka.bootstrap-servers")
class EventOutcomePublishingIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EmbeddedKafkaBroker kafkaBroker;

    @Test
    void postedOutcomeIsPublishedToKafkaAsPlainJsonKeyedByEventId() throws Exception {
        String outcome = """
                {"eventId": "EVT-WIRE", "eventName": "Lions vs Tigers", "eventWinnerId": "LIONS"}
                """;

        mockMvc.perform(post("/api/v1/event-outcomes").contentType(MediaType.APPLICATION_JSON).content(outcome))
                .andExpect(status().isAccepted());

        try (Consumer<String, String> consumer = rawStringConsumer()) {
            consumer.subscribe(List.of("event-outcomes"));
            // The broker may be shared with other test classes (Spring caches the context), so look for
            // this test's record instead of expecting it to be the only one.
            ConsumerRecord<String, String> record = pollForRecordWithKey(consumer, "EVT-WIRE");

            JSONAssert.assertEquals(outcome, record.value(), JSONCompareMode.STRICT);
            assertThat(record.headers().lastHeader("__TypeId__")).isNull();
        }
    }

    private Consumer<String, String> rawStringConsumer() {
        Map<String, Object> props = KafkaTestUtils.consumerProps(kafkaBroker, "raw-reader", false);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        return new DefaultKafkaConsumerFactory<>(props, new StringDeserializer(), new StringDeserializer())
                .createConsumer();
    }

    private static ConsumerRecord<String, String> pollForRecordWithKey(Consumer<String, String> consumer, String key) {
        return await().atMost(Duration.ofSeconds(15)).until(() -> {
            for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(200))) {
                if (key.equals(record.key())) {
                    return record;
                }
            }
            return null;
        }, Objects::nonNull);
    }
}
