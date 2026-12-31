package com.sporty.betsettlement.application;

import static com.sporty.betsettlement.domain.BetFixtures.MARKET;
import static com.sporty.betsettlement.domain.BetFixtures.STAKE;
import static com.sporty.betsettlement.domain.BetFixtures.pendingBet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.sporty.betsettlement.application.port.BetSettlementPublisher;
import com.sporty.betsettlement.application.port.MessagePublishingException;
import com.sporty.betsettlement.domain.BetSettlementMessage;
import com.sporty.betsettlement.domain.BetStatus;
import com.sporty.betsettlement.domain.EventOutcome;
import com.sporty.betsettlement.persistence.BetRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class BetMatchingServiceTest {

    private static final EventOutcome OUTCOME = new EventOutcome("EVT-1", "Lions vs Tigers", "LIONS");

    private final BetRepository betRepository = mock(BetRepository.class);
    private final BetSettlementPublisher settlementPublisher = mock(BetSettlementPublisher.class);
    private final BetMatchingService service = new BetMatchingService(betRepository, settlementPublisher);

    @Test
    void publishesOneSettlementRequestPerPendingBetOfTheEvent() {
        when(betRepository.findByEventIdAndStatus("EVT-1", BetStatus.PENDING)).thenReturn(List.of(
                pendingBet(1L, "USER-1", "EVT-1", "LIONS"),
                pendingBet(2L, "USER-2", "EVT-1", "TIGERS")));

        int dispatched = service.dispatchSettlements(OUTCOME);

        assertThat(dispatched).isEqualTo(2);
        ArgumentCaptor<BetSettlementMessage> published = ArgumentCaptor.forClass(BetSettlementMessage.class);
        verify(settlementPublisher, times(2)).publish(published.capture());
        assertThat(published.getAllValues()).containsExactly(
                new BetSettlementMessage(1L, "USER-1", "EVT-1", MARKET, "Lions vs Tigers", "LIONS", STAKE),
                new BetSettlementMessage(2L, "USER-2", "EVT-1", MARKET, "Lions vs Tigers", "LIONS", STAKE));
    }

    @Test
    void publishesNothingWhenNoBetOnTheEventIsPending() {
        when(betRepository.findByEventIdAndStatus("EVT-1", BetStatus.PENDING)).thenReturn(List.of());

        int dispatched = service.dispatchSettlements(OUTCOME);

        assertThat(dispatched).isZero();
        verifyNoInteractions(settlementPublisher);
    }

    @Test
    void propagatesPublishingFailuresSoTheOutcomeIsRedelivered() {
        when(betRepository.findByEventIdAndStatus("EVT-1", BetStatus.PENDING))
                .thenReturn(List.of(pendingBet(1L, "USER-1", "EVT-1", "LIONS")));
        doThrow(new MessagePublishingException("RocketMQ is down")).when(settlementPublisher).publish(any());

        assertThatExceptionOfType(MessagePublishingException.class)
                .isThrownBy(() -> service.dispatchSettlements(OUTCOME));
    }
}
