package network;

import java.util.List;

/**
 * Every message that crosses the wire. Client-to-server and server-to-client messages share
 * one type so a single codec handles both directions.
 */
public sealed interface Message {

    // ------------------------------------------------------------ client -> server

    /** First message on every connection. The server rejects mismatched protocol versions. */
    record Hello(int protocolVersion, String playerName) implements Message { }

    record CreateRoom() implements Message { }

    record JoinRoom(String roomCode) implements Message { }

    record ListRooms() implements Message { }

    record LeaveRoom() implements Message { }

    record SetReady(boolean ready) implements Message { }

    /** Periodic state report from a player who is in a running match. */
    record StateUpdate(PlayerSnapshot snapshot) implements Message { }

    record Ping(long clientTimeMillis) implements Message { }

    // ------------------------------------------------------------ server -> client

    record Welcome(int playerId, String acceptedName) implements Message { }

    record ErrorMessage(String reason) implements Message { }

    record RoomList(List<RoomSummary> rooms) implements Message { }

    /** Full lobby state; sent whenever membership, readiness, host or phase changes. */
    record RoomState(String roomCode, int hostId, RoomPhase phase, List<PlayerInfo> players) implements Message { }

    /** Everyone is ready. Clients reset their tables and start playing after the countdown. */
    record MatchStarting(int matchId, int countdownMillis) implements Message { }

    /** Another player's latest state, relayed by the server. */
    record PeerState(int playerId, PlayerSnapshot snapshot) implements Message { }

    record PlayerFinished(int playerId, int finalScore, boolean disconnected) implements Message { }

    /** Final standings, best score first. The room returns to the lobby afterwards. */
    record MatchResults(int matchId, List<Standing> standings) implements Message { }

    record Pong(long clientTimeMillis) implements Message { }

    // ------------------------------------------------------------ shared value types

    enum RoomPhase { LOBBY, PLAYING }

    record RoomSummary(String roomCode, int playerCount, int maxPlayers, boolean inProgress) { }

    record PlayerInfo(int playerId, String name, boolean ready) { }

    record Standing(int playerId, String name, int score, int level, boolean disconnected) { }
}
