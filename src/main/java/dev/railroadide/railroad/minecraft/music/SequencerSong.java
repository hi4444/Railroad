package dev.railroadide.railroad.minecraft.music;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * A piano-roll song: notes with a start step, length and pitch, each played by one of the song's instruments. A step
 * is a sixteenth note. Instances are mutable and not thread-safe.
 */
public final class SequencerSong {
    /**
     * Steps in one beat.
     */
    public static final int STEPS_PER_BEAT = 4;
    /**
     * Ordering used when saving and rendering: by step, then pitch, then instrument.
     */
    public static final Comparator<Note> NOTE_ORDER = Comparator.comparingInt(Note::step)
        .thenComparingInt(Note::pitch).thenComparingInt(Note::instrument);

    private final List<Instrument> instruments = new ArrayList<>();
    private final List<Note> notes = new ArrayList<>();
    private String title = "";
    private double beatsPerMinute = 120;
    private int beatsPerBar = 4;

    /**
     * Creates an empty song with an electric piano instrument.
     */
    public SequencerSong() {
        instruments.add(Instrument.synth(SynthVoice.ELECTRIC_PIANO));
    }

    /**
     * Returns the instruments.
     *
     * @return an unmodifiable view of the instruments
     */
    public List<Instrument> instruments() {
        return Collections.unmodifiableList(instruments);
    }

    /**
     * Adds an instrument.
     *
     * @param instrument the instrument
     * @return the new instrument's index
     */
    public int addInstrument(Instrument instrument) {
        instruments.add(Objects.requireNonNull(instrument));
        return instruments.size() - 1;
    }

    /**
     * Replaces an instrument's settings, keeping its notes.
     *
     * @param index the instrument index
     * @param instrument the new settings
     */
    public void setInstrument(int index, Instrument instrument) {
        instruments.set(index, Objects.requireNonNull(instrument));
    }

    /**
     * Removes an instrument and its notes. The last remaining instrument cannot be removed.
     *
     * @param index the instrument index
     * @return whether the instrument was removed
     */
    public boolean removeInstrument(int index) {
        if (instruments.size() <= 1)
            return false;

        instruments.remove(index);
        notes.removeIf(note -> note.instrument() == index);
        notes.replaceAll(note -> note.instrument() > index ? note.withInstrument(note.instrument() - 1) : note);
        return true;
    }

    /**
     * Returns the notes in the order they were added; later notes are drawn on top.
     *
     * @return an unmodifiable view of the notes
     */
    public List<Note> notes() {
        return Collections.unmodifiableList(notes);
    }

    /**
     * Adds a note, replacing a note of the same instrument that starts on the same step and pitch.
     *
     * @param note the note
     */
    public void addNote(Note note) {
        checkInstrument(note);
        notes.removeIf(existing -> existing.step() == note.step() && existing.pitch() == note.pitch()
            && existing.instrument() == note.instrument());
        notes.add(note);
    }

    /**
     * Removes a note.
     *
     * @param note the note
     * @return whether the note was present
     */
    public boolean removeNote(Note note) {
        return notes.remove(note);
    }

    /**
     * Replaces a note in place, keeping its drawing order.
     *
     * @param oldNote the note to replace
     * @param newNote the replacement
     */
    public void replaceNote(Note oldNote, Note newNote) {
        checkInstrument(newNote);
        int index = notes.indexOf(oldNote);
        if (index < 0)
            throw new IllegalArgumentException("The note is not part of the song");

        notes.set(index, newNote);
    }

    /**
     * Finds the topmost note sounding at a step and pitch.
     *
     * @param step the step
     * @param pitch the MIDI pitch
     * @return the note, or null when none covers the cell
     */
    public Note noteAt(int step, int pitch) {
        for (int index = notes.size() - 1; index >= 0; index--) {
            Note note = notes.get(index);
            if (note.pitch() == pitch && step >= note.step() && step < note.end())
                return note;
        }

        return null;
    }

    /**
     * Returns the song length: the end of the last note.
     *
     * @return the length in steps, zero for an empty song
     */
    public int lengthInSteps() {
        return notes.stream().mapToInt(Note::end).max().orElse(0);
    }

    /**
     * Returns the duration of one step.
     *
     * @return the step length in seconds
     */
    public double secondsPerStep() {
        return 60.0 / beatsPerMinute / STEPS_PER_BEAT;
    }

    /**
     * Returns the song title.
     *
     * @return the title
     */
    public String title() {
        return title;
    }

    /**
     * Sets the song title.
     *
     * @param title the title
     */
    public void setTitle(String title) {
        this.title = Objects.requireNonNull(title);
    }

    /**
     * Returns the tempo.
     *
     * @return the tempo in beats per minute
     */
    public double beatsPerMinute() {
        return beatsPerMinute;
    }

