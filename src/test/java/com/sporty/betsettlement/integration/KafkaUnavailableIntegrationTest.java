package com.sporty.betsettlement.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * With Kafka unreachable, publishing an outcome fails fast with {@code 503 Service Unavailable} rather
 * than an unexplained server error. Nothing listens on port 1, so the real producer finds no broker.
 */
@SpringBootTest(properties = {
        "app.demo-data.enabled=false",
        "app.settlement.transport=in-memory",
        "spring.kafka.bootstrap-servers=localhost:1",
        "spring.kafka.admin.auto-create=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.producer.properties[max.block.ms]=1000"})
@AutoConfigureMockMvc
class KafkaUnavailableIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void publishingAnOutcomeRespondsServiceUnavailable() throws Exception {
        mockMvc.perform(post("/api/v1/event-outcomes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": "EVT-1", "eventName": "Lions vs Tigers", "eventWinnerId": "LIONS"}
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Message broker unavailable"));
    }
}
