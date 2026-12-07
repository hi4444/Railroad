package dev.railroadide.railroad.minecraft.music;

import dev.railroadide.railroad.AppResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the recorded instruments that ship with Railroad.
 */
public class SampledInstrumentTest {
    /**
     * Every recording an instrument names is packaged, and so are the credits its license asks for.
     */
    @Test
    public void everyRecordingShips() throws IOException {
        for (SampledInstrument sampled : SampledInstrument.values()) {
            assertTrue(sampled.samplePitches().length > 0, sampled.name());
            for (int samplePitch : sampled.samplePitches()) {
                try (InputStream stream = AppResources.getResourceAsStream(sampled.resourcePath(samplePitch))) {
                    assertNotNull(stream, sampled.resourcePath(samplePitch));
                }
            }
        }

        try (InputStream credits = AppResources.getResourceAsStream("sounds/instruments/CREDITS.txt")) {
            assertNotNull(credits);
        }
    }

    /**
     * A note plays the closest recording, and notes past either end of the range use the outermost one.
     */
    @Test
    public void notesUseTheNearestRecording() {
        SampledInstrument piano = SampledInstrument.PIANO;
        assertEquals("sounds/instruments/piano/C4.ogg", piano.resourcePath(piano.nearestSamplePitch(60)));
        assertEquals("sounds/instruments/piano/C4.ogg", piano.resourcePath(piano.nearestSamplePitch(61)));
        assertEquals("sounds/instruments/piano/Ds4.ogg", piano.resourcePath(piano.nearestSamplePitch(62)));
        assertEquals(24, piano.nearestSamplePitch(0));
        assertEquals(108, piano.nearestSamplePitch(127));
    }

    /**
     * A recorded note sounds, is held for its length plus the release, and gets quieter when it is let go.
     */
    @Test
    public void recordedNotesRender() throws IOException {
        var renderer = new SongRenderer(null);
        var piano = SequencerSong.Instrument.sampled(SampledInstrument.PIANO);
        double seconds = 0.5;
        float[] note = renderer.renderNote(piano, 62, seconds);
        int held = (int) (seconds * SongRenderer.SAMPLE_RATE);
        int release = (int) (SampledInstrument.PIANO.releaseSeconds() * SongRenderer.SAMPLE_RATE);
        assertEquals(held + release, note.length);
        assertTrue(peak(note, 0, held) > 0.05);
        assertTrue(peak(note, note.length - release / 4, release / 4) < peak(note, 0, held));
        assertFalse(piano.isPercussion());
    }

    /**
     * Recorded instruments survive saving, and an instrument with two sources is refused.
     */
    @Test
    public void recordedInstrumentsAreSaved() throws IOException {
        var song = new SequencerSong();
        int bass = song.addInstrument(SequencerSong.Instrument.sampled(SampledInstrument.ELECTRIC_BASS)
            .withEffects(new SequencerSong.Effects(10, 20, 80, 0)));
        song.addNote(new SequencerSong.Note(0, 2, 40, bass, 90));
        SequencerSong loaded = SequencerSongFormat.parse(SequencerSongFormat.toJson(song));
        assertEquals(song.instruments(), loaded.instruments());
        assertTrue(loaded.instruments().get(bass).isSampled());
        assertThrows(IllegalArgumentException.class, () -> new SequencerSong.Instrument("Both", SynthVoice.SINE, null,
            60, 80, false, SequencerSong.Effects.NONE, SampledInstrument.PIANO));
    }

    /**
     * Exporting to a resource pack can place the instrument credits beside the song.
     */
    @Test
    public void creditsAreWrittenToResourcePacks(@TempDir Path root) throws IOException {
        Path credits = ResourcePackSoundExporter.writeInstrumentCredits(root, "mymod");
        assertEquals(root.resolve("assets/mymod/sounds").resolve(ResourcePackSoundExporter.CREDITS_FILE), credits);
        assertTrue(Files.readString(credits).contains("tonejs-instruments"));
    }

    private static double peak(float[] samples, int start, int length) {
        double peak = 0;
        for (int index = start; index < Math.min(samples.length, start + length); index++) {
            peak = Math.max(peak, Math.abs(samples[index]));
        }

        return peak;
    }
}
