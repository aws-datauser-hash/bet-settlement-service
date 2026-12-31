package com.sporty.betsettlement.controllers;

import com.sporty.betsettlement.application.BetService;
import com.sporty.betsettlement.domain.Bet;
import com.sporty.betsettlement.payload.request.PlaceBetRequest;
import com.sporty.betsettlement.payload.response.BetResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Places and shows bets, so the outcome of a settlement can be seen.
 */
@RestController
@RequestMapping("/api/v1/bets")
public class BetController {

    private final BetService betService;

    public BetController(BetService betService) {
        this.betService = betService;
    }

    /** Places a pending bet. The {@code Location} header of the response points at the new bet. */
    @PostMapping
    public ResponseEntity<BetResponse> placeBet(@Valid @RequestBody PlaceBetRequest request) {
        Bet bet = betService.placeBet(request.toBet());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{betId}")
                .buildAndExpand(bet.getId())
                .toUri();
        return ResponseEntity.created(location).body(BetResponse.from(bet));
    }

    /** Lists the bets in the order they were placed; {@code ?eventId=} lists only the bets on that event. */
    @GetMapping
    public List<BetResponse> listBets(@RequestParam(required = false) String eventId) {
        List<Bet> bets = eventId == null ? betService.findAllBets() : betService.findBetsOnEvent(eventId);
        return bets.stream().map(BetResponse::from).toList();
    }

    @GetMapping("/{betId}")
    public BetResponse getBet(@PathVariable long betId) {
        return BetResponse.from(betService.getBet(betId));
    }
}
