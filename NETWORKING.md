# Online play: work in progress (milestone 1)

## Plan

Each player runs the pinball physics on their own computer, so flippers have no lag. A
dedicated server handles connections, lobbies and matches, and relays each player's state
(score, balls, ball and flipper positions) to the others about 20 times a second.

## Progress

**Done**
- [x] Message protocol: all message types, binary encoding, length-prefixed frames (`network/Message.java`, `MessageCodec.java`, `Connection.java`)
- [x] Data to sync between players (`network/PlayerSnapshot.java`)
- [x] Server accepts connections, one thread per player (`network/server/GameServer.java`)
- [x] Handshake with version check, ping/pong heartbeat, timeouts, rate limit (`network/server/ClientSession.java`)
- [x] Lobbies: create with a 4-letter code, join, leave, room list, host migration (`network/server/GameRoom.java`)
- [x] Client: connect, background reader, heartbeat, lobby state (`network/client/GameClient.java`)
- [x] Console test client for trying lobbies (`network/client/LobbyTestClient.java`)

**To do**
- [ ] Ready-up and match start with countdown
- [ ] Send player snapshots during a match and relay them to the others
- [ ] Server-side score checks (anti-cheat)
- [ ] Match end: final standings, back to the lobby for a rematch
- [ ] Handle players leaving mid-match
- [ ] In-game screens in `Main.java`: lobby, countdown, opponents panel, results
- [ ] `--connect` options for the game

## Try it

```bash
./gradlew runServer
./gradlew runTestClient --args="--name ALICE"              # prints a room code, e.g. ABCD
./gradlew runTestClient --args="--name BOB --join ABCD"    # in a second terminal
```
Both terminals show the room updating as players join and leave.
