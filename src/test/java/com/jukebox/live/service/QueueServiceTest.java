package com.jukebox.live.service;

import com.jukebox.live.dto.AddToQueueResponse;
import com.jukebox.live.entity.QueueItem;
import com.jukebox.live.entity.Track;
import com.jukebox.live.entity.User;

import com.jukebox.live.repository.QueueItemRepository;
import com.jukebox.live.repository.TrackRepository;
import com.jukebox.live.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QueueServiceTest {
    @Mock private QueueItemRepository queueItemRepository;
    @Mock private TrackRepository trackRepository;
    @Mock private UserRepository userRepository;
    @Mock private CreditService creditService;
    @Mock private SimpMessagingTemplate messagingTemplate;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private PlaybackService playbackService;

    @Test
    void adminsCanQueueSongsWithoutSpendingCredits() {
        UUID partyId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        Track track = Track.builder().id(UUID.randomUUID()).title("No Credits").artist("Host").build();
        User admin = User.builder().id(adminId).username("host").credits(0).role(User.Role.ADMIN).build();
        when(trackRepository.findById(track.getId())).thenReturn(Optional.of(track));
        when(userRepository.findById(adminId)).thenReturn(Optional.of(admin));
        when(queueItemRepository.allocateNextPosition(partyId)).thenReturn(1);
        when(queueItemRepository.save(any(QueueItem.class))).thenAnswer(invocation -> {
            QueueItem item = invocation.getArgument(0);
            item.setId(UUID.randomUUID());
            return item;
        });

        AddToQueueResponse response = service().addToQueue(partyId, adminId, track.getId().toString(), null);

        assertThat(response.getCost()).isZero();
        verify(creditService, never()).spendCredit(any(), any(), any());
        verify(eventPublisher, never()).publishEvent(any(com.jukebox.live.event.CreditUpdatedEvent.class));
        verify(playbackService).startNextTrack(partyId);
    }

    @Test
    void guestsStillSpendOneCreditToQueueSongs() {
        UUID partyId = UUID.randomUUID();
        UUID guestId = UUID.randomUUID();
        Track track = Track.builder().id(UUID.randomUUID()).title("Guest Request").artist("Guest Artist").build();
        User guest = User.builder().id(guestId).username("guest").credits(2).role(User.Role.USER).build();
        when(trackRepository.findById(track.getId())).thenReturn(Optional.of(track));
        when(userRepository.findById(guestId)).thenReturn(Optional.of(guest));
        when(queueItemRepository.allocateNextPosition(partyId)).thenReturn(1);
        when(queueItemRepository.save(any(QueueItem.class))).thenAnswer(invocation -> {
            QueueItem item = invocation.getArgument(0);
            item.setId(UUID.randomUUID());
            return item;
        });

        AddToQueueResponse response = service().addToQueue(partyId, guestId, track.getId().toString(), null);

        assertThat(response.getCost()).isEqualTo(1);
        verify(creditService).spendCredit(guestId, partyId, "Queued: Guest Request");
        verify(eventPublisher).publishEvent(any(com.jukebox.live.event.CreditUpdatedEvent.class));
    }

    @Test
    void removesOnlyPendingQueueItemsFromTheRequestedParty() {
        UUID partyId = UUID.randomUUID();
        UUID queueId = UUID.randomUUID();
        QueueItem item = QueueItem.builder()
                .id(queueId)
                .partyId(partyId)
                .trackId(UUID.randomUUID())
                .requestedBy(UUID.randomUUID())
                .position(1)
                .status(QueueItem.Status.PENDING)
                .build();
        when(queueItemRepository.findById(queueId)).thenReturn(Optional.of(item));

        service().removePendingQueueItem(partyId, queueId);

        assertThat(item.getStatus()).isEqualTo(QueueItem.Status.SKIPPED);
        verify(queueItemRepository).save(item);
    }

    private QueueService service() {
        return new QueueService(queueItemRepository, trackRepository, userRepository,
                creditService, messagingTemplate, eventPublisher, playbackService);
    }
}
