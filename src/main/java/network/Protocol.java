package network;

/** Shared constants for the client and server. Bump VERSION whenever the wire format changes. */
public final class Protocol {
    public static final int VERSION = 1;
    public static final int DEFAULT_PORT = 7777;

    /** Largest frame either side will accept; protects the server from garbage or hostile lengths. */
    public static final int MAX_FRAME_BYTES = 16 * 1024;

    public static final int MAX_NAME_LENGTH = 12;
    public static final int MAX_PLAYERS_PER_ROOM = 4;
    public static final int ROOM_CODE_LENGTH = 4;

    /** Clients send a snapshot at most this often (milliseconds). 50 ms = 20 updates per second. */
    public static final long SNAPSHOT_INTERVAL_MILLIS = 50;
    /** Client heartbeat interval. */
    public static final long PING_INTERVAL_MILLIS = 2_000;
    /** A connection that has been silent this long is considered dead. */
    public static final int READ_TIMEOUT_MILLIS = 10_000;
    /** Countdown between "everyone ready" and the ball being playable. */
    public static final int MATCH_COUNTDOWN_MILLIS = 3_000;

    private Protocol() {
    }

    /**
     * The in-game font only has A-Z, 0-9, space and a little punctuation, so names are
     * normalised to that set before anyone sees them.
     */
    public static String sanitizeName(String raw) {
        if (raw == null) {
            return "PLAYER";
        }
        StringBuilder builder = new StringBuilder();
        for (char character : raw.toUpperCase().toCharArray()) {
            if ((character >= 'A' && character <= 'Z') || (character >= '0' && character <= '9')
                    || character == ' ') {
                builder.append(character);
            }
            if (builder.length() >= MAX_NAME_LENGTH) {
                break;
            }
        }
        String name = builder.toString().trim();
        return name.isEmpty() ? "PLAYER" : name;
    }
}
