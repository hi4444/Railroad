package dev.railroadide.railroad.minecraft.music;

import java.util.Arrays;
import java.util.List;

/**
 * A recorded instrument that ships with Railroad. Each one has recordings every few semitones, and a note plays the
 * nearest recording pitched by the remaining distance so it keeps its natural tone across the keyboard. Every
 * recording is in the public domain (CC0), so no credit is needed; see {@code sounds/instruments/SOURCES.txt}.
 */
public enum SampledInstrument {
    /**
     * An acoustic grand piano.
     */
    PIANO("Piano", "piano", 0.3,
        "C1 E1 Gs1 C2 E2 Gs2 C3 E3 Gs3 C4 E4 Gs4 C5 E5 Gs5 C6 E6 Gs6 C7 E7 Gs7"),
    /**
     * An acoustic archtop guitar.
     */
    ACOUSTIC_GUITAR("Acoustic Guitar", "guitar_acoustic", 0.15,
        "Cs2 E2 Fs2 A2 C3 Ds3 Fs3 A3 C4 Ds4 Fs4 A4 C5 Ds5 Fs5 A5 C6"),
    /**
     * A clean electric guitar.
     */
    ELECTRIC_GUITAR("Electric Guitar", "guitar_electric", 0.15,
        "Cs2 E2 Fs2 A2 C3 Ds3 Fs3 A3 C4 Ds4 Fs4 A4 C5 Ds5 Fs5 A5 C6 D6"),
    /**
     * A nylon-string classical guitar.
     */
    NYLON_GUITAR("Nylon Guitar", "guitar_nylon", 0.15,
        "E2 A2 D3 E3 B3 E4 A4"),
    /**
     * A fingered electric bass.
     */
    ELECTRIC_BASS("Electric Bass", "bass_electric", 0.1,
        "Cs1 E1 Fs1 A1 C2 Ds2 Fs2 A2 C3 Ds3 Fs3 A3 C4 Ds4");

    private static final String NOTE_NAMES = "C Cs D Ds E F Fs G Gs A As B";

    private final String displayName;
    private final String folder;
    private final double releaseSeconds;
    private final int[] samplePitches;

    SampledInstrument(String displayName, String folder, double releaseSeconds, String sampleNames) {
        this.displayName = displayName;
        this.folder = folder;
        this.releaseSeconds = releaseSeconds;
        this.samplePitches = Arrays.stream(sampleNames.split(" ")).mapToInt(SampledInstrument::pitchOf).sorted()
            .toArray();
    }

    /**
     * Returns the name shown in menus.
     *
     * @return the display name
     */
    public String displayName() {
        return displayName;
    }

    /**
     * Returns how long a note takes to fade out after it is let go.
     *
     * @return the release time in seconds
     */
    public double releaseSeconds() {
        return releaseSeconds;
    }

    /**
     * Returns the pitches that have their own recording, lowest first.
     *
     * @return a copy of the recorded MIDI pitches
     */
    public int[] samplePitches() {
        return samplePitches.clone();
    }

    /**
     * Finds the recording closest to a pitch, preferring the lower one on a tie because pitching up keeps the attack
     * crisper than pitching down.
     *
     * @param pitch the MIDI pitch to play
     * @return the MIDI pitch of the recording to use
     */
    public int nearestSamplePitch(int pitch) {
        int nearest = samplePitches[0];
        for (int samplePitch : samplePitches) {
            if (Math.abs(samplePitch - pitch) < Math.abs(nearest - pitch)) {
                nearest = samplePitch;
            }
        }

        return nearest;
    }

    /**
     * Returns the resource path of the recording made at a pitch, relative to Railroad's assets folder.
     *
     * @param samplePitch a pitch from {@link #samplePitches()}
     * @return the resource path
     */
    public String resourcePath(int samplePitch) {
        return "sounds/instruments/" + folder + "/" + NOTE_NAMES.split(" ")[Math.floorMod(samplePitch, 12)]
            + (Math.floorDiv(samplePitch, 12) - 1) + ".ogg";
    }

    private static int pitchOf(String sampleName) {
        String note = sampleName.substring(0, sampleName.length() - 1);
        int octave = sampleName.charAt(sampleName.length() - 1) - '0';
        return (octave + 1) * 12 + List.of(NOTE_NAMES.split(" ")).indexOf(note);
    }
}
