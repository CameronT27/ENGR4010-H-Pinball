package network.server;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import network.Message;
import network.Message.*;
import network.PlayerSnapshot;
import network.Protocol;

/**
 * One game session: a lobby of up to four players.
 *
 * <p>DONE: joining, leaving, host migration, broadcasting lobby state.
 * <p>TODO: ready-up, starting a match, relaying player state, ending a match with results.
 */
final class GameRoom {
    private final GameServer server;
    private final String code;
    private final int minPlayersToStart;
    /** Players currently in the room, in join order. */
    private final Map<Integer, Member> members = new LinkedHashMap<>();
    private RoomPhase phase = RoomPhase.LOBBY;
    private int hostId = -1;
    private boolean closed;

    GameRoom(GameServer server, String code, int minPlayersToStart) {
        this.server = server;
        this.code = code;
        this.minPlayersToStart = minPlayersToStart;
    }

    String code() {
        return code;
    }

    // ------------------------------------------------------------ membership

    /** Returns null on success, or a reason the player could not join. */
    synchronized String join(ClientSession session) {
        if (closed) {
            return "ROOM " + code + " IS CLOSED";
        }
        if (phase != RoomPhase.LOBBY) {
            return "MATCH ALREADY IN PROGRESS";
        }
        if (members.size() >= Protocol.MAX_PLAYERS_PER_ROOM) {
            return "ROOM " + code + " IS FULL";
        }
        members.put(session.playerId(), new Member(session));
        session.setRoom(this);
        if (hostId < 0) {
            hostId = session.playerId();
        }
        GameServer.log(session + " joined room " + code);
        broadcastRoomState();
        return null;
    }

    synchronized void leave(ClientSession session) {
        Member member = members.remove(session.playerId());
        if (member == null) {
            return;
        }
        session.setRoom(null);
        GameServer.log(session + " left room " + code);

        // TODO: if a match is running, count the leaver as finished with their last score.

        if (members.isEmpty()) {
            closed = true;
            server.removeRoom(this);
            return;
        }
        if (hostId == session.playerId()) {
            hostId = members.keySet().iterator().next(); // promote the longest-standing player
        }
        broadcastRoomState();
    }

    // ------------------------------------------------------------ match flow (not started)

    synchronized void setReady(ClientSession session, boolean ready) {
        // TODO: store the player's ready flag, broadcast the lobby, and start the match
        //       (send MatchStarting) once at least minPlayersToStart players are all ready.
    }

    synchronized void stateUpdate(ClientSession session, PlayerSnapshot snapshot) {
        // TODO: check the snapshot is plausible (score can't go down or rise too fast),
        //       relay it to the other players as PeerState (max ~20/sec), and when
        //       snapshot.gameOver() is true, mark the player finished.
        // TODO: when every player has finished, send MatchResults and return to the lobby.
    }

    // ------------------------------------------------------------ helpers

    synchronized RoomSummary summary() {
        return new RoomSummary(code, members.size(), Protocol.MAX_PLAYERS_PER_ROOM, phase == RoomPhase.PLAYING);
    }

    private void broadcastRoomState() {
        List<PlayerInfo> players = new ArrayList<>();
        for (Member member : members.values()) {
            players.add(new PlayerInfo(member.session.playerId(), member.session.name(), member.ready));
        }
        broadcast(new RoomState(code, hostId, phase, List.copyOf(players)));
    }

    private void broadcast(Message message) {
        for (Member member : members.values()) {
            member.session.send(message);
        }
    }

    private static final class Member {
        final ClientSession session;
        boolean ready;
        // TODO: track finished / disconnected / latest snapshot once matches exist.

        Member(ClientSession session) {
            this.session = session;
        }
    }
}
