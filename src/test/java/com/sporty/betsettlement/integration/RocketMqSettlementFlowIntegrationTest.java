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
 * The whole flow against real brokers, both embedded in the test JVM:
 * API → Kafka {@code event-outcomes} → bet matching → RocketMQ {@code bet-settlements} → RocketMQ
 * consumer → settled bets in the database.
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

    @Autowired
    private BetRepository betRepository;

    @Test
    void outcomeSettlesThePendingBetsThroughRocketMq() throws Exception {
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

    private static Bet bet(String userId, String eventId, String backedWinnerId) {
        return Bet.place(userId, eventId, "MATCH_WINNER", backedWinnerId, new BigDecimal("10.00"));
    }
}
