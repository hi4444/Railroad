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
    private final List<Loop> loops = new ArrayList<>();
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
     * Finds the topmost note of one instrument sounding at a step and pitch, ignoring notes of other instruments
     * stacked on the same cell.
     *
     * @param step the step
     * @param pitch the MIDI pitch
     * @param instrument the instrument index
     * @return the note, or null when no note of that instrument covers the cell
     */
    public Note noteAt(int step, int pitch, int instrument) {
        for (int index = notes.size() - 1; index >= 0; index--) {
            Note note = notes.get(index);
            if (note.instrument() == instrument && note.pitch() == pitch && step >= note.step() && step < note.end())
                return note;
        }

        return null;
    }

    /**
     * Returns the song length: the end of the last note or loop section.
     *
     * @return the length in steps, zero for an empty song
     */
    public int lengthInSteps() {
        int notesEnd = notes.stream().mapToInt(Note::end).max().orElse(0);
        return Math.max(notesEnd, loops.stream().mapToInt(Loop::end).max().orElse(0));
    }

    /**
     * Returns the loop sections, ordered by start.
     *
     * @return an unmodifiable view of the loop sections
     */
    public List<Loop> loops() {
        return Collections.unmodifiableList(loops);
    }

    /**
     * Adds a loop section unless it overlaps another one.
     *
     * @param loop the loop section
     * @return whether the section was added
     */
    public boolean addLoop(Loop loop) {
        Objects.requireNonNull(loop);
        if (loops.stream().anyMatch(existing -> existing.overlaps(loop)))
            return false;

        loops.add(loop);
        loops.sort(Comparator.comparingInt(Loop::start));
        return true;
    }

    /**
     * Replaces a loop section, for example to change how often it plays.
     *
     * @param oldLoop the section to replace
     * @param newLoop the replacement
     * @return whether the section was replaced; false when it is missing or the replacement overlaps another section
     */
    public boolean replaceLoop(Loop oldLoop, Loop newLoop) {
        Objects.requireNonNull(newLoop);
        int index = loops.indexOf(oldLoop);
        if (index < 0 || loops.stream().anyMatch(existing -> !existing.equals(oldLoop) && existing.overlaps(newLoop)))
            return false;

        loops.set(index, newLoop);
        loops.sort(Comparator.comparingInt(Loop::start));
        return true;
    }

    /**
     * Removes a loop section.
     *
     * @param loop the loop section
     * @return whether the section was present
     */
    public boolean removeLoop(Loop loop) {
        return loops.remove(loop);
    }

    /**
     * Finds the loop section that covers a step.
     *
     * @param step the step
     * @return the section, or null when the step is outside every section
     */
    public Loop loopAt(int step) {
        for (Loop loop : loops) {
            if (step >= loop.start() && step < loop.end())
                return loop;
        }

        return null;
    }

    /**
     * Lays the song out as it is heard, with every loop section repeated.
     *
     * @return the parts of the song in playing order
     */
    public List<Segment> arrangement() {
        List<Segment> segments = new ArrayList<>();
        int cursor = 0;
        int played = 0;
        for (Loop loop : loops) {
            if (loop.start() > cursor) {
                segments.add(new Segment(cursor, loop.start(), played));
                played += loop.start() - cursor;
            }

            for (int pass = 0; pass < loop.times(); pass++) {
                segments.add(new Segment(loop.start(), loop.end(), played));
                played += loop.length();
            }

            cursor = loop.end();
        }

        int end = lengthInSteps();
        if (end > cursor) {
            segments.add(new Segment(cursor, end, played));
        }

        return segments;
    }

    /**
     * Returns how long the song plays, counting every repeat of its loop sections.
     *
     * @return the played length in steps
     */
    public int playedLengthInSteps() {
        List<Segment> segments = arrangement();
        return segments.isEmpty() ? 0 : segments.getLast().playedEnd();
    }

    /**
     * Converts a step of the song to the moment it is first heard.
     *
     * @param step the step in the song
     * @return the played step
     */
    public int playedStep(int step) {
        for (Segment segment : arrangement()) {
            if (step >= segment.start() && step < segment.end())
                return segment.playedStart() + step - segment.start();
        }

        return playedLengthInSteps() + Math.max(0, step - lengthInSteps());
    }

    /**
     * Converts a played moment back to the step of the song being heard.
     *
     * @param playedStep the played step
     * @return the step in the song
     */
    public int songStep(int playedStep) {
        for (Segment segment : arrangement()) {
            if (playedStep >= segment.playedStart() && playedStep < segment.playedEnd())
                return segment.start() + playedStep - segment.playedStart();
        }

        return lengthInSteps() + Math.max(0, playedStep - playedLengthInSteps());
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
     * @param bend the semitones the pitch glides by while the note is held, {@value #MAXIMUM_BEND} at most either way
     */
    public record Note(int step, int length, int pitch, int instrument, int velocity, int bend) {
        /**
         * The largest bend in semitones, up or down.
         */
        public static final int MAXIMUM_BEND = 24;

        /**
         * Validates the components.
         *
         * @param step the first step
         * @param length the number of steps
         * @param pitch the MIDI pitch
         * @param instrument the instrument index
         * @param velocity the volume
         * @param bend the bend in semitones
         */
        public Note {
            if (step < 0 || length < 1 || pitch < 0 || pitch > 127 || instrument < 0 || velocity < 1 || velocity > 100
                || Math.abs(bend) > MAXIMUM_BEND)
                throw new IllegalArgumentException("Invalid note: step " + step + ", length " + length + ", pitch "
                    + pitch + ", instrument " + instrument + ", velocity " + velocity + ", bend " + bend);
        }

        /**
         * Creates a note without a bend.
         *
         * @param step the first step
         * @param length the number of steps
         * @param pitch the MIDI pitch
         * @param instrument the instrument index
         * @param velocity the volume
         */
        public Note(int step, int length, int pitch, int instrument, int velocity) {
            this(step, length, pitch, instrument, velocity, 0);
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
            return new Note(step, length, pitch, newInstrument, velocity, bend);
        }

        /**
         * Returns a copy held for another number of steps.
         *
         * @param newLength the length in steps
         * @return the changed note
         */
        public Note withLength(int newLength) {
            return new Note(step, newLength, pitch, instrument, velocity, bend);
        }

        /**
         * Returns a copy moved in time and pitch.
         *
         * @param steps the steps to move by
         * @param semitones the semitones to move by
         * @return the moved note
         */
        public Note shifted(int steps, int semitones) {
            return new Note(step + steps, length, pitch + semitones, instrument, velocity, bend);
        }

        /**
         * Returns a copy with another bend, limited to {@value #MAXIMUM_BEND} semitones either way.
         *
         * @param newBend the bend in semitones
         * @return the changed note
         */
        public Note withBend(int newBend) {
            return new Note(step, length, pitch, instrument, velocity,
                Math.clamp(newBend, -MAXIMUM_BEND, MAXIMUM_BEND));
        }

        /**
         * Returns a copy with another volume, limited to 1 to 100.
         *
         * @param newVelocity the volume
         * @return the changed note
         */
        public Note withVelocity(int newVelocity) {
            return new Note(step, length, pitch, instrument, Math.clamp(newVelocity, 1, 100), bend);
        }
    }

    /**
     * An instrument: a built-in synth voice, a recorded instrument that ships with Railroad, or a custom sound file
     * pitched across the keyboard. Exactly one of the three sources is set.
     *
     * @param name the name shown for the instrument
     * @param voice the synth voice, or null for another source
     * @param soundFile the custom sound file, relative to the song file when possible, or null for another source
     * @param rootPitch the MIDI pitch at which the custom sound plays unchanged
     * @param volume the instrument volume, 0 to 100
     * @param muted whether the instrument is left out of playback and export
     * @param effects the effects applied to everything the instrument plays
     * @param sampled the recorded instrument, or null for another source
     */
    public record Instrument(
        String name,
        SynthVoice voice,
        String soundFile,
        int rootPitch,
        int volume,
        boolean muted,
        Effects effects,
        SampledInstrument sampled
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
         * @param effects the effects
         * @param sampled the recorded instrument
         */
        public Instrument {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(effects, "effects");
            int sources = (voice == null ? 0 : 1) + (soundFile == null ? 0 : 1) + (sampled == null ? 0 : 1);
            if (sources != 1)
                throw new IllegalArgumentException(
                    "An instrument needs exactly one of a synth voice, a recorded instrument or a sound file");

            rootPitch = Math.clamp(rootPitch, 0, 127);
            volume = Math.clamp(volume, 0, 100);
        }

        /**
         * Creates an instrument without effects.
         *
         * @param name the name
         * @param voice the synth voice, or null for a custom sound
         * @param soundFile the custom sound file, or null for a synth voice
         * @param rootPitch the root pitch
         * @param volume the volume
         * @param muted whether the instrument is muted
         */
        public Instrument(String name, SynthVoice voice, String soundFile, int rootPitch, int volume, boolean muted) {
            this(name, voice, soundFile, rootPitch, volume, muted, Effects.NONE, null);
        }

        /**
         * Creates a synth or custom sound instrument with effects.
         *
         * @param name the name
         * @param voice the synth voice, or null for a custom sound
         * @param soundFile the custom sound file, or null for a synth voice
         * @param rootPitch the root pitch
         * @param volume the volume
         * @param muted whether the instrument is muted
         * @param effects the effects
         */
        public Instrument(
            String name,
            SynthVoice voice,
            String soundFile,
            int rootPitch,
            int volume,
            boolean muted,
            Effects effects
        ) {
            this(name, voice, soundFile, rootPitch, volume, muted, effects, null);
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
         * Creates a full-volume instrument that plays a recorded instrument.
         *
         * @param sampled the recorded instrument
         * @return the instrument
         */
        public static Instrument sampled(SampledInstrument sampled) {
            return new Instrument(sampled.displayName(), null, null, 60, 80, false, Effects.NONE, sampled);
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
         * Tells whether the instrument plays a recorded instrument that ships with Railroad.
         *
         * @return whether the instrument is sampled
         */
        public boolean isSampled() {
            return sampled != null;
        }

        /**
         * Tells whether the instrument is a drum that plays its whole hit whatever the note length.
         *
         * @return whether the instrument uses a percussion synth voice
         */
        public boolean isPercussion() {
            return voice != null && voice.isPercussion();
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
            return new Instrument(newName, voice, soundFile, newRootPitch, newVolume, newMuted, effects, sampled);
        }

        /**
         * Returns a copy with other effects.
         *
         * @param newEffects the effects
         * @return the changed instrument
         */
        public Instrument withEffects(Effects newEffects) {
            return new Instrument(name, voice, soundFile, rootPitch, volume, muted, newEffects, sampled);
        }
    }

    /**
     * Effects applied to one instrument. Every amount runs from 0 to 100.
     *
     * @param echo how loud the tempo-synced echoes are
     * @param reverb how much room sound is added
     * @param brightness how much treble is kept; 100 leaves the sound unfiltered
     * @param drive how hard the sound is overdriven
     */
    public record Effects(int echo, int reverb, int brightness, int drive) {
        /**
         * No effects.
         */
        public static final Effects NONE = new Effects(0, 0, 100, 0);

        /**
         * Limits every amount to 0 to 100.
         *
         * @param echo the echo amount
         * @param reverb the reverb amount
         * @param brightness the brightness
         * @param drive the drive amount
         */
        public Effects {
            echo = Math.clamp(echo, 0, 100);
            reverb = Math.clamp(reverb, 0, 100);
            brightness = Math.clamp(brightness, 0, 100);
            drive = Math.clamp(drive, 0, 100);
        }

        /**
         * Tells whether these settings leave the sound unchanged.
         *
         * @return whether no effect is active
         */
        public boolean isNone() {
            return equals(NONE);
        }
    }

    /**
     * A section of the song that plays several times in a row before the song continues.
     *
     * @param start the first step of the section
     * @param end the step after the section
     * @param times how many times the section plays, {@value #MAXIMUM_TIMES} at most
     */
    public record Loop(int start, int end, int times) {
        /**
         * The most times a section may play.
         */
        public static final int MAXIMUM_TIMES = 64;

        /**
         * Validates the components.
         *
         * @param start the first step
         * @param end the step after the section
         * @param times how many times the section plays
         */
        public Loop {
            if (start < 0 || end <= start || times < 1 || times > MAXIMUM_TIMES)
                throw new IllegalArgumentException(
                    "Invalid loop: start " + start + ", end " + end + ", times " + times);
        }

        /**
         * Returns the length of one pass.
         *
         * @return the length in steps
         */
        public int length() {
            return end - start;
        }

        /**
         * Tells whether two sections share a step.
         *
         * @param other the other section
         * @return whether the sections overlap
         */
        public boolean overlaps(Loop other) {
            return start < other.end && other.start < end;
        }

        /**
         * Returns a copy that plays another number of times.
         *
         * @param newTimes how many times the section plays
         * @return the changed section
         */
        public Loop withTimes(int newTimes) {
            return new Loop(start, end, Math.clamp(newTimes, 1, MAXIMUM_TIMES));
        }
    }

    /**
     * One part of the song as it is heard: steps {@code start} to {@code end} played from {@code playedStart}.
     *
     * @param start the first step of the song in this part
     * @param end the step after the part
     * @param playedStart the played step the part begins at
     */
    public record Segment(int start, int end, int playedStart) {
        /**
         * Returns the played step after the part.
         *
         * @return the played end
         */
        public int playedEnd() {
            return playedStart + end - start;
        }
    }
}
