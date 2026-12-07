package dev.railroadide.railroad.minecraft.music;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Renders a {@link SequencerSong} to mono samples. Custom sounds are loaded once and kept for later renders.
 */
public final class SongRenderer {
    /**
     * The sample rate used for playback and export.
     */
    public static final int SAMPLE_RATE = 44100;
    /**
     * The loudest level a mix may reach before it is scaled down.
     */
    public static final float PEAK_LIMIT = 0.98f;

    private static final double NOTE_GAIN = 0.35;
    private static final double SAMPLE_RELEASE_SECONDS = 0.04;

    private final Path baseDirectory;
    private final Map<Path, float[]> sounds = new HashMap<>();

    /**
     * Creates a renderer.
     *
     * @param baseDirectory the directory relative custom sound paths are resolved against, usually the song's folder
     */
    public SongRenderer(Path baseDirectory) {
        this.baseDirectory = baseDirectory;
    }

    /**
     * Renders the whole song, skipping muted instruments. The result is scaled down if it would clip.
     *
     * @param song the song
     * @return mono samples at {@value #SAMPLE_RATE} hertz
     * @throws IOException if a custom sound cannot be loaded
     */
    public float[] render(SequencerSong song) throws IOException {
        double secondsPerStep = song.secondsPerStep();
        float[] rendered = new float[(int) Math.ceil(song.lengthInSteps() * secondsPerStep * SAMPLE_RATE)];
        for (SequencerSong.Note note : song.notes()) {
            SequencerSong.Instrument instrument = song.instruments().get(note.instrument());
            if (instrument.muted() || instrument.volume() == 0)
                continue;

            float[] sound = renderNote(instrument, note.pitch(), note.length() * secondsPerStep);
            double gain = NOTE_GAIN * instrument.volume() / 100.0 * note.velocity() / 100.0;
            int start = (int) Math.round(note.step() * secondsPerStep * SAMPLE_RATE);
            if (start + sound.length > rendered.length) {
                rendered = Arrays.copyOf(rendered, start + sound.length);
            }

            for (int index = 0; index < sound.length; index++) {
                rendered[start + index] += (float) (sound[index] * gain);
            }
        }

        limit(rendered);
        return rendered;
    }

    /**
     * Renders one note at full level, used for previews.
     *
     * @param instrument the instrument
     * @param pitch the MIDI pitch
     * @param seconds how long the note is held
     * @return mono samples at {@value #SAMPLE_RATE} hertz
     * @throws IOException if the instrument's custom sound cannot be loaded
     */
    public float[] renderNote(SequencerSong.Instrument instrument, int pitch, double seconds) throws IOException {
        if (!instrument.isCustomSound())
            return instrument.voice().render(pitch, seconds, SAMPLE_RATE);

        float[] sound = sound(instrument.soundFile());
        double ratio = Math.pow(2, (pitch - instrument.rootPitch()) / 12.0);
        int held = (int) (seconds * SAMPLE_RATE);
        int release = (int) (SAMPLE_RELEASE_SECONDS * SAMPLE_RATE);
        int length = (int) Math.min(sound.length / ratio, held + release);
        float[] output = new float[Math.max(0, length)];
        for (int index = 0; index < output.length; index++) {
            double position = index * ratio;
            int base = (int) position;
            double fraction = position - base;
            float first = sound[Math.min(base, sound.length - 1)];
            float second = sound[Math.min(base + 1, sound.length - 1)];
            double fade = index < held ? 1 : 1 - (double) (index - held) / release;
            output[index] = (float) ((first + (second - first) * fraction) * fade);
        }

        return output;
    }

    /**
     * Resolves a custom sound path against the base directory.
     *
     * @param soundFile the path stored in the song
     * @return the absolute path
     */
    public Path resolve(String soundFile) {
        Path path = Path.of(soundFile);
        return path.isAbsolute() || baseDirectory == null ? path : baseDirectory.resolve(path).normalize();
    }

    /**
     * Forgets loaded sounds so that edited files are read again.
     */
    public void clearSounds() {
        sounds.clear();
    }

    /**
     * Scales samples down so the loudest one stays at {@value #PEAK_LIMIT}.
     *
     * @param samples the samples, changed in place
     */
    public static void limit(float[] samples) {
        float peak = 0;
        for (float sample : samples) {
            peak = Math.max(peak, Math.abs(sample));
        }

        if (peak <= PEAK_LIMIT)
            return;

        float scale = PEAK_LIMIT / peak;
        for (int index = 0; index < samples.length; index++) {
            samples[index] *= scale;
        }
    }

    private float[] sound(String soundFile) throws IOException {
        Path path = resolve(soundFile);
        float[] sound = sounds.get(path);
        if (sound == null) {
            sound = AudioSampleLoader.load(path, SAMPLE_RATE);
            sounds.put(path, sound);
        }

        return sound;
    }
}
