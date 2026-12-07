package dev.railroadide.railroad.minecraft.music;

import java.util.Arrays;
import java.util.List;

/**
 * A recorded instrument that ships with Railroad. Each one has recordings every few semitones, and a note plays the
 * nearest recording pitched by the remaining distance so it keeps its natural tone across the keyboard. The samples
 * come from the tonejs-instruments collection under CC-BY 3.0; see {@code sounds/instruments/CREDITS.txt}.
 */
public enum SampledInstrument {
    /**
     * An acoustic grand piano.
     */
    PIANO("Piano", "piano", 0.3,
        "A1 C2 Ds2 Fs2 A2 C3 Ds3 Fs3 A3 C4 Ds4 Fs4 A4 C5 Ds5 Fs5 A5 C6 Ds6 Fs6 A6 C7 Ds7 Fs7 A7 C8 Ds1 Fs1 C1"),
    /**
     * A steel-string acoustic guitar.
     */
    ACOUSTIC_GUITAR("Acoustic Guitar", "guitar_acoustic", 0.15, "A2 C3 Ds3 Fs3 A3 C4 Ds4 Fs4 A4 C5 Fs2 Ds2"),
    /**
     * A clean electric guitar.
     */
    ELECTRIC_GUITAR("Electric Guitar", "guitar_electric", 0.15,
        "Cs2 E2 Fs2 A2 C3 Ds3 Fs3 A3 C4 Ds4 Fs4 A4 C5 Ds5 Fs5 A5 C6"),
    /**
     * A nylon-string classical guitar.
     */
    NYLON_GUITAR("Nylon Guitar", "guitar_nylon", 0.15,
        "B1 D2 E2 Fs2 Gs2 A2 B2 Cs3 D3 E3 Fs3 G3 A3 B3 Cs4 Ds4 E4 Fs4 Gs4 A4 B4 Cs5 D5 E5 Fs5 G5 Gs5 A5 As5"),
    /**
     * A fingered electric bass.
     */
    ELECTRIC_BASS("Electric Bass", "bass_electric", 0.1,
        "Cs1 E1 G1 As1 Cs2 E2 G2 As2 Cs3 E3 G3 As3 Cs4 E4 G4 As4 Cs5");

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
