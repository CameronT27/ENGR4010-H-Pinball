package network.server;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.SecureRandom;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import network.Connection;
import network.Message;
import network.Protocol;

/**
 * Accepts TCP connections and owns the set of game rooms. Every client gets its own
 * (virtual) thread that reads its messages; rooms synchronise internally, so the server
 * itself only needs concurrent maps.
 */
public final class GameServer implements AutoCloseable {
    /** No I, J or O: easy to read aloud, and every letter exists in the in-game font. */
    private static final String ROOM_CODE_ALPHABET = "ABCDEFGHKLMNPQRSTUVWXYZ";
    private static final DateTimeFormatter LOG_TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final int requestedPort;
    private final int minPlayersToStart;
    private final Map<String, GameRoom> rooms = new ConcurrentHashMap<>();
    private final Map<Integer, ClientSession> sessions = new ConcurrentHashMap<>();
    private final AtomicInteger nextPlayerId = new AtomicInteger(1);
    private final SecureRandom random = new SecureRandom();
    private volatile ServerSocket serverSocket;
    private volatile boolean running;

    public GameServer(int port, int minPlayersToStart) {
        this.requestedPort = port;
        this.minPlayersToStart = Math.max(1, minPlayersToStart);
    }

    /** Binds the port and starts accepting in the background. */
    public void start() throws IOException {
        ServerSocket socket = new ServerSocket();
        socket.setReuseAddress(true);
        socket.bind(new InetSocketAddress(requestedPort));
        serverSocket = socket;
        running = true;
        Thread.ofPlatform().name("pinball-accept").daemon(false).start(this::acceptLoop);
        log("Server listening on port " + port() + " (min players per match: " + minPlayersToStart + ")");
    }

    public int port() {
        return serverSocket == null ? requestedPort : serverSocket.getLocalPort();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                Connection connection = new Connection(socket);
                ClientSession session = new ClientSession(this, connection, nextPlayerId.getAndIncrement());
                Thread.ofVirtual().name("client-" + session.playerId()).start(session);
            } catch (IOException exception) {
                if (running) {
                    log("Accept failed: " + exception.getMessage());
                }
            }
        }
    }

    // ------------------------------------------------------------ called by ClientSession

    void registered(ClientSession session) {
        sessions.put(session.playerId(), session);
        log(session + " connected from " + session.remoteAddress());
    }

    void disconnected(ClientSession session, String reason) {
        sessions.remove(session.playerId());
        GameRoom room = session.room();
        if (room != null) {
            room.leave(session);
        }
        log(session + " disconnected (" + reason + ")");
    }

    GameRoom createRoom(ClientSession host) {
        for (int attempt = 0; attempt < 100; attempt++) {
            String code = randomRoomCode();
            GameRoom room = new GameRoom(this, code, minPlayersToStart);
            if (rooms.putIfAbsent(code, room) == null) {
                log("Room " + code + " created by " + host);
                return room;
            }
        }
        throw new IllegalStateException("Could not allocate a room code");
    }

    GameRoom findRoom(String code) {
        return code == null ? null : rooms.get(code.trim().toUpperCase());
    }

    void removeRoom(GameRoom room) {
        if (rooms.remove(room.code(), room)) {
            log("Room " + room.code() + " closed");
        }
    }

    List<Message.RoomSummary> roomSummaries() {
        List<Message.RoomSummary> summaries = new ArrayList<>();
        for (GameRoom room : rooms.values()) {
            summaries.add(room.summary());
        }
        return summaries;
    }

    private String randomRoomCode() {
        StringBuilder code = new StringBuilder(Protocol.ROOM_CODE_LENGTH);
        for (int index = 0; index < Protocol.ROOM_CODE_LENGTH; index++) {
            code.append(ROOM_CODE_ALPHABET.charAt(random.nextInt(ROOM_CODE_ALPHABET.length())));
        }
        return code.toString();
    }

    static void log(String text) {
        System.out.println("[" + LocalTime.now().format(LOG_TIME) + "] " + text);
    }

    @Override
    public void close() {
        running = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
            // shutting down
        }
        for (ClientSession session : sessions.values()) {
            session.close();
        }
    }
}
