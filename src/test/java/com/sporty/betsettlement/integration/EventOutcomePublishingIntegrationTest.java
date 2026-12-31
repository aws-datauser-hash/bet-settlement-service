package com.sporty.betsettlement.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.Map;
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
@SpringBootTest(properties = "app.demo-data.enabled=false")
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
                {"eventId": "EVT-42", "eventName": "Lions vs Tigers", "eventWinnerId": "LIONS"}
                """;

        mockMvc.perform(post("/api/v1/event-outcomes").contentType(MediaType.APPLICATION_JSON).content(outcome))
                .andExpect(status().isAccepted());

        try (Consumer<String, String> consumer = rawStringConsumer()) {
            consumer.subscribe(List.of("event-outcomes"));
            ConsumerRecord<String, String> record =
                    KafkaTestUtils.getSingleRecord(consumer, "event-outcomes", Duration.ofSeconds(15));

            assertThat(record.key()).isEqualTo("EVT-42");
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
}
