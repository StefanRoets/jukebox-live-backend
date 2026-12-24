package com.jukebox.live.service;

import com.jukebox.live.entity.QueueItem;
import com.jukebox.live.event.QueueUpdatedEvent;
import com.jukebox.live.repository.QueueItemRepository;
import com.jukebox.live.repository.TrackRepository;
import com.jukebox.live.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlaybackServiceTest {

    @Mock
    private QueueItemRepository queueItemRepository;
    @Mock
    private TrackRepository trackRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @Test
    void skippingTrackBroadcastsQueueStateAndPreservesPauseState() {
        UUID partyId = UUID.randomUUID();
        QueueItem playing = QueueItem.builder()
                .id(UUID.randomUUID())
                .partyId(partyId)
                .trackId(UUID.randomUUID())
                .requestedBy(UUID.randomUUID())
                .position(1)
                .status(QueueItem.Status.PLAYING)
                .isPaused(true)
                .build();
        QueueItem next = QueueItem.builder()
                .id(UUID.randomUUID())
                .partyId(partyId)
                .trackId(UUID.randomUUID())
                .requestedBy(UUID.randomUUID())
                .position(2)
                .status(QueueItem.Status.PENDING)
                .build();
        when(queueItemRepository.findFirstByPartyIdAndStatusOrderByPositionAsc(partyId, QueueItem.Status.PLAYING))
                .thenReturn(Optional.of(playing), Optional.empty());
        when(queueItemRepository.findByPartyIdAndStatusOrderByPositionAsc(partyId, QueueItem.Status.PENDING))
                .thenReturn(List.of(next));
        PlaybackService service = new PlaybackService(
                queueItemRepository,
                trackRepository,
                userRepository,
                eventPublisher,
                messagingTemplate);

        service.skipCurrentTrack(partyId);

        assertEquals(QueueItem.Status.SKIPPED, playing.getStatus());
        assertEquals(QueueItem.Status.PLAYING, next.getStatus());
        assertTrue(next.getIsPaused());
        verify(eventPublisher).publishEvent(isA(QueueUpdatedEvent.class));
    }

    @Test
    void broadcastsJsonNullWhenThereIsNoCurrentQueueItem() {
        UUID partyId = UUID.randomUUID();
        PlaybackService service = new PlaybackService(
                queueItemRepository,
                trackRepository,
                userRepository,
                eventPublisher,
                messagingTemplate);

        service.broadcastPlaybackUpdate(partyId, null, false);

        verify(messagingTemplate).convertAndSend("/topic/playback/" + partyId, "null");
    }
}
