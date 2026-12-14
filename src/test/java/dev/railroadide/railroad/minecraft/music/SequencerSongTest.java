package dev.railroadide.railroad.minecraft.music;

import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the music sequence model and its file format.
 */
public class SequencerSongTest {
    /**
     * Builds a song with a synth and a custom sound instrument.
     *
     * @return the song
     */
    public static SequencerSong sampleSong() {
        var song = new SequencerSong();
        song.setTitle("Theme \"one\"");
        song.setBeatsPerMinute(140);
        song.setBeatsPerBar(3);
        int drums = song.addInstrument(SequencerSong.Instrument.synth(SynthVoice.KICK));
        int custom = song.addInstrument(SequencerSong.Instrument.sound("Harp", "sounds/harp.wav", 66));
        song.addNote(new SequencerSong.Note(0, 4, 60, 0, 100));
        song.addNote(new SequencerSong.Note(4, 2, 64, 0, 70));
        song.addNote(new SequencerSong.Note(0, 1, 36, drums, 90));
        song.addNote(new SequencerSong.Note(8, 8, 72, custom, 50));
        return song;
    }

    /**
     * Builds a song that only uses synth voices, so it renders without sound files.
     *
     * @return the song
     */
    public static SequencerSong sampleSongWithoutCustomSounds() {
        SequencerSong song = sampleSong();
        song.removeInstrument(2);
        return song;
    }

    /**
     * Songs survive saving and loading.
     */
    @Test
    public void formatRoundTrips() throws IOException {
        SequencerSong song = sampleSong();
        String json = SequencerSongFormat.toJson(song);
        SequencerSong loaded = SequencerSongFormat.parse(json);
        assertEquals(song.title(), loaded.title());
        assertEquals(140, loaded.beatsPerMinute());
        assertEquals(3, loaded.beatsPerBar());
        assertEquals(song.instruments(), loaded.instruments());
        assertEquals(song.notes().stream().sorted(SequencerSong.NOTE_ORDER).toList(), loaded.notes());
        assertEquals(json, SequencerSongFormat.toJson(loaded));
        assertTrue(json.contains("\n    [0, 1, 36, 1, 90],\n"), json);
    }

    /**
     * An empty file is a new song, and broken files are reported.
     */
    @Test
    public void emptyAndInvalidFiles() throws IOException {
        SequencerSong empty = SequencerSongFormat.parse("  ");
        assertEquals(1, empty.instruments().size());
        assertTrue(empty.notes().isEmpty());
        assertThrows(IOException.class, () -> SequencerSongFormat.parse("[1, 2]"));
        assertThrows(IOException.class, () -> SequencerSongFormat.parse("{\"notes\": [[0, 0, 60, 0]]}"));
        assertThrows(IOException.class, () -> SequencerSongFormat.parse("{\"notes\": [[0, 1, 60, 5]]}"));
        assertThrows(IOException.class, () -> SequencerSongFormat.parse("{\"format\": 99}"));
    }

    /**
     * Notes of different instruments stack on one cell, lookups can pick one instrument, and stacks are saved.
     */
    @Test
    public void notesOfDifferentInstrumentsStackOnOneCellAndSurviveSaving() throws IOException {
        var song = new SequencerSong();
        int second = song.addInstrument(SequencerSong.Instrument.synth(SynthVoice.ELECTRIC_PIANO));
        song.addNote(new SequencerSong.Note(0, 2, 60, 0, 100));
        song.addNote(new SequencerSong.Note(0, 2, 60, second, 80));
        song.addNote(new SequencerSong.Note(0, 4, 60, second, 90));

        assertEquals(2, song.notes().size());
        assertEquals(second, song.noteAt(1, 60).instrument());
        assertEquals(0, song.noteAt(1, 60, 0).instrument());
        assertEquals(4, song.noteAt(3, 60, second).length());
        assertNull(song.noteAt(3, 60, 0));
        assertEquals(2, SequencerSongFormat.parse(SequencerSongFormat.toJson(song)).notes().size());
    }

