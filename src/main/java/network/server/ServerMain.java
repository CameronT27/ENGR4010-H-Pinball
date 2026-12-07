package network.server;

import network.Protocol;

/**
 * Headless dedicated server. Run with:
 * <pre>
 *   ./gradlew runServer                          (port 7777, 2 players per match)
 *   ./gradlew runServer --args="--port 9000 --min-players 1"
 * </pre>
 */
public final class ServerMain {
    private ServerMain() {
    }

    public static void main(String[] args) throws Exception {
        int port = Protocol.DEFAULT_PORT;
        int minPlayers = 2;
        for (int index = 0; index < args.length; index++) {
            switch (args[index]) {
                case "--port" -> port = Integer.parseInt(args[++index]);
                case "--min-players" -> minPlayers = Integer.parseInt(args[++index]);
                default -> {
                    System.err.println("Unknown argument: " + args[index]);
                    System.err.println("Usage: ServerMain [--port N] [--min-players N]");
                    System.exit(1);
                }
            }
        }
        GameServer server = new GameServer(port, minPlayers);
        Runtime.getRuntime().addShutdownHook(new Thread(server::close, "pinball-shutdown"));
        server.start();
    }
}
