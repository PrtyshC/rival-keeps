package com.rivalkeeps.client.audio;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Logger;
import java.util.prefs.Preferences;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;

/**
 * Plays the game's sound effects and music from assets/sounds and assets/music (spec 4.4, Phase 12).
 * Java's built-in sound only reads WAV, so every file is a WAV. Any thread may call play or music: they
 * only hand the name to one audio thread, which loads and starts the clip, so the Swing thread never waits
 * on the sound card. Sound is off until enable() is called, which keeps tests silent, and every failure
 * (no sound card, a missing file) just means silence.
 */
public final class Sound {

    private static final Logger LOG = Logger.getLogger(Sound.class.getName());
    private static final Path SOUNDS = Path.of("assets", "sounds");
    private static final Path MUSIC = Path.of("assets", "music");
    /** How many copies of one effect may overlap. Arrow shots and hits pile up in a big fight. */
    private static final int VOICES = 3;
    /** The same effect is not restarted more often than this, or a volley turns into a buzz. */
    private static final long MIN_GAP_NANOS = 45_000_000L;
    private static final int VOLUME_STEPS = 10;

    private static final ExecutorService AUDIO = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "audio");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<String, Clip[]> CLIPS = new ConcurrentHashMap<>();
    private static final Map<String, Integer> NEXT_VOICE = new ConcurrentHashMap<>();
    private static final Map<String, Long> LAST_PLAYED = new ConcurrentHashMap<>();
    private static volatile boolean enabled;
    private static volatile int effectsLevel = 7;
    private static volatile int musicLevel = 5;
    // Touched only on the audio thread.
    private static Clip musicClip;
    private static String musicName = "";

    private Sound() {
    }

    /** Turns sound on and restores the volumes from the last run. Called once by the client's main. */
    public static void enable() {
        Preferences saved = Preferences.userNodeForPackage(Sound.class);
        effectsLevel = clampLevel(saved.getInt("effects", effectsLevel));
        musicLevel = clampLevel(saved.getInt("music", musicLevel));
        enabled = true;
    }

    /** Plays a sound effect by file name without ".wav". Unknown names are ignored. */
    public static void play(String name) {
        if (!enabled || effectsLevel == 0) {
            return;
        }
        long now = System.nanoTime();
        Long last = LAST_PLAYED.put(name, now);
        if (last != null && now - last < MIN_GAP_NANOS) {
            LAST_PLAYED.put(name, last);
            return;
        }
        AUDIO.execute(() -> start(name));
    }

    /** Switches the looping background music. "" stops it. Asking for the track already playing does nothing. */
    public static void music(String name) {
        if (enabled) {
            AUDIO.execute(() -> switchMusic(name, true));
        }
    }

    /** Plays a track once (victory, defeat) in place of the looping music. */
    public static void musicOnce(String name) {
        if (enabled) {
            AUDIO.execute(() -> switchMusic(name, false));
        }
    }

    public static int effectsLevel() {
        return effectsLevel;
    }

    public static int musicLevel() {
        return musicLevel;
    }

    /** Volumes go from 0 (off) to 10. They are saved, so the next run starts with the same levels. */
    public static void effectsLevel(int level) {
        effectsLevel = clampLevel(level);
        save("effects", effectsLevel);
    }

    public static void musicLevel(int level) {
        musicLevel = clampLevel(level);
        save("music", musicLevel);
        if (enabled) {
            AUDIO.execute(() -> setGain(musicClip, musicLevel));
        }
    }

    static int clampLevel(int level) {
        return Math.max(0, Math.min(VOLUME_STEPS, level));
    }

    /** Level 0..10 as decibels for the line: 10 is full volume, each step down is about 3 dB quieter. */
    static float decibels(int level) {
        return level <= 0 ? -80f : (level - VOLUME_STEPS) * 3f;
    }

    private static void save(String key, int level) {
        if (enabled) {
            Preferences.userNodeForPackage(Sound.class).putInt(key, level);
        }
    }

    private static void start(String name) {
        Clip[] voices = CLIPS.computeIfAbsent(name, n -> {
            Clip[] loaded = new Clip[VOICES];
            for (int i = 0; i < VOICES; i++) {
                loaded[i] = open(SOUNDS.resolve(n + ".wav"));
            }
            return loaded;
        });
        int voice = NEXT_VOICE.merge(name, 1, (a, b) -> (a + 1) % VOICES);
        Clip clip = voices[voice % VOICES];
        if (clip != null) {
            clip.stop();
            clip.setFramePosition(0);
            setGain(clip, effectsLevel);
            clip.start();
        }
    }

    private static void switchMusic(String name, boolean loop) {
        if (name.equals(musicName)) {
            return;
        }
        if (musicClip != null) {
            musicClip.stop();
            musicClip.close();
            musicClip = null;
        }
        musicName = name;
        if (name.isEmpty()) {
            return;
        }
        musicClip = open(MUSIC.resolve(name + ".wav"));
        if (musicClip != null) {
            setGain(musicClip, musicLevel);
            if (loop) {
                musicClip.loop(Clip.LOOP_CONTINUOUSLY);
            } else {
                musicClip.start();
            }
        }
    }

    private static Clip open(Path file) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try (AudioInputStream in = AudioSystem.getAudioInputStream(file.toFile())) {
            Clip clip = AudioSystem.getClip();
            clip.open(in);
            return clip;
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException
                | IllegalArgumentException | SecurityException e) {
            LOG.warning("could not load sound " + file + ": " + e);
            return null;
        }
    }

    private static void setGain(Clip clip, int level) {
        if (clip != null && clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), decibels(level))));
        }
    }
}
