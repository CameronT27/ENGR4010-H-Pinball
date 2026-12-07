package network.client;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import game.GameSimulation;
import network.Connection;
import network.Message;
import network.Message.*;
import network.Protocol;

/**
 * Client side of the online game. A background thread reads messages into a queue; the game
 * loop calls {@link #update()} once per frame to apply them on the render thread.
 *
 * <p>DONE: connecting, handshake, heartbeat/ping, creating/joining/leaving rooms, room list.
 * <p>TODO: ready-up, match start, sending snapshots, tracking opponents, results.
 */
public final class GameClient implements AutoCloseable {
    private static final int CONNECT_TIMEOUT_MILLIS = 5_000;

    private final Connection connection;
    private final int playerId;
    private final String playerName;
    private final ConcurrentLinkedQueue<Message> inbox = new ConcurrentLinkedQueue<>();
    private final ScheduledExecutorService heartbeat;
    private volatile String disconnectReason;

    // Only touched on the game thread.
    private String roomCode;
    private int hostId = -1;
    private List<PlayerInfo> roomPlayers = List.of();
    private List<RoomSummary> roomList = List.of();
    private volatile long pingMillis = -1;
    private String lastError;

    private GameClient(Connection connection, int playerId, String playerName) {
        this.connection = connection;
        this.playerId = playerId;
        this.playerName = playerName;
        Thread.ofPlatform().daemon(true).name("pinball-net-reader").start(this::readLoop);
        heartbeat = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "pinball-net-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
        heartbeat.scheduleAtFixedRate(() -> connection.trySend(new Ping(System.currentTimeMillis())),
                0, Protocol.PING_INTERVAL_MILLIS, TimeUnit.MILLISECONDS);
    }

    /** Connects and completes the handshake. Blocks for at most a few seconds. */
    public static GameClient connect(String host, int port, String name) throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MILLIS);
        Connection connection = new Connection(socket);
        try {
            connection.send(new Hello(Protocol.VERSION, name));
            Message reply = connection.receive();
            if (reply instanceof Welcome welcome) {
                return new GameClient(connection, welcome.playerId(), welcome.acceptedName());
            }
            String reason = reply instanceof ErrorMessage error ? error.reason() : "UNEXPECTED REPLY";
            throw new IOException("Server refused connection: " + reason);
        } catch (IOException exception) {
            connection.close();
            throw exception;
        }
    }

    private void readLoop() {
        try {
            while (!connection.isClosed()) {
                inbox.add(connection.receive());
            }
        } catch (IOException exception) {
            disconnectReason = "LOST CONNECTION";
        } finally {
            connection.close();
            if (disconnectReason == null) {
                disconnectReason = "DISCONNECTED";
            }
        }
    }

    /** Applies everything received since the last frame. Call once per frame on the game thread. */
    public void update() {
        Message message;
        while ((message = inbox.poll()) != null) {
            switch (message) {
                case RoomState state -> {
                    roomCode = state.roomCode();
                    hostId = state.hostId();
                    roomPlayers = state.players();
                }
                case RoomList list -> roomList = list.rooms();
                case ErrorMessage error -> lastError = error.reason();
                case Pong pong -> pingMillis = System.currentTimeMillis() - pong.clientTimeMillis();
                // TODO: MatchStarting, PeerState, PlayerFinished, MatchResults
                default -> { }
            }
        }
    }

    // ------------------------------------------------------------ commands

    public void createRoom() {
        connection.trySend(new CreateRoom());
    }

    public void joinRoom(String code) {
        connection.trySend(new JoinRoom(code));
    }

    public void leaveRoom() {
        connection.trySend(new LeaveRoom());
        roomCode = null;
        roomPlayers = List.of();
    }

    public void requestRoomList() {
        connection.trySend(new ListRooms());
    }

    public void setReady(boolean ready) {
        // TODO: send SetReady once the server supports starting matches.
    }

    public void sendSnapshotIfDue(GameSimulation simulation) {
        // TODO: every Protocol.SNAPSHOT_INTERVAL_MILLIS during a match, send
        //       new StateUpdate(PlayerSnapshot.capture(simulation, ++sequence)).
    }

    // ------------------------------------------------------------ queries

    public boolean isConnected() {
        return disconnectReason == null && !connection.isClosed();
    }

    public String disconnectReason() {
        return disconnectReason;
    }

    public boolean inRoom() {
        return roomCode != null;
    }

    public String roomCode() {
        return roomCode;
    }

    public int hostId() {
        return hostId;
    }

    public int playerId() {
        return playerId;
    }

    public String playerName() {
        return playerName;
    }

    public List<PlayerInfo> roomPlayers() {
        return roomPlayers;
    }

    public List<RoomSummary> roomList() {
        return roomList;
    }

    public long pingMillis() {
        return pingMillis;
    }

    /** Most recent error from the server, or null. */
    public String lastError() {
        return lastError;
    }

    @Override
    public void close() {
        heartbeat.shutdownNow();
        connection.close();
    }
}
