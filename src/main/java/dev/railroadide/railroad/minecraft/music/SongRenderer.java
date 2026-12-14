package dev.railroadide.railroad.minecraft.music;

import dev.railroadide.railroad.AppResources;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Renders a {@link SequencerSong} to mono samples, playing loop sections as often as they repeat. Custom sounds are
 * loaded once and kept for later renders; a renderer may be used from several threads.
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
    private static final double LOOP_CROSSFADE_SECONDS = 0.06;
    private static final int MINIMUM_LOOP_SAMPLES = 256;
    private static final Map<String, float[]> RECORDINGS = new HashMap<>();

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
     * Renders the whole song as it is heard, repeating loop sections and skipping muted instruments. Each instrument
     * gets its own effects before the mix, and the result is scaled down if it would clip.
     *
     * @param song the song
     * @return mono samples at {@value #SAMPLE_RATE} hertz
     * @throws IOException if a custom sound cannot be loaded
     */
    public float[] render(SequencerSong song) throws IOException {
        double secondsPerStep = song.secondsPerStep();
        int length = (int) Math.ceil(song.playedLengthInSteps() * secondsPerStep * SAMPLE_RATE);
        float[][] buses = new float[song.instruments().size()][];
        for (SequencerSong.Segment segment : song.arrangement()) {
            for (SequencerSong.Note note : song.notes()) {
                if (note.step() < segment.start() || note.step() >= segment.end())
                    continue;

                SequencerSong.Instrument instrument = song.instruments().get(note.instrument());
                if (instrument.muted() || instrument.volume() == 0)
                    continue;

                float[] sound = renderNote(instrument, note.pitch(), note.bend(), note.length() * secondsPerStep);
                double gain = NOTE_GAIN * instrument.volume() / 100.0 * note.velocity() / 100.0;
                int playedStep = segment.playedStart() + note.step() - segment.start();
                int start = (int) Math.round(playedStep * secondsPerStep * SAMPLE_RATE);
                float[] bus = buses[note.instrument()] == null ? new float[length] : buses[note.instrument()];
                if (start + sound.length > bus.length) {
                    bus = Arrays.copyOf(bus, start + sound.length);
                }

                for (int index = 0; index < sound.length; index++) {
                    bus[start + index] += (float) (sound[index] * gain);
                }

                buses[note.instrument()] = bus;
            }
        }

        float[] mix = new float[length];
        for (int instrument = 0; instrument < buses.length; instrument++) {
            if (buses[instrument] == null)
                continue;

            float[] processed = AudioEffects.apply(buses[instrument], song.instruments().get(instrument).effects(),
                secondsPerStep, SAMPLE_RATE);
            if (processed.length > mix.length) {
                mix = Arrays.copyOf(mix, processed.length);
            }

            for (int index = 0; index < processed.length; index++) {
                mix[index] += processed[index];
            }
        }

        limit(mix);
        return mix;
    }

    /**
     * Renders one note at full level with its pitch gliding by a bend while it is held.
     *
     * @param instrument the instrument
     * @param pitch the MIDI pitch the note starts at
     * @param bend the semitones the pitch glides by over the held time
     * @param seconds how long the note is held
     * @return mono samples at {@value #SAMPLE_RATE} hertz
     * @throws IOException if the instrument's custom sound cannot be loaded
     */
    public float[] renderNote(SequencerSong.Instrument instrument, int pitch, int bend, double seconds)
        throws IOException {
        float[] sound = renderNote(instrument, pitch, seconds);
        return bend == 0 ? sound : bendPitch(sound, bend, (int) (seconds * SAMPLE_RATE));
    }

    /**
     * Glides samples in pitch by reading them faster or slower, reaching the full bend after the held time.
     *
     * @param samples the unbent samples
     * @param bend the bend in semitones
     * @param heldSamples the number of samples over which the pitch glides
     * @return the bent samples
     */
    public static float[] bendPitch(float[] samples, int bend, int heldSamples) {
        if (samples.length < 2)
            return samples;

        double slowest = Math.min(1, Math.pow(2, bend / 12.0));
        float[] output = new float[(int) Math.ceil(samples.length / slowest) + 1];
        double position = 0;
        int index = 0;
        while (index < output.length && position < samples.length - 1) {
            int base = (int) position;
            double fraction = position - base;
            output[index] = (float) (samples[base] + (samples[base + 1] - samples[base]) * fraction);
            double progress = heldSamples <= 0 ? 1 : Math.min(1, (double) index / heldSamples);
            position += Math.pow(2, bend * progress / 12.0);
            index++;
        }

        return Arrays.copyOf(output, index);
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
        if (instrument.isSampled()) {
            SampledInstrument sampled = instrument.sampled();
            int samplePitch = sampled.nearestSamplePitch(pitch);
            return pitched(recording(sampled.resourcePath(samplePitch)), pitch - samplePitch, seconds,
                sampled.releaseSeconds());
        }

        if (!instrument.isCustomSound())
            return instrument.voice().render(pitch, seconds, SAMPLE_RATE);

        return pitched(sound(instrument.soundFile()), pitch - instrument.rootPitch(), seconds,
            SAMPLE_RELEASE_SECONDS);
    }

    /**
     * Lengthens a recording so a held note keeps sounding after the recording runs out, by looping its later half
     * with a crossfade at every repeat so the joins are not heard.
     *
     * @param sound the recording
     * @param needed the number of samples wanted
     * @return the recording when it is already long enough or too short to loop, otherwise a longer copy
     */
    public static float[] sustained(float[] sound, int needed) {
        int loopStart = sound.length / 2;
        int loopEnd = sound.length - sound.length / 20;
        int loopLength = loopEnd - loopStart;
        if (sound.length >= needed || loopLength < MINIMUM_LOOP_SAMPLES)
            return sound;

        int fade = Math.min(loopLength / 2, (int) (LOOP_CROSSFADE_SECONDS * SAMPLE_RATE));
        float[] output = Arrays.copyOf(sound, needed + loopLength);
        int written = loopEnd;
        while (written < needed) {
            int overlap = written - fade;
            for (int index = 0; index < fade; index++) {
                double angle = (index + 0.5) / fade * Math.PI / 2;
                output[overlap + index] = (float) (output[overlap + index] * Math.cos(angle)
                    + sound[loopStart + index] * Math.sin(angle));
            }

            System.arraycopy(sound, loopStart + fade, output, written, loopLength - fade);
            written += loopLength - fade;
        }

        return Arrays.copyOf(output, needed);
    }

    private static float[] pitched(float[] recording, int semitones, double seconds, double releaseSeconds) {
        double ratio = Math.pow(2, semitones / 12.0);
        int held = (int) (seconds * SAMPLE_RATE);
        int release = Math.max(1, (int) (releaseSeconds * SAMPLE_RATE));
        float[] sound = sustained(recording, (int) Math.ceil((held + release) * ratio) + 2);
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
    public synchronized void clearSounds() {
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

    private static float[] recording(String resourcePath) throws IOException {
        synchronized (RECORDINGS) {
            float[] recording = RECORDINGS.get(resourcePath);
            if (recording == null) {
                try (InputStream stream = AppResources.getResourceAsStream(resourcePath)) {
                    if (stream == null)
                        throw new IOException("Missing instrument recording " + resourcePath);

                    recording = AudioSampleLoader.load(stream.readAllBytes(), resourcePath, SAMPLE_RATE);
                }

                RECORDINGS.put(resourcePath, recording);
            }

            return recording;
        }
    }

    private synchronized float[] sound(String soundFile) throws IOException {
        Path path = resolve(soundFile);
        float[] sound = sounds.get(path);
        if (sound == null) {
            sound = AudioSampleLoader.load(path, SAMPLE_RATE);
            sounds.put(path, sound);
        }

        return sound;
    }
}
