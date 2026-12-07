package network.server;

import java.io.EOFException;
import java.io.IOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;

import network.Connection;
import network.Message;
import network.Message.*;
import network.Protocol;

/** One connected player on the server. Runs the read loop for that player's socket. */
final class ClientSession implements Runnable {
    /** Generous cap: 20 snapshots + a ping per second is the normal load. */
    private static final int MAX_MESSAGES_PER_SECOND = 120;

    private final GameServer server;
    private final Connection connection;
    private final int playerId;
    private volatile String name = "PLAYER";
    private volatile GameRoom room;
    private long rateWindowStart = System.nanoTime();
    private int messagesInWindow;

    ClientSession(GameServer server, Connection connection, int playerId) {
        this.server = server;
        this.connection = connection;
        this.playerId = playerId;
    }

    @Override
    public void run() {
        String reason = "closed";
        try {
            if (!handshake()) {
                reason = "bad handshake";
                return;
            }
            server.registered(this);
            while (!connection.isClosed()) {
                Message message = connection.receive();
                if (!withinRateLimit()) {
                    send(new ErrorMessage("TOO MANY MESSAGES"));
                    reason = "rate limit";
                    return;
                }
                handle(message);
            }
        } catch (SocketTimeoutException exception) {
            reason = "timed out";
        } catch (EOFException | SocketException exception) {
            reason = "connection closed";
        } catch (IOException exception) {
            reason = "protocol error: " + exception.getMessage();
        } catch (RuntimeException exception) {
            reason = "server error: " + exception;
            exception.printStackTrace();
        } finally {
            connection.close();
            server.disconnected(this, reason);
        }
    }

    private boolean handshake() throws IOException {
        Message first = connection.receive();
        if (!(first instanceof Hello hello)) {
            send(new ErrorMessage("EXPECTED HELLO"));
            return false;
        }
        if (hello.protocolVersion() != Protocol.VERSION) {
            send(new ErrorMessage("VERSION MISMATCH: SERVER " + Protocol.VERSION
                    + " CLIENT " + hello.protocolVersion()));
            return false;
        }
        name = Protocol.sanitizeName(hello.playerName());
        send(new Welcome(playerId, name));
        return true;
    }

    private void handle(Message message) {
        switch (message) {
            case Ping ping -> send(new Pong(ping.clientTimeMillis()));
            case ListRooms ignored -> send(new RoomList(server.roomSummaries()));
            case CreateRoom ignored -> {
                leaveCurrentRoom();
                GameRoom created = server.createRoom(this);
                created.join(this); // cannot fail: the room is brand new
            }
            case JoinRoom join -> {
                GameRoom target = server.findRoom(join.roomCode());
                if (target == null) {
                    send(new ErrorMessage("ROOM " + join.roomCode().toUpperCase() + " NOT FOUND"));
                } else if (target != room) {
                    leaveCurrentRoom();
                    String failure = target.join(this);
                    if (failure != null) {
                        send(new ErrorMessage(failure));
                    }
                }
            }
            case LeaveRoom ignored -> leaveCurrentRoom();
            case SetReady ready -> {
                GameRoom current = room;
                if (current != null) {
                    current.setReady(this, ready.ready());
                }
            }
            case StateUpdate update -> {
                GameRoom current = room;
                if (current != null) {
                    current.stateUpdate(this, update.snapshot());
                }
            }
            case Hello ignored -> send(new ErrorMessage("ALREADY CONNECTED"));
            default -> send(new ErrorMessage("UNEXPECTED MESSAGE"));
        }
    }

    private void leaveCurrentRoom() {
        GameRoom current = room;
        if (current != null) {
            current.leave(this);
        }
    }

    private boolean withinRateLimit() {
        long now = System.nanoTime();
        if (now - rateWindowStart >= 1_000_000_000L) {
            rateWindowStart = now;
            messagesInWindow = 0;
        }
        return ++messagesInWindow <= MAX_MESSAGES_PER_SECOND;
    }

    void send(Message message) {
        connection.trySend(message);
    }

    void close() {
        connection.close();
    }

    int playerId() {
        return playerId;
    }

    String name() {
        return name;
    }

    GameRoom room() {
        return room;
    }

    void setRoom(GameRoom room) {
        this.room = room;
    }

    String remoteAddress() {
        return connection.remoteAddress();
    }

    @Override
    public String toString() {
        return name + "#" + playerId;
    }
}
