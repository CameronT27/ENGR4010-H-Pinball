package network;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import network.Message.*;

/**
 * Binary encoding for {@link Message}. Each message is one type byte followed by its fields,
 * written with DataOutputStream (big-endian). Framing (length prefix) is handled by
 * {@link Connection}.
 */
public final class MessageCodec {
    private static final byte HELLO = 1;
    private static final byte CREATE_ROOM = 2;
    private static final byte JOIN_ROOM = 3;
    private static final byte LIST_ROOMS = 4;
    private static final byte LEAVE_ROOM = 5;
    private static final byte SET_READY = 6;
    private static final byte STATE_UPDATE = 7;
    private static final byte PING = 8;

    private static final byte WELCOME = 50;
    private static final byte ERROR = 51;
    private static final byte ROOM_LIST = 52;
    private static final byte ROOM_STATE = 53;
    private static final byte MATCH_STARTING = 54;
    private static final byte PEER_STATE = 55;
    private static final byte PLAYER_FINISHED = 56;
    private static final byte MATCH_RESULTS = 57;
    private static final byte PONG = 58;

    /** Upper bound on list lengths read from the wire. */
    private static final int MAX_LIST = 256;

    private MessageCodec() {
    }

    public static byte[] encode(Message message) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(64);
        DataOutputStream out = new DataOutputStream(bytes);
        switch (message) {
            case Hello m -> {
                out.writeByte(HELLO);
                out.writeInt(m.protocolVersion());
                out.writeUTF(m.playerName());
            }
            case CreateRoom m -> out.writeByte(CREATE_ROOM);
            case JoinRoom m -> {
                out.writeByte(JOIN_ROOM);
                out.writeUTF(m.roomCode());
            }
            case ListRooms m -> out.writeByte(LIST_ROOMS);
            case LeaveRoom m -> out.writeByte(LEAVE_ROOM);
            case SetReady m -> {
                out.writeByte(SET_READY);
                out.writeBoolean(m.ready());
            }
            case StateUpdate m -> {
                out.writeByte(STATE_UPDATE);
                writeSnapshot(out, m.snapshot());
            }
            case Ping m -> {
                out.writeByte(PING);
                out.writeLong(m.clientTimeMillis());
            }
            case Welcome m -> {
                out.writeByte(WELCOME);
                out.writeInt(m.playerId());
                out.writeUTF(m.acceptedName());
            }
            case ErrorMessage m -> {
                out.writeByte(ERROR);
                out.writeUTF(m.reason());
            }
            case RoomList m -> {
                out.writeByte(ROOM_LIST);
                out.writeShort(m.rooms().size());
                for (RoomSummary room : m.rooms()) {
                    out.writeUTF(room.roomCode());
                    out.writeByte(room.playerCount());
                    out.writeByte(room.maxPlayers());
                    out.writeBoolean(room.inProgress());
                }
            }
            case RoomState m -> {
                out.writeByte(ROOM_STATE);
                out.writeUTF(m.roomCode());
                out.writeInt(m.hostId());
                out.writeByte(m.phase().ordinal());
                out.writeShort(m.players().size());
                for (PlayerInfo player : m.players()) {
                    out.writeInt(player.playerId());
                    out.writeUTF(player.name());
                    out.writeBoolean(player.ready());
                }
            }
            case MatchStarting m -> {
                out.writeByte(MATCH_STARTING);
                out.writeInt(m.matchId());
                out.writeInt(m.countdownMillis());
            }
            case PeerState m -> {
                out.writeByte(PEER_STATE);
                out.writeInt(m.playerId());
                writeSnapshot(out, m.snapshot());
            }
            case PlayerFinished m -> {
                out.writeByte(PLAYER_FINISHED);
                out.writeInt(m.playerId());
                out.writeInt(m.finalScore());
                out.writeBoolean(m.disconnected());
            }
            case MatchResults m -> {
                out.writeByte(MATCH_RESULTS);
                out.writeInt(m.matchId());
                out.writeShort(m.standings().size());
                for (Standing standing : m.standings()) {
                    out.writeInt(standing.playerId());
                    out.writeUTF(standing.name());
                    out.writeInt(standing.score());
                    out.writeInt(standing.level());
                    out.writeBoolean(standing.disconnected());
                }
            }
            case Pong m -> {
                out.writeByte(PONG);
                out.writeLong(m.clientTimeMillis());
            }
        }
        out.flush();
        return bytes.toByteArray();
    }

    public static Message decode(byte[] payload) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
        byte type = in.readByte();
        Message message = switch (type) {
            case HELLO -> new Hello(in.readInt(), in.readUTF());
            case CREATE_ROOM -> new CreateRoom();
            case JOIN_ROOM -> new JoinRoom(in.readUTF());
            case LIST_ROOMS -> new ListRooms();
            case LEAVE_ROOM -> new LeaveRoom();
            case SET_READY -> new SetReady(in.readBoolean());
            case STATE_UPDATE -> new StateUpdate(readSnapshot(in));
            case PING -> new Ping(in.readLong());
            case WELCOME -> new Welcome(in.readInt(), in.readUTF());
            case ERROR -> new ErrorMessage(in.readUTF());
            case ROOM_LIST -> {
                int count = readCount(in);
                List<RoomSummary> rooms = new ArrayList<>(count);
                for (int index = 0; index < count; index++) {
                    rooms.add(new RoomSummary(in.readUTF(), in.readUnsignedByte(),
                            in.readUnsignedByte(), in.readBoolean()));
                }
                yield new RoomList(List.copyOf(rooms));
            }
            case ROOM_STATE -> {
                String code = in.readUTF();
                int hostId = in.readInt();
                int phaseIndex = in.readUnsignedByte();
                RoomPhase[] phases = RoomPhase.values();
                if (phaseIndex >= phases.length) {
                    throw new IOException("Unknown room phase " + phaseIndex);
                }
                int count = readCount(in);
                List<PlayerInfo> players = new ArrayList<>(count);
                for (int index = 0; index < count; index++) {
                    players.add(new PlayerInfo(in.readInt(), in.readUTF(), in.readBoolean()));
                }
                yield new RoomState(code, hostId, phases[phaseIndex], List.copyOf(players));
            }
            case MATCH_STARTING -> new MatchStarting(in.readInt(), in.readInt());
            case PEER_STATE -> new PeerState(in.readInt(), readSnapshot(in));
            case PLAYER_FINISHED -> new PlayerFinished(in.readInt(), in.readInt(), in.readBoolean());
            case MATCH_RESULTS -> {
                int matchId = in.readInt();
                int count = readCount(in);
                List<Standing> standings = new ArrayList<>(count);
                for (int index = 0; index < count; index++) {
                    standings.add(new Standing(in.readInt(), in.readUTF(), in.readInt(),
                            in.readInt(), in.readBoolean()));
                }
                yield new MatchResults(matchId, List.copyOf(standings));
            }
            case PONG -> new Pong(in.readLong());
            default -> throw new IOException("Unknown message type " + type);
        };
        if (in.available() > 0) {
            throw new IOException("Trailing bytes after message type " + type);
        }
        return message;
    }

    private static int readCount(DataInputStream in) throws IOException {
        int count = in.readUnsignedShort();
        if (count > MAX_LIST) {
            throw new IOException("List too long: " + count);
        }
        return count;
    }

    private static void writeSnapshot(DataOutputStream out, PlayerSnapshot s) throws IOException {
        out.writeInt(s.sequence());
        out.writeInt(s.totalScore());
        out.writeInt(s.levelScore());
        out.writeInt(s.level());
        out.writeInt(s.ballsRemaining());
        out.writeInt(s.comboMultiplier());
        out.writeBoolean(s.gameOver());
        out.writeBoolean(s.ballInLauncher());
        out.writeFloat(s.ballX());
        out.writeFloat(s.ballY());
        out.writeFloat(s.leftFlipperTipX());
        out.writeFloat(s.leftFlipperTipY());
        out.writeFloat(s.rightFlipperTipX());
        out.writeFloat(s.rightFlipperTipY());
    }

    private static PlayerSnapshot readSnapshot(DataInputStream in) throws IOException {
        return new PlayerSnapshot(in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readInt(),
                in.readInt(), in.readBoolean(), in.readBoolean(), in.readFloat(), in.readFloat(),
                in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat());
    }
}
