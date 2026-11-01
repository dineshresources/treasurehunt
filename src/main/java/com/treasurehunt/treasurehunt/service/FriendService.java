package com.treasurehunt.treasurehunt.service;

import com.treasurehunt.treasurehunt.exception.ApiException;
import com.treasurehunt.treasurehunt.model.*;
import com.treasurehunt.treasurehunt.repository.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class FriendService {

    public record FriendView(Long friendshipId, Long userId, String username, String inGameName,
                             int score, boolean online, String playingOn) {}
    public record RequestView(Long friendshipId, Long userId, String username, String inGameName) {}
    public record Overview(List<FriendView> friends, List<RequestView> incoming, List<RequestView> outgoing) {}

    private final FriendshipRepository friendships;
    private final AppUserRepository users;
    private final PlayerScoreRepository scores;
    private final MapPlayerRepository mapPlayers;
    private final GameMapRepository maps;

    public FriendService(FriendshipRepository friendships, AppUserRepository users,
                         PlayerScoreRepository scores, MapPlayerRepository mapPlayers,
                         GameMapRepository maps) {
        this.friendships = friendships;
        this.users = users;
        this.scores = scores;
        this.mapPlayers = mapPlayers;
        this.maps = maps;
    }

    private AppUser user(String username) {
        return users.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Not logged in"));
    }

    // ---------- Send a request by username ----------
    @Transactional
    public void sendRequest(String username, String targetUsername) {
        AppUser me = user(username);
        String t = targetUsername == null ? "" : targetUsername.trim();
        if (t.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a username");

        AppUser other = users.findByUsername(t)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No player with that username"));
        if (other.getId().equals(me.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You cannot add yourself");
        }

        Optional<Friendship> sent = friendships.findByRequesterIdAndReceiverId(me.getId(), other.getId());
        if (sent.isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT,
                    sent.get().getStatus() == Friendship.Status.ACCEPTED
                            ? "You are already friends" : "Request already sent");
        }

        // They already asked you: just accept theirs
        Optional<Friendship> received = friendships.findByRequesterIdAndReceiverId(other.getId(), me.getId());
        if (received.isPresent()) {
            Friendship f = received.get();
            if (f.getStatus() == Friendship.Status.ACCEPTED) {
                throw new ApiException(HttpStatus.CONFLICT, "You are already friends");
            }
            f.setStatus(Friendship.Status.ACCEPTED);
            return;
        }

        try {
            friendships.saveAndFlush(new Friendship(me.getId(), other.getId()));
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "Request already sent");
        }
    }

    // ---------- Accept (receiver only) ----------
    @Transactional
    public void accept(String username, Long friendshipId) {
        AppUser me = user(username);
        Friendship f = friendships.findById(friendshipId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Request not found"));
        if (!f.getReceiverId().equals(me.getId()) || f.getStatus() != Friendship.Status.PENDING) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You cannot accept this request");
        }
        f.setStatus(Friendship.Status.ACCEPTED);
    }

    // ---------- Decline (receiver) or cancel (sender) a pending request ----------
    @Transactional
    public void declineOrCancel(String username, Long friendshipId) {
        AppUser me = user(username);
        Friendship f = friendships.findById(friendshipId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Request not found"));
        boolean involved = f.getReceiverId().equals(me.getId()) || f.getRequesterId().equals(me.getId());
        if (!involved || f.getStatus() != Friendship.Status.PENDING) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You cannot change this request");
        }
        friendships.delete(f);
    }

    // ---------- Remove an existing friend ----------
    @Transactional
    public void remove(String username, Long friendshipId) {
        AppUser me = user(username);
        Friendship f = friendships.findById(friendshipId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Friendship not found"));
        boolean involved = f.getReceiverId().equals(me.getId()) || f.getRequesterId().equals(me.getId());
        if (!involved || f.getStatus() != Friendship.Status.ACCEPTED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You cannot remove this friend");
        }
        friendships.delete(f);
    }

    // ---------- Everything the Friends page needs ----------
    @Transactional(readOnly = true)
    public Overview overview(String username) {
        AppUser me = user(username);
        Long myId = me.getId();

        List<Friendship> accepted = friendships.findAllInvolving(myId, Friendship.Status.ACCEPTED);
        List<Friendship> incoming = friendships.findByReceiverIdAndStatus(myId, Friendship.Status.PENDING);
        List<Friendship> outgoing = friendships.findByRequesterIdAndStatus(myId, Friendship.Status.PENDING);

        Set<Long> otherIds = new HashSet<>();
        accepted.forEach(f -> otherIds.add(other(f, myId)));
        incoming.forEach(f -> otherIds.add(f.getRequesterId()));
        outgoing.forEach(f -> otherIds.add(f.getReceiverId()));

        Map<Long, AppUser> people = users.findAllById(otherIds).stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));
        Map<Long, PlayerScore> scoreMap = scores.findAllById(otherIds).stream()
                .collect(Collectors.toMap(PlayerScore::getUserId, Function.identity()));
        Map<Long, MapPlayer> presence = mapPlayers.findAllById(otherIds).stream()
                .collect(Collectors.toMap(MapPlayer::getUserId, Function.identity()));
        Map<Long, String> mapNames = maps.findAll().stream()
                .collect(Collectors.toMap(GameMap::getId, GameMap::getName));
                LocalDateTime cutoff = LocalDateTime.now().minusSeconds(15);        // on a map
        LocalDateTime siteCutoff = LocalDateTime.now().minusSeconds(30);    // anywhere on the site

        List<FriendView> friends = new ArrayList<>();
        for (Friendship f : accepted) {
            AppUser u = people.get(other(f, myId));
            if (u == null) continue;
            MapPlayer mp = presence.get(u.getId());
            boolean playing = mp != null && mp.getLastSeen().isAfter(cutoff);
            boolean onSite = u.getLastActive() != null && u.getLastActive().isAfter(siteCutoff);
            PlayerScore s = scoreMap.get(u.getId());
            friends.add(new FriendView(f.getId(), u.getId(), u.getUsername(), u.getInGameName(),
                    s == null ? 0 : s.getTotalScore(), playing || onSite,
                    playing ? mapNames.get(mp.getMapId()) : null));
        }
        // online friends first, then by name
        friends.sort(Comparator.comparing(FriendView::online).reversed()
                .thenComparing(FriendView::inGameName, String.CASE_INSENSITIVE_ORDER));

        List<RequestView> in = incoming.stream().map(f -> {
            AppUser u = people.get(f.getRequesterId());
            return new RequestView(f.getId(), u.getId(), u.getUsername(), u.getInGameName());
        }).toList();
        List<RequestView> out = outgoing.stream().map(f -> {
            AppUser u = people.get(f.getReceiverId());
            return new RequestView(f.getId(), u.getId(), u.getUsername(), u.getInGameName());
        }).toList();

        return new Overview(friends, in, out);
    }

    private Long other(Friendship f, Long myId) {
        return f.getRequesterId().equals(myId) ? f.getReceiverId() : f.getRequesterId();
    }
}