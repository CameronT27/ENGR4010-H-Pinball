package game;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.UnsupportedAudioFileException;

public final class AudioFeedback implements AutoCloseable {
    private static final float SAMPLE_RATE = 44100.0f;
    private static final AudioFormat GENERATED_FORMAT = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
    private static final int CHARGE_BUFFER_FRAMES = 256;

    private final Map<String, Clip> effects = new HashMap<>();
    private final Clip menuMusic;
    private final Clip gameplayMusic;
    private Clip currentMusic;
    private final AtomicBoolean chargeWarningShown = new AtomicBoolean();
    private volatile boolean chargeActive;
    private volatile float chargePower;
    private volatile boolean closed;
    private volatile SourceDataLine chargeLine;
    private Thread chargeThread;
    private volatile boolean muted;

    public AudioFeedback() {
        effects.put("click", loadClip("assets/sounds/click.wav"));
        effects.put("bounce", loadClip("assets/sounds/bounce.wav"));
        effects.put("purchase", loadClip("assets/sounds/Purchase.wav"));
        effects.put("error", loadClip("assets/sounds/Error.wav"));
        effects.put("spring", createSpringClip());
        menuMusic = loadClip("assets/music/music.wav");
        gameplayMusic = loadClip("assets/music/fight.wav");
    }

    public void update(GameSimulation simulation, InputState input) {
        if (input.leftFlipperPressedThisFrame() || input.rightFlipperPressedThisFrame()) {
            playEffect("click");
        }
        boolean launched = simulation.consumeLaunchEvent();
        if (launched) {
            playEffect("spring");
        }
        boolean charging = !launched && input.launchButton() && simulation.ballInLauncher()
                && !simulation.gameOver() && simulation.launcherPower() > 0.0f;
        updateChargingSound(charging, simulation.launcherPower());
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
            chargeActive = false;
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

    private Clip createSpringClip() {
        int frameCount = (int) (SAMPLE_RATE * 0.55f);
        byte[] samples = new byte[frameCount * 2];
        double phase = 0.0;
        for (int frame = 0; frame < frameCount; frame++) {
            double time = frame / (double) SAMPLE_RATE;
            double envelope = Math.exp(-6.5 * time) * (1.0 - Math.exp(-90.0 * time));
            double frequency = 620.0 * Math.exp(-4.2 * time) + 95.0;
            phase += 2.0 * Math.PI * frequency / SAMPLE_RATE;
            double wave = Math.sin(phase) + 0.28 * Math.sin(phase * 2.03);
            short sample = (short) (wave * envelope * Short.MAX_VALUE * 0.62);
            samples[frame * 2] = (byte) (sample & 0xff);
            samples[frame * 2 + 1] = (byte) (sample >> 8);
        }

        try (AudioInputStream audioStream = new AudioInputStream(
                new ByteArrayInputStream(samples), GENERATED_FORMAT, frameCount)) {
            Clip clip = AudioSystem.getClip();
            clip.open(audioStream);
            return clip;
        } catch (IOException | LineUnavailableException | IllegalArgumentException exception) {
            System.err.println("Unable to create procedural spring sound: " + exception.getMessage());
            return null;
        }
    }

    private synchronized void updateChargingSound(boolean charging, float power) {
        if (!charging || muted || closed) {
            chargeActive = false;
            return;
        }
        chargePower = Math.max(0.0f, Math.min(1.0f, power));
        chargeActive = true;
        if (chargeThread == null) {
            chargeThread = new Thread(this::runChargingSound, "pinball-charge-audio");
            chargeThread.setDaemon(true);
            chargeThread.start();
        }
    }

    private void runChargingSound() {
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, GENERATED_FORMAT);
        try (SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info)) {
            chargeLine = line;
            line.open(GENERATED_FORMAT);
            line.start();
            byte[] buffer = new byte[CHARGE_BUFFER_FRAMES * 2];
            double phase = 0.0;
            double envelope = 0.0;
            long framePosition = 0;
            while (!closed) {
                boolean playing = chargeActive && !muted;
                float power = chargePower;
                for (int frame = 0; frame < CHARGE_BUFFER_FRAMES; frame++) {
                    double targetEnvelope = playing ? 1.0 : 0.0;
                    double envelopeRate = playing ? 1.0 / (SAMPLE_RATE * 0.025)
                            : 1.0 / (SAMPLE_RATE * 0.045);
                    envelope += (targetEnvelope - envelope) * envelopeRate;
                    short sample = 0;
                    if (playing) {
                        double time = framePosition / (double) SAMPLE_RATE;
                        double frequency = 180.0 + power * 470.0;
                        double pulse = 0.72 + 0.28 * Math.sin(2.0 * Math.PI * (5.0 + power * 3.0) * time);
                        double wave = Math.sin(phase) + 0.22 * Math.sin(phase * 2.0);
                        double amplitude = (0.055 + power * 0.075) * pulse * envelope;
                        sample = (short) (wave * amplitude * Short.MAX_VALUE);
                        phase += 2.0 * Math.PI * frequency / SAMPLE_RATE;
                        if (phase >= 2.0 * Math.PI) {
                            phase -= 2.0 * Math.PI;
                        }
                    }
                    buffer[frame * 2] = (byte) (sample & 0xff);
                    buffer[frame * 2 + 1] = (byte) (sample >> 8);
                    framePosition++;
                }
                line.write(buffer, 0, buffer.length);
            }
        } catch (LineUnavailableException | IllegalArgumentException exception) {
            if (chargeWarningShown.compareAndSet(false, true)) {
                System.err.println("Procedural charge sound is unavailable: " + exception.getMessage());
            }
        } finally {
            chargeLine = null;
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
        closed = true;
        chargeActive = false;
        SourceDataLine line = chargeLine;
        if (line != null) {
            line.stop();
            line.close();
        }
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
