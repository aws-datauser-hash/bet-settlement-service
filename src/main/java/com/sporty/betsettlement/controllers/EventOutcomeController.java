package com.sporty.betsettlement.controllers;

import com.sporty.betsettlement.application.EventOutcomeService;
import com.sporty.betsettlement.domain.EventOutcome;
import com.sporty.betsettlement.payload.request.PublishEventOutcomeRequest;
import com.sporty.betsettlement.payload.response.EventOutcomeResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/event-outcomes")
public class EventOutcomeController {

    private final EventOutcomeService eventOutcomeService;

    public EventOutcomeController(EventOutcomeService eventOutcomeService) {
        this.eventOutcomeService = eventOutcomeService;
    }

    /**
     * Publishes a sports event outcome to the {@code event-outcomes} Kafka topic. Responds with
     * {@code 202 Accepted} once Kafka has stored the outcome, because the bets are settled
     * asynchronously.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public EventOutcomeResponse publish(@Valid @RequestBody PublishEventOutcomeRequest request) {
        EventOutcome outcome = request.toEventOutcome();
        eventOutcomeService.publishOutcome(outcome);
        return EventOutcomeResponse.from(outcome);
    }
}
