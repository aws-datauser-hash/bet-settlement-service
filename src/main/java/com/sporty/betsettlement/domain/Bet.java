package com.sporty.betsettlement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.util.Assert;

/**
 * A user's bet on the winner of a sports event. It is the aggregate that owns the settlement rule.
 *
 * <p>The assignment defines a bet as: bet ID, user ID, event ID, event market ID, event winner ID and
 * bet amount. Three fields are added:
 * <ul>
 *   <li>{@code status}, so that only pending bets are settled and a redelivered settlement message is
 *       harmless;</li>
 *   <li>{@code settledAt}, to record when the bet was settled;</li>
 *   <li>{@code version}, for optimistic locking, so two concurrent settlements of the same bet cannot
 *       both succeed.</li>
 * </ul>
 */
@Entity
@Table(name = "bets", indexes = @Index(name = "idx_bets_event_status", columnList = "event_id, status"))
public class Bet {

    public static final int MAX_ID_LENGTH = 64;
    private static final int AMOUNT_PRECISION = 19;
    private static final int AMOUNT_SCALE = 2;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, length = MAX_ID_LENGTH)
    private String userId;

    @Column(name = "event_id", nullable = false, length = MAX_ID_LENGTH)
    private String eventId;

    @Column(name = "event_market_id", nullable = false, length = MAX_ID_LENGTH)
    private String eventMarketId;

    /** The selection the user backed, i.e. the winner they predicted. */
    @Column(name = "event_winner_id", nullable = false, length = MAX_ID_LENGTH)
    private String eventWinnerId;

    @Column(name = "bet_amount", nullable = false, precision = AMOUNT_PRECISION, scale = AMOUNT_SCALE)
    private BigDecimal betAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private BetStatus status;

    @Column(name = "settled_at")
    private Instant settledAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** For JPA only. */
    protected Bet() {
    }

    private Bet(String userId, String eventId, String eventMarketId, String eventWinnerId, BigDecimal betAmount) {
        this.userId = requireId(userId, "userId");
        this.eventId = requireId(eventId, "eventId");
        this.eventMarketId = requireId(eventMarketId, "eventMarketId");
        this.eventWinnerId = requireId(eventWinnerId, "eventWinnerId");
        this.betAmount = requireAmount(betAmount);
        this.status = BetStatus.PENDING;
    }

    /**
     * Places a new pending bet that {@code eventWinnerId} wins event {@code eventId}.
     */
    public static Bet place(String userId, String eventId, String eventMarketId, String eventWinnerId,
            BigDecimal betAmount) {
        return new Bet(userId, eventId, eventMarketId, eventWinnerId, betAmount);
    }

    /**
     * Settles this bet against the outcome of its event. The bet is won if the selection the user
     * backed is the event's winner, and lost otherwise.
     *
     * @return {@code true} if this call settled the bet; {@code false} if it was already settled, so a
     *         redelivered settlement message changes nothing
     * @throws IllegalArgumentException if the outcome belongs to another event
     */
    public boolean settle(EventOutcome outcome, Instant settledAt) {
        Assert.notNull(outcome, "outcome must not be null");
        Assert.notNull(settledAt, "settledAt must not be null");
        Assert.isTrue(eventId.equals(outcome.eventId()),
                () -> "Bet " + id + " is on event " + eventId + ", not on event " + outcome.eventId());
        if (status.isSettled()) {
            return false;
        }
        status = eventWinnerId.equals(outcome.eventWinnerId()) ? BetStatus.WON : BetStatus.LOST;
        this.settledAt = settledAt;
        return true;
    }

    private static String requireId(String value, String name) {
        Assert.hasText(value, () -> name + " must not be blank");
        Assert.isTrue(value.length() <= MAX_ID_LENGTH,
                () -> name + " must be at most " + MAX_ID_LENGTH + " characters");
        return value;
    }

    private static BigDecimal requireAmount(BigDecimal amount) {
        Assert.notNull(amount, "betAmount must not be null");
        Assert.isTrue(amount.signum() > 0, "betAmount must be positive");
        Assert.isTrue(amount.scale() <= AMOUNT_SCALE, "betAmount must have at most 2 decimal places");
        BigDecimal normalised = amount.setScale(AMOUNT_SCALE);
        Assert.isTrue(normalised.precision() <= AMOUNT_PRECISION, "betAmount is too large");
        return normalised;
    }

    public Long getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public String getEventId() {
        return eventId;
    }

    public String getEventMarketId() {
        return eventMarketId;
    }

    public String getEventWinnerId() {
        return eventWinnerId;
    }

    public BigDecimal getBetAmount() {
        return betAmount;
    }

    public BetStatus getStatus() {
        return status;
    }

    public Instant getSettledAt() {
        return settledAt;
    }

    public long getVersion() {
        return version;
    }

    @Override
    public String toString() {
        return "Bet{id=" + id + ", userId=" + userId + ", eventId=" + eventId + ", eventMarketId=" + eventMarketId
                + ", eventWinnerId=" + eventWinnerId + ", betAmount=" + betAmount + ", status=" + status + '}';
    }
}
