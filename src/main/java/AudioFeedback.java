import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;

public final class AudioFeedback implements AutoCloseable {
    private final Map<String, Clip> effects = new HashMap<>();
    private final Clip menuMusic;
    private final Clip gameplayMusic;
    private Clip currentMusic;
    private boolean muted;

    public AudioFeedback() {
        effects.put("click", loadClip("assets/sounds/click.wav"));
        effects.put("bounce", loadClip("assets/sounds/bounce.wav"));
        effects.put("purchase", loadClip("assets/sounds/Purchase.wav"));
        effects.put("error", loadClip("assets/sounds/Error.wav"));
        menuMusic = loadClip("assets/music/music.wav");
        gameplayMusic = loadClip("assets/music/fight.wav");
    }

    public void update(GameSimulation simulation, InputState input) {
        if (input.leftFlipperPressedThisFrame() || input.rightFlipperPressedThisFrame()) {
            playEffect("click");
        }
        if (simulation.consumeLaunchEvent()) {
            playEffect("click");
        }
        boolean bumperHit = simulation.consumeBumperEvent();
        boolean kickerHit = simulation.consumeKickerEvent();
        if (bumperHit || kickerHit) {
            playEffect("bounce");
        }
        if (simulation.consumeDrainEvent()) {
            playEffect("error");
        }
        if (simulation.consumeLevelUpEvent()) {
            playEffect("purchase");
        }
    }

    public void updateMusic(boolean menu) {
        Clip nextMusic = menu ? menuMusic : gameplayMusic;
        if (nextMusic != currentMusic) {
            if (currentMusic != null) {
                currentMusic.stop();
            }
            currentMusic = nextMusic;
        }
        if (!muted && currentMusic != null && !currentMusic.isRunning()) {
            currentMusic.setFramePosition(0);
            currentMusic.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    public void toggleMute() {
        muted = !muted;
        if (muted) {
            if (currentMusic != null) {
                currentMusic.stop();
            }
            for (Clip clip : effects.values()) {
                if (clip != null) {
                    clip.stop();
                }
            }
        } else if (currentMusic != null) {
            currentMusic.setFramePosition(0);
            currentMusic.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    public boolean isMuted() {
        return muted;
    }

    public void playPurchase() {
        playEffect("purchase");
    }

    public void playError() {
        playEffect("error");
    }

    public void playClick() {
        playEffect("click");
    }

    private Clip loadClip(String resourcePath) {
        try (InputStream resource = AudioFeedback.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (resource == null) {
                System.err.println("Audio resource not found: " + resourcePath);
                return null;
            }
            try (AudioInputStream audioStream = AudioSystem.getAudioInputStream(resource)) {
                Clip clip = AudioSystem.getClip();
                clip.open(audioStream);
                return clip;
            }
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException | IllegalArgumentException exception) {
            System.err.println("Unable to load audio resource " + resourcePath + ": " + exception.getMessage());
            return null;
        }
    }

    private void playEffect(String name) {
        if (muted) {
            return;
        }
        Clip clip = effects.get(name);
        if (clip == null) {
            return;
        }
        clip.stop();
        clip.setFramePosition(0);
        clip.start();
    }

    @Override
    public void close() {
        if (currentMusic != null) {
            currentMusic.stop();
        }
        for (Clip clip : effects.values()) {
            if (clip != null) {
                clip.close();
            }
        }
        if (menuMusic != null) {
            menuMusic.close();
        }
        if (gameplayMusic != null) {
            gameplayMusic.close();
        }
    }
}
