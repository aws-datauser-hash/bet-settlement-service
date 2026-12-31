package com.sporty.betsettlement.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The whole flow against real brokers, both embedded in the test JVM, driven only through the HTTP API:
 * API → Kafka {@code event-outcomes} → bet matching → RocketMQ {@code bet-settlements} → RocketMQ
 * consumer → settled bets.
 */
@SpringBootTest(properties = {"app.demo-data.enabled=false", "app.settlement.transport=rocketmq"})
@AutoConfigureMockMvc
@EmbeddedKafka(bootstrapServersProperty = "spring.kafka.bootstrap-servers")
@Import(RocketMqSettlementFlowIntegrationTest.EmbeddedRocketMqConfig.class)
class RocketMqSettlementFlowIntegrationTest {

    private static final int NAME_SERVER_PORT = EmbeddedRocketMq.freePort();
    private static final Duration SETTLEMENT_TIMEOUT = Duration.ofSeconds(60);

    @DynamicPropertySource
    static void rocketMqProperties(DynamicPropertyRegistry registry) {
        registry.add("app.rocketmq.name-server", () -> "127.0.0.1:" + NAME_SERVER_PORT);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class EmbeddedRocketMqConfig {

        @Bean
        EmbeddedRocketMq embeddedRocketMq() {
            return new EmbeddedRocketMq(NAME_SERVER_PORT, "bet-settlements");
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void outcomeSettlesThePendingBetsThroughRocketMq() throws Exception {
        long onTheWinner = placeBet("USER-1", "EVT-1", "LIONS");
        long onTheLoser = placeBet("USER-2", "EVT-1", "TIGERS");
        long onAnotherEvent = placeBet("USER-3", "EVT-2", "LIONS");

        postOutcome("EVT-1", "LIONS");

        await().atMost(SETTLEMENT_TIMEOUT).untilAsserted(() -> {
            assertThat(statusOf(onTheWinner)).isEqualTo("WON");
            assertThat(statusOf(onTheLoser)).isEqualTo("LOST");
        });
        assertThat(statusOf(onAnotherEvent)).isEqualTo("PENDING");
    }

    private long placeBet(String userId, String eventId, String backedWinnerId) throws Exception {
        String bet = mockMvc.perform(post("/api/v1/bets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId": "%s", "eventId": "%s", "eventMarketId": "MATCH_WINNER",
                                 "eventWinnerId": "%s", "betAmount": 10}
                                """.formatted(userId, eventId, backedWinnerId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(bet, "$.betId").longValue();
    }

    private void postOutcome(String eventId, String winnerId) throws Exception {
        mockMvc.perform(post("/api/v1/event-outcomes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": "%s", "eventName": "Integration test match", "eventWinnerId": "%s"}
                                """.formatted(eventId, winnerId)))
                .andExpect(status().isAccepted());
    }

    private String statusOf(long betId) throws Exception {
        String bet = mockMvc.perform(get("/api/v1/bets/{betId}", betId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(bet, "$.status");
    }
}