    /**
     * Notes on the same cell replace each other, lookups find sounding notes, and instruments can be removed.
     */
    @Test
    public void editingNotesAndInstruments() {
        SequencerSong song = sampleSong();
        song.addNote(new SequencerSong.Note(4, 6, 64, 0, 100));
        assertEquals(4, song.notes().size());
        assertEquals(6, song.noteAt(9, 64).length());
        assertNull(song.noteAt(10, 64));
        assertEquals(16, song.lengthInSteps());
        assertTrue(song.removeInstrument(1));
        assertEquals(3, song.notes().size());
        assertEquals(1, song.noteAt(8, 72).instrument());
        var single = new SequencerSong();
        assertFalse(single.removeInstrument(0));
        assertThrows(IllegalArgumentException.class, () -> single.addNote(new SequencerSong.Note(0, 1, 60, 3, 100)));
        assertEquals(60.0 / 140 / 4, sampleSong().secondsPerStep(), 1e-12);
    }

    /**
     * Only drum synth voices count as percussion; melodic voices and custom sounds keep their note lengths.
     */
    @Test
    public void percussionComesFromTheSynthVoice() {
        assertTrue(SequencerSong.Instrument.synth(SynthVoice.KICK).isPercussion());
        assertTrue(SequencerSong.Instrument.synth(SynthVoice.HI_HAT).isPercussion());
        assertFalse(SequencerSong.Instrument.synth(SynthVoice.ELECTRIC_PIANO).isPercussion());
        assertFalse(SequencerSong.Instrument.sound("Drum loop", "loop.ogg", 60).isPercussion());
    }

    /**
     * Loop sections repeat in the arrangement, map steps both ways and may not overlap.
     */
    @Test
    public void loopSectionsRepeat() {
        var song = new SequencerSong();
        song.addNote(new SequencerSong.Note(0, 1, 60, 0, 100));
        song.addNote(new SequencerSong.Note(15, 1, 60, 0, 100));
        assertTrue(song.addLoop(new SequencerSong.Loop(4, 8, 3)));
        assertFalse(song.addLoop(new SequencerSong.Loop(6, 10, 2)));
        assertEquals(16, song.lengthInSteps());
        assertEquals(16 + 2 * 4, song.playedLengthInSteps());
        assertEquals(3, song.arrangement().stream().filter(segment -> segment.start() == 4).count());
        assertEquals(5, song.playedStep(5));
        assertEquals(17, song.playedStep(9));
        assertEquals(5, song.songStep(9));
        assertEquals(5, song.songStep(13));
        assertEquals(9, song.songStep(17));
        SequencerSong.Loop loop = song.loops().getFirst();
        assertTrue(song.replaceLoop(loop, loop.withTimes(2)));
        assertEquals(16 + 4, song.playedLengthInSteps());
        assertTrue(song.addLoop(new SequencerSong.Loop(20, 24, 2)));
        assertEquals(24, song.lengthInSteps());
        assertThrows(IllegalArgumentException.class, () -> new SequencerSong.Loop(4, 4, 2));
        assertThrows(IllegalArgumentException.class,
            () -> new SequencerSong.Loop(0, 4, SequencerSong.Loop.MAXIMUM_TIMES + 1));
    }

    /**
     * Bends, effects and loops are saved, and files from the first format version still load.
     */
    @Test
    public void bendsEffectsAndLoopsAreSaved() throws IOException {
        SequencerSong song = sampleSong();
        song.addNote(new SequencerSong.Note(20, 2, 62, 0, 80, -3));
        song.setInstrument(0, song.instruments().getFirst().withEffects(new SequencerSong.Effects(30, 40, 70, 10)));
        song.addLoop(new SequencerSong.Loop(0, 8, 4));
        SequencerSong loaded = SequencerSongFormat.parse(SequencerSongFormat.toJson(song));
        assertEquals(new SequencerSong.Effects(30, 40, 70, 10), loaded.instruments().getFirst().effects());
        assertEquals(-3, loaded.noteAt(20, 62).bend());
        assertEquals(song.loops(), loaded.loops());
        SequencerSong old = SequencerSongFormat
            .parse("{\"format\": 1, \"instruments\": [{\"voice\": \"sine\"}], \"notes\": [[0, 4, 60, 0, 90]]}");
        assertEquals(0, old.notes().getFirst().bend());
        assertTrue(old.instruments().getFirst().effects().isNone());
        assertThrows(IllegalArgumentException.class,
            () -> new SequencerSong.Note(0, 1, 60, 0, 100, SequencerSong.Note.MAXIMUM_BEND + 1));
        assertEquals(SequencerSong.Note.MAXIMUM_BEND, new SequencerSong.Note(0, 1, 60, 0, 100).withBend(99).bend());
    }
}
