package network.client;

import network.Message.PlayerInfo;
import network.Protocol;

/**
 * Temporary console client for testing the server before the in-game lobby screen exists.
 * Connects, creates or joins a room, and prints the lobby whenever it changes.
 * <pre>
 *   ./gradlew runTestClient --args="--name BILLY"              (creates a room)
 *   ./gradlew runTestClient --args="--name BOB --join ABCD"    (joins room ABCD)
 * </pre>
 * TODO: replace with a lobby screen inside Main.java.
 */
public final class LobbyTestClient {
    private LobbyTestClient() {
    }

    public static void main(String[] args) throws Exception {
        String host = "localhost";
        int port = Protocol.DEFAULT_PORT;
        String name = "PLAYER";
        String join = null;
        for (int index = 0; index < args.length; index++) {
            switch (args[index]) {
                case "--host" -> host = args[++index];
                case "--port" -> port = Integer.parseInt(args[++index]);
                case "--name" -> name = args[++index];
                case "--join" -> join = args[++index];
                default -> throw new IllegalArgumentException("Unknown argument: " + args[index]);
            }
        }

        try (GameClient client = GameClient.connect(host, port, name)) {
            System.out.println("Connected as " + client.playerName() + " (id " + client.playerId() + ")");
            if (join == null) {
                client.createRoom();
            } else {
                client.joinRoom(join);
            }
            String lastPrinted = "";
            String lastError = null;
            while (client.isConnected()) {
                client.update();
                if (client.lastError() != null && !client.lastError().equals(lastError)) {
                    lastError = client.lastError();
                    System.out.println("Server error: " + lastError);
                }
                String lobby = describe(client);
                if (!lobby.equals(lastPrinted)) {
                    System.out.println(lobby);
                    lastPrinted = lobby;
                }
                Thread.sleep(50);
            }
            System.out.println(client.disconnectReason());
        }
    }

    private static String describe(GameClient client) {
        if (!client.inRoom()) {
            return "Not in a room";
        }
        StringBuilder text = new StringBuilder("Room " + client.roomCode() + ":");
        for (PlayerInfo player : client.roomPlayers()) {
            text.append("\n  ").append(player.name());
            if (player.playerId() == client.hostId()) {
                text.append(" (host)");
            }
            if (player.playerId() == client.playerId()) {
                text.append(" <- you");
            }
        }
        return text.toString();
    }
}
