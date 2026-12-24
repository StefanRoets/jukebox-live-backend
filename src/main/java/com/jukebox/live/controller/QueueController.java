package com.jukebox.live.controller;

import com.jukebox.live.dto.*;
import com.jukebox.live.entity.Party;
import com.jukebox.live.entity.User;
import com.jukebox.live.repository.PartyRepository;
import com.jukebox.live.service.QueueService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/queue")
@RequiredArgsConstructor
public class QueueController {

    private final QueueService queueService;
    private final PartyRepository partyRepository;

    @GetMapping
    public ResponseEntity<List<QueueItemDto>> getQueue(
            @RequestParam UUID partyId,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(queueService.getQueue(partyId));
    }

    @PostMapping("/add")
    public ResponseEntity<AddToQueueResponse> addToQueue(
            @RequestBody AddToQueueRequest request,
            @AuthenticationPrincipal User user,
            @RequestHeader("X-Party-ID") UUID partyId,
            @RequestHeader(value = "X-Forwarded-For", required = false) String clientIp) {
        return ResponseEntity.ok(queueService.addToQueue(
                partyId, user.getId(), request.getTrackId(), clientIp));
    }

    @DeleteMapping("/{queueId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> removeQueueItem(
            @PathVariable UUID queueId,
            @RequestParam UUID partyId,
            @AuthenticationPrincipal User user) {
        requireHost(partyId, user);
        queueService.removePendingQueueItem(partyId, queueId);
        return ResponseEntity.noContent().build();
    }

    private void requireHost(UUID partyId, User user) {
        Party party = partyRepository.findById(partyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Party not found"));
        if (!Boolean.TRUE.equals(party.getIsActive()) || user == null || !party.getHostUserId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the party host can remove songs from the queue");
        }
    }
}
