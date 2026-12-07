package network;

import game.GameSimulation;
import game.Vec2;

/**
 * The slice of one player's game state that other players need to see: scores and progress for
 * the leaderboard, plus ball and flipper positions so a client can draw a live mini view.
 */
public record PlayerSnapshot(
        int sequence,
        int totalScore,
        int levelScore,
        int level,
        int ballsRemaining,
        int comboMultiplier,
        boolean gameOver,
        boolean ballInLauncher,
        float ballX,
        float ballY,
        float leftFlipperTipX,
        float leftFlipperTipY,
        float rightFlipperTipX,
        float rightFlipperTipY) {

    public static PlayerSnapshot capture(GameSimulation simulation, int sequence) {
        Vec2 ball = simulation.ball().position();
        Vec2 left = simulation.leftFlipper().endpoint();
        Vec2 right = simulation.rightFlipper().endpoint();
        return new PlayerSnapshot(
                sequence,
                simulation.totalScore(),
                simulation.score(),
                simulation.level(),
                simulation.ballsRemaining(),
                simulation.comboMultiplier(),
                simulation.gameOver(),
                simulation.ballInLauncher(),
                ball.x(), ball.y(),
                left.x(), left.y(),
                right.x(), right.y());
    }

    /** Snapshot used for a player who has not reported anything yet. */
    public static PlayerSnapshot empty() {
        return new PlayerSnapshot(0, 0, 0, 1, 0, 1, false, true, 0, 0, 0, 0, 0, 0);
    }
}
