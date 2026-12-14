package dev.railroadide.railroad.minecraft.music;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the sequencer's editing sounds.
 */
public class FeedbackSoundsTest {
    /**
     * The pop is short, audible, stays in range and starts and ends silently so it does not click.
     */
    @Test
    public void popIsShortAndClickFree() {
        float[] pop = FeedbackSounds.pop(SongRenderer.SAMPLE_RATE);
        assertTrue(pop.length > 0 && pop.length <= SongRenderer.SAMPLE_RATE / 10);
        float peak = 0;
        for (float sample : pop) {
            peak = Math.max(peak, Math.abs(sample));
        }

        assertTrue(peak > 0.1f && peak <= 1f, "peak " + peak);
        assertEquals(0, pop[0], 1e-6);
        assertEquals(0, pop[pop.length - 1], 1e-3);
    }
}
