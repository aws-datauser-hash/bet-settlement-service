package com.sporty.betsettlement.application;

/**
 * Thrown when a bet is looked up by an ID that does not exist.
 */
public class BetNotFoundException extends RuntimeException {

    public BetNotFoundException(long betId) {
        super("Bet " + betId + " does not exist");
    }
}
