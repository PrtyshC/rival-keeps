package com.rivalkeeps.client.audio;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Volume maths, and a check that every sound the code asks for is a WAV file Java can read. */
class SoundTest {

    /** Every name passed to Sound.play or Sound.music anywhere in the client. */
    private static final List<String> EFFECTS = List.of("click", "tab", "deny", "key_wrong", "seq_done",
            "seq_timeout", "upgrade", "item_spawn", "challenge", "match_found", "friend", "pause", "resume", "tick",
            "sell", "buy", "recruit", "repair", "coin", "chest", "hit_1", "hit_2", "hit_3", "shield", "sabotage",
            "key_1", "key_2", "key_3", "key_4", "key_5", "key_6", "key_7", "key_8", "explosion", "meteor_impact",
            "meteor_warning", "castle_hit", "shot_arrow", "shot_heavy", "shot_fire", "death", "build", "horn",
            "horn_overtime", "alarm", "lightning", "heartbeat", "volley", "tar", "streak_up", "golden_hour",
            "countdown", "countdown_go");
    private static final List<String> MUSIC = List.of("lobby", "battle", "overtime", "victory", "defeat");

    @Test
    void volumeLevelsAreClampedAndMapToDecibels() {
        assertEquals(0, Sound.clampLevel(-3));
        assertEquals(10, Sound.clampLevel(99));
        assertEquals(0f, Sound.decibels(10), "level 10 is full volume");
        assertEquals(-15f, Sound.decibels(5));
        assertTrue(Sound.decibels(0) <= -80f, "level 0 is silence");
    }

    @Test
    void soundIsSilentUntilEnabledAndUnknownNamesAreIgnored() {
        assertDoesNotThrow(() -> Sound.play("no_such_sound"));
        assertDoesNotThrow(() -> Sound.music("no_such_track"));
        assertDoesNotThrow(() -> Sound.musicOnce(""));
    }

    @Test
    void everySoundTheGameUsesIsAReadableWavFile() throws Exception {
        Assumptions.assumeTrue(Files.isDirectory(Path.of("assets", "sounds")), "sounds not built");
        for (String name : EFFECTS) {
            check(Path.of("assets", "sounds", name + ".wav"));
        }
        for (String name : MUSIC) {
            check(Path.of("assets", "music", name + ".wav"));
        }
    }

    private static void check(Path file) throws Exception {
        assertTrue(Files.isRegularFile(file), "missing " + file);
        try (AudioInputStream in = AudioSystem.getAudioInputStream(file.toFile())) {
            AudioFormat format = in.getFormat();
            assertEquals(AudioFormat.Encoding.PCM_SIGNED, format.getEncoding(), file.toString());
            assertEquals(16, format.getSampleSizeInBits(), file.toString());
            assertTrue(in.getFrameLength() > 0, file + " is empty");
        }
    }
}