    /**
     * Sets the tempo.
     *
     * @param beatsPerMinute the tempo, 20 to 400 beats per minute
     */
    public void setBeatsPerMinute(double beatsPerMinute) {
        this.beatsPerMinute = Math.clamp(beatsPerMinute, 20, 400);
    }

    /**
     * Returns the number of beats in a bar, used to draw bar lines.
     *
     * @return the beats per bar
     */
    public int beatsPerBar() {
        return beatsPerBar;
    }

    /**
     * Sets the number of beats in a bar.
     *
     * @param beatsPerBar the beats per bar, 1 to 16
     */
    public void setBeatsPerBar(int beatsPerBar) {
        this.beatsPerBar = Math.clamp(beatsPerBar, 1, 16);
    }

    private void checkInstrument(Note note) {
        if (note.instrument() >= instruments.size())
            throw new IllegalArgumentException("Unknown instrument " + note.instrument());
    }

    /**
     * One note.
     *
     * @param step the first step
     * @param length the number of steps the note is held, at least one
     * @param pitch the MIDI pitch, 0 to 127, 60 for middle C
     * @param instrument the instrument index
     * @param velocity the volume, 1 to 100
     */
    public record Note(int step, int length, int pitch, int instrument, int velocity) {
        /**
         * Validates the components.
         *
         * @param step the first step
         * @param length the number of steps
         * @param pitch the MIDI pitch
         * @param instrument the instrument index
         * @param velocity the volume
         */
        public Note {
            if (step < 0 || length < 1 || pitch < 0 || pitch > 127 || instrument < 0 || velocity < 1 || velocity > 100)
                throw new IllegalArgumentException("Invalid note: step " + step + ", length " + length + ", pitch "
                    + pitch + ", instrument " + instrument + ", velocity " + velocity);
        }

        /**
         * Returns the step after the note ends.
         *
         * @return the end step
         */
        public int end() {
            return step + length;
        }

        /**
         * Returns a copy played by another instrument.
         *
         * @param newInstrument the instrument index
         * @return the changed note
         */
        public Note withInstrument(int newInstrument) {
            return new Note(step, length, pitch, newInstrument, velocity);
        }
    }

    /**
     * An instrument: either a built-in synth voice or a custom sound file pitched across the keyboard.
     *
     * @param name the name shown for the instrument
     * @param voice the synth voice, or null for a custom sound
     * @param soundFile the custom sound file, relative to the song file when possible, or null for a synth voice
     * @param rootPitch the MIDI pitch at which the custom sound plays unchanged
     * @param volume the instrument volume, 0 to 100
     * @param muted whether the instrument is left out of playback and export
     */
    public record Instrument(
        String name,
        SynthVoice voice,
        String soundFile,
        int rootPitch,
        int volume,
        boolean muted
    ) {
        /**
         * Validates the components.
         *
         * @param name the name
         * @param voice the synth voice
         * @param soundFile the custom sound file
         * @param rootPitch the root pitch
         * @param volume the volume
         * @param muted whether the instrument is muted
         */
        public Instrument {
            Objects.requireNonNull(name, "name");
            if ((voice == null) == (soundFile == null))
                throw new IllegalArgumentException("An instrument needs either a synth voice or a sound file");

            rootPitch = Math.clamp(rootPitch, 0, 127);
            volume = Math.clamp(volume, 0, 100);
        }

        /**
         * Creates a full-volume instrument for a synth voice.
         *
         * @param voice the synth voice
         * @return the instrument
         */
        public static Instrument synth(SynthVoice voice) {
            return new Instrument(voice.displayName(), voice, null, 60, 80, false);
        }

        /**
         * Creates a full-volume instrument from a custom sound file.
         *
         * @param name the name shown for the instrument
         * @param soundFile the sound file path
         * @param rootPitch the MIDI pitch at which the sound plays unchanged
         * @return the instrument
         */
        public static Instrument sound(String name, String soundFile, int rootPitch) {
            return new Instrument(name, null, soundFile, rootPitch, 80, false);
        }

        /**
         * Tells whether the instrument plays a custom sound file.
         *
         * @return whether the instrument is a custom sound
         */
        public boolean isCustomSound() {
            return soundFile != null;
        }

        /**
         * Returns a copy with other settings.
         *
         * @param newName the name
         * @param newVolume the volume
         * @param newMuted whether the instrument is muted
         * @param newRootPitch the root pitch of a custom sound
         * @return the changed instrument
         */
        public Instrument withSettings(String newName, int newVolume, boolean newMuted, int newRootPitch) {
            return new Instrument(newName, voice, soundFile, newRootPitch, newVolume, newMuted);
        }
    }
}
