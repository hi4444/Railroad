package dev.railroadide.railroad.minecraft.music;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.Mixer;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Covers choosing the audio output used by the music preview.
 */
public class AudioPreviewPlayerTest {
    /**
     * Restores the system default output after each test.
     */
    @AfterEach
    public void restoreDefaultOutput() {
        AudioPreviewPlayer.setOutputDeviceName(null);
    }

    /**
     * The chosen output is remembered by name, and clearing it goes back to the system default.
     */
    @Test
    public void outputChoiceIsRemembered() {
        List<Mixer.Info> devices = AudioPreviewPlayer.outputDevices();
        assertNotNull(devices);
        assertNull(AudioPreviewPlayer.getOutputDeviceName());
        AudioPreviewPlayer.setOutputDeviceName("Headset");
        assertEquals("Headset", AudioPreviewPlayer.getOutputDeviceName());
        AudioPreviewPlayer.setOutputDeviceName(null);
        assertNull(AudioPreviewPlayer.getOutputDeviceName());
    }

    /**
     * An output that has been unplugged since it was chosen falls back to the system default instead of failing.
     */
    @Test
    public void missingOutputFallsBackToTheDefault() throws LineUnavailableException {
        assumeFalse(AudioPreviewPlayer.outputDevices().isEmpty(), "no audio output on this machine");
        AudioPreviewPlayer.setOutputDeviceName("A device that is not plugged in");
        try (var player = new AudioPreviewPlayer()) {
            player.play(new float[SongRenderer.SAMPLE_RATE / 20], 0, () -> {
            });

            player.stop();
        }
    }
}
