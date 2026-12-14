package dev.railroadide.railroad.minecraft.music;

import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers rendering loop sections, pitch bends and instrument effects.
 */
public class SongEffectsTest {
    /**
     * A looped section makes the render as long as the played song, and the repeated note sounds on every pass.
     */
    @Test
    public void loopsLengthenTheRender() throws IOException {
        var song = new SequencerSong();
        song.setInstrument(0, SequencerSong.Instrument.synth(SynthVoice.SINE));
        song.addNote(new SequencerSong.Note(0, 1, 69, 0, 100));
        song.addNote(new SequencerSong.Note(7, 1, 60, 0, 100));
        song.addLoop(new SequencerSong.Loop(0, 4, 3));
        float[] rendered = new SongRenderer(null).render(song);
        int samplesPerStep = (int) Math.round(song.secondsPerStep() * SongRenderer.SAMPLE_RATE);
        assertTrue(rendered.length >= song.playedLengthInSteps() * samplesPerStep - 1);
        for (int pass = 0; pass < 3; pass++) {
            assertTrue(peak(rendered, pass * 4 * samplesPerStep, samplesPerStep / 2) > 0.05, "pass " + pass);
        }
    }

    /**
     * Bending up raises the pitch: the bent note crosses zero more often than the plain one.
     */
    @Test
    public void bendsRaiseThePitch() {
        float[] plain = new float[SongRenderer.SAMPLE_RATE * 2];
        for (int index = 0; index < plain.length; index++) {
            plain[index] = (float) Math.sin(2 * Math.PI * 200 * index / SongRenderer.SAMPLE_RATE);
        }

        int held = SongRenderer.SAMPLE_RATE / 4;
        float[] bent = SongRenderer.bendPitch(plain, 12, held);
        assertTrue(bent.length < plain.length);
        int window = SongRenderer.SAMPLE_RATE / 10;
        assertEquals(zeroCrossings(plain, held, window) * 2, zeroCrossings(bent, held, window), 4);
        assertEquals(0, SongRenderer.bendPitch(new float[0], 3, held).length);
    }

    /**
     * No effects return the samples unchanged; echo and reverb ring on after the dry sound, and drive stays in range.
     */
    @Test
    public void effectsAddTailsAndStayInRange() {
        float[] click = new float[SongRenderer.SAMPLE_RATE / 10];
        click[0] = 1;
        double secondsPerStep = 0.125;
        assertSame(click,
            AudioEffects.apply(click, SequencerSong.Effects.NONE, secondsPerStep, SongRenderer.SAMPLE_RATE));
        float[] echoed = AudioEffects.apply(click, new SequencerSong.Effects(100, 0, 100, 0), secondsPerStep,
            SongRenderer.SAMPLE_RATE);
        int delay = (int) Math.round(3 * secondsPerStep * SongRenderer.SAMPLE_RATE);
        assertTrue(echoed.length > delay);
        assertTrue(Math.abs(echoed[delay]) > 0.3f);
        float[] reverberant = AudioEffects.apply(click, new SequencerSong.Effects(0, 100, 100, 0), secondsPerStep,
            SongRenderer.SAMPLE_RATE);
        assertTrue(reverberant.length > click.length);
        float[] loud = SynthVoice.SQUARE.render(60, 0.2, SongRenderer.SAMPLE_RATE);
        float[] driven = AudioEffects.apply(loud, new SequencerSong.Effects(0, 0, 40, 100), secondsPerStep,
            SongRenderer.SAMPLE_RATE);
        assertTrue(peak(driven, 0, driven.length) <= 1.0001f);
    }

    private static float peak(float[] samples, int from, int length) {
        float peak = 0;
        for (int index = from; index < Math.min(samples.length, from + length); index++) {
            peak = Math.max(peak, Math.abs(samples[index]));
        }

        return peak;
    }

    private static int zeroCrossings(float[] samples, int from, int length) {
        int crossings = 0;
        for (int index = Math.max(1, from); index < Math.min(samples.length, from + length); index++) {
            if ((samples[index - 1] < 0) != (samples[index] < 0)) {
                crossings++;
            }
        }

        return crossings;
    }
}
