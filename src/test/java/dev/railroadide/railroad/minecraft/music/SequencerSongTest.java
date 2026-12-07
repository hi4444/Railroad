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
}
