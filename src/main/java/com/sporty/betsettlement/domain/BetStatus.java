package com.sporty.betsettlement.domain;

/**
 * Lifecycle of a {@link Bet}.
 *
 * <p>The assignment's bet has no status. One is needed to tell which bets still "need to be settled"
 * and to make settlement idempotent.
 */
public enum BetStatus {

    /** Accepted and waiting for the outcome of its event. */
    PENDING,

    /** Settled: the selection the user backed won the event. */
    WON,

    /** Settled: the selection the user backed did not win the event. */
    LOST;

    public boolean isSettled() {
        return this != PENDING;
    }
}
