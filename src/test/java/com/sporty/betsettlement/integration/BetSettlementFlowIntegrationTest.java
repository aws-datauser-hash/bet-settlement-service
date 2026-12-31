package com.sporty.betsettlement.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.domain.BetStatus;
import com.sporty.betsettlement.persistence.BetRepository;
import java.math.BigDecimal;
import java.time.Duration;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The whole flow with a real (embedded) Kafka broker and the in-memory settlement transport:
 * API → {@code event-outcomes} → bet matching → settlement request → settled bets in the database.
 */
@SpringBootTest(properties = {"app.demo-data.enabled=false", "app.settlement.transport=in-memory"})
@AutoConfigureMockMvc
@EmbeddedKafka(bootstrapServersProperty = "spring.kafka.bootstrap-servers")
class BetSettlementFlowIntegrationTest {

    private static final Duration SETTLEMENT_TIMEOUT = Duration.ofSeconds(30);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BetRepository betRepository;

    @Autowired
    private EmbeddedKafkaBroker kafkaBroker;

    @Test
    void outcomeSettlesEveryPendingBetOnItsEventAndNothingElse() throws Exception {
        Bet onTheWinner = betRepository.save(bet("USER-1", "EVT-1", "LIONS"));
        Bet onTheLoser = betRepository.save(bet("USER-2", "EVT-1", "TIGERS"));
        Bet onAnotherEvent = betRepository.save(bet("USER-3", "EVT-2", "LIONS"));

        postOutcome("EVT-1", "LIONS");

        await().atMost(SETTLEMENT_TIMEOUT).untilAsserted(() -> {
            assertThat(statusOf(onTheWinner)).isEqualTo(BetStatus.WON);
            assertThat(statusOf(onTheLoser)).isEqualTo(BetStatus.LOST);
        });
        assertThat(statusOf(onAnotherEvent)).isEqualTo(BetStatus.PENDING);
    }

    @Test
    void malformedRecordDoesNotBlockTheOutcomesBehindIt() throws Exception {
        Bet bet = betRepository.save(bet("USER-1", "EVT-3", "WOLVES"));
        // Same key as the outcome below, so both records land on the same partition, in this order.
        try (Producer<String, String> producer = rawStringProducer()) {
            producer.send(new ProducerRecord<>("event-outcomes", "EVT-3", "{this is not json")).get();
        }

        postOutcome("EVT-3", "WOLVES");

        await().atMost(SETTLEMENT_TIMEOUT).untilAsserted(() -> assertThat(statusOf(bet)).isEqualTo(BetStatus.WON));
    }

    private void postOutcome(String eventId, String winnerId) throws Exception {
        mockMvc.perform(post("/api/v1/event-outcomes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": "%s", "eventName": "Integration test match", "eventWinnerId": "%s"}
                                """.formatted(eventId, winnerId)))
                .andExpect(status().isAccepted());
    }

    private BetStatus statusOf(Bet bet) {
        return betRepository.findById(bet.getId()).orElseThrow().getStatus();
    }

    private Producer<String, String> rawStringProducer() {
        return new DefaultKafkaProducerFactory<>(KafkaTestUtils.producerProps(kafkaBroker), new StringSerializer(),
                new StringSerializer()).createProducer();
    }

    private static Bet bet(String userId, String eventId, String backedWinnerId) {
        return Bet.place(userId, eventId, "MATCH_WINNER", backedWinnerId, new BigDecimal("10.00"));
    }
}
