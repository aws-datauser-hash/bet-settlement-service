package com.sporty.betsettlement.controllers;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sporty.betsettlement.application.BetService;
import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.domain.BetFixtures;
import com.sporty.betsettlement.domain.EventOutcome;
import com.sporty.betsettlement.exceptions.BetNotFoundException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(BetController.class)
class BetControllerTest {

    private static final EventOutcome LIONS_WIN = new EventOutcome("EVT-1", "Lions vs Tigers", "LIONS");
    private static final Instant SETTLED_AT = Instant.parse("2026-06-01T18:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BetService betService;

    @Test
    void placesABetAndPointsToIt() throws Exception {
        when(betService.placeBet(any())).thenAnswer(invocation -> withId(invocation.getArgument(0), 42L));

        mockMvc.perform(postBet("""
                        {"userId": "USER-1", "eventId": "EVT-1", "eventMarketId": "MATCH_WINNER",
                         "eventWinnerId": "LIONS", "betAmount": 12.5}
                        """))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, endsWith("/api/v1/bets/42")))
                .andExpect(jsonPath("$.betId").value(42))
                .andExpect(jsonPath("$.userId").value("USER-1"))
                .andExpect(jsonPath("$.eventWinnerId").value("LIONS"))
                .andExpect(jsonPath("$.betAmount").value(12.5))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.settledAt").value(nullValue()));
    }

    @Test
    void rejectsAnInvalidBet() throws Exception {
        mockMvc.perform(postBet("""
                        {"userId": " ", "eventId": "EVT-1", "eventMarketId": "MATCH_WINNER",
                         "eventWinnerId": "LIONS", "betAmount": 1.005}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.userId").exists())
                .andExpect(jsonPath("$.errors.betAmount").exists())
                .andExpect(jsonPath("$.errors.eventId").doesNotExist());

        verifyNoInteractions(betService);
    }

    @Test
    void listsTheBetsOnAnEventWithTheirSettlement() throws Exception {
        Bet won = BetFixtures.pendingBet(1, "USER-1", "EVT-1", "LIONS");
        Bet lost = BetFixtures.pendingBet(2, "USER-2", "EVT-1", "TIGERS");
        won.settle(LIONS_WIN, SETTLED_AT);
        lost.settle(LIONS_WIN, SETTLED_AT);
        when(betService.findBetsOnEvent("EVT-1")).thenReturn(List.of(won, lost));

        mockMvc.perform(get("/api/v1/bets").param("eventId", "EVT-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].betId").value(contains(1, 2)))
                .andExpect(jsonPath("$[*].status").value(contains("WON", "LOST")))
                .andExpect(jsonPath("$[0].settledAt").value("2026-06-01T18:00:00Z"));
    }

    @Test
    void listsAllBetsWithoutAnEventFilter() throws Exception {
        when(betService.findAllBets()).thenReturn(List.of(
                BetFixtures.pendingBet(1, "USER-1", "EVT-1", "LIONS"),
                BetFixtures.pendingBet(2, "USER-2", "EVT-2", "WOLVES")));

        mockMvc.perform(get("/api/v1/bets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].eventId").value(contains("EVT-1", "EVT-2")));

        verify(betService, never()).findBetsOnEvent(any());
    }

    @Test
    void respondsNotFoundForAnUnknownBet() throws Exception {
        when(betService.getBet(99)).thenThrow(new BetNotFoundException(99));

        mockMvc.perform(get("/api/v1/bets/99"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Bet not found"))
                .andExpect(jsonPath("$.detail").value("Bet 99 does not exist"));
    }

    private static MockHttpServletRequestBuilder postBet(String json) {
        return post("/api/v1/bets").contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private static Bet withId(Bet bet, long id) {
        ReflectionTestUtils.setField(bet, "id", id);
        return bet;
    }
}
