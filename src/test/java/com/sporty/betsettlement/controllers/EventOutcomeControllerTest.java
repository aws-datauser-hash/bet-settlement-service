package com.sporty.betsettlement.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sporty.betsettlement.application.EventOutcomeService;
import com.sporty.betsettlement.domain.EventOutcome;
import com.sporty.betsettlement.exceptions.MessagePublishingException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(EventOutcomeController.class)
class EventOutcomeControllerTest {

    private static final String VALID_OUTCOME = """
            {"eventId": "EVT-1", "eventName": "Lions vs Tigers", "eventWinnerId": "LIONS"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EventOutcomeService eventOutcomeService;

    @Test
    void publishesAValidOutcomeAndRespondsAccepted() throws Exception {
        mockMvc.perform(postOutcome(VALID_OUTCOME))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.eventId").value("EVT-1"))
                .andExpect(jsonPath("$.eventName").value("Lions vs Tigers"))
                .andExpect(jsonPath("$.eventWinnerId").value("LIONS"));

        verify(eventOutcomeService).publishOutcome(new EventOutcome("EVT-1", "Lions vs Tigers", "LIONS"));
    }

    @Test
    void rejectsAnOutcomeWithMissingOrBlankFields() throws Exception {
        mockMvc.perform(postOutcome("""
                        {"eventId": "EVT-1", "eventName": "  "}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.eventName").exists())
                .andExpect(jsonPath("$.errors.eventWinnerId").exists())
                .andExpect(jsonPath("$.errors.eventId").doesNotExist());

        verifyNoInteractions(eventOutcomeService);
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        mockMvc.perform(postOutcome("{\"eventId\": "))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(eventOutcomeService);
    }

    @Test
    void respondsServiceUnavailableWhenTheOutcomeCannotBePublished() throws Exception {
        doThrow(new MessagePublishingException("Kafka is down"))
                .when(eventOutcomeService).publishOutcome(any());

        mockMvc.perform(postOutcome(VALID_OUTCOME))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Message broker unavailable"));
    }

    private static MockHttpServletRequestBuilder postOutcome(String json) {
        return post("/api/v1/event-outcomes").contentType(MediaType.APPLICATION_JSON).content(json);
    }
}
