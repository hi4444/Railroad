package dev.railroadide.railroad.minecraft.music;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;
import java.util.ArrayList;
import java.util.List;

/**
 * Plays mono samples through the chosen audio output on a background thread.
 */
public final class AudioPreviewPlayer implements AutoCloseable {
    private static final int CHUNK = 2048;
    private static final AudioFormat FORMAT = new AudioFormat(SongRenderer.SAMPLE_RATE, 16, 1, true, false);
    private static volatile String outputDeviceName;

    private final Object lock = new Object();
    private volatile SourceDataLine line;
    private Thread thread;
    private volatile int startSample;
    private volatile boolean playing;

    /**
     * Lists the audio outputs that can play the preview, in the order the system reports them.
     *
     * @return the outputs that accept mono 16-bit audio
     */
    public static List<Mixer.Info> outputDevices() {
        var lineInfo = new DataLine.Info(SourceDataLine.class, FORMAT);
        List<Mixer.Info> devices = new ArrayList<>();
        for (Mixer.Info info : AudioSystem.getMixerInfo()) {
            if (AudioSystem.getMixer(info).isLineSupported(lineInfo)) {
                devices.add(info);
            }
        }

        return devices;
    }

    /**
     * Returns the name of the chosen audio output.
     *
     * @return the output name, or {@code null} for the system default
     */
    public static String getOutputDeviceName() {
        return outputDeviceName;
    }

    /**
     * Chooses the audio output used by every preview player from now on.
     *
     * @param name an output name from {@link #outputDevices()}, or {@code null} for the system default
     */
    public static void setOutputDeviceName(String name) {
        outputDeviceName = name;
    }

    /**
     * Starts playing, stopping anything already playing.
     *
     * @param samples mono samples at {@link SongRenderer#SAMPLE_RATE}
     * @param fromSample the first sample to play
     * @param onFinished run on the playback thread when the samples ran out, not when stopped
     * @throws LineUnavailableException if no audio output is available
     */
    public void play(float[] samples, int fromSample, Runnable onFinished) throws LineUnavailableException {
        stop();
        SourceDataLine output = openLine();
        output.start();
        synchronized (lock) {
            line = output;
            startSample = Math.clamp(fromSample, 0, samples.length);
            playing = true;
            thread = Thread.ofVirtual().name("music-preview").start(() -> stream(output, samples, onFinished));
        }
    }

    /**
     * Plays a short sound, such as a note preview, without a completion callback.
     *
     * @param samples mono samples at {@link SongRenderer#SAMPLE_RATE}
     */
    public void preview(float[] samples) {
        try {
            play(samples, 0, () -> {
            });
        } catch (LineUnavailableException _) {
            // Previews are optional; without an audio device the editor stays silent.
        }
    }

    /**
     * Stops playback.
     */
    public void stop() {
        SourceDataLine output;
        Thread worker;
        synchronized (lock) {
            playing = false;
            output = line;
            worker = thread;
            line = null;
            thread = null;
        }

        if (output != null) {
            output.stop();
            output.flush();
            output.close();
        }

        if (worker != null) {
            worker.interrupt();
        }
    }

    /**
     * Tells whether audio is playing.
     *
     * @return whether playback is running
     */
    public boolean isPlaying() {
        return playing;
    }

    /**
     * Returns the sample being heard now.
     *
     * @return the current sample position
     */
    public int position() {
        SourceDataLine output = line;
        return output == null ? startSample : startSample + (int) output.getLongFramePosition();
    }

    @Override
    public void close() {
        stop();
    }

    private static SourceDataLine openLine() throws LineUnavailableException {
        String name = outputDeviceName;
        if (name != null) {
            for (Mixer.Info info : outputDevices()) {
                if (info.getName().equals(name)) {
                    try {
                        return open(AudioSystem.getSourceDataLine(FORMAT, info));
                    } catch (LineUnavailableException | IllegalArgumentException _) {
                        break;
                    }
                }
            }
        }

        return open(AudioSystem.getSourceDataLine(FORMAT));
    }

    private static SourceDataLine open(SourceDataLine output) throws LineUnavailableException {
        output.open(FORMAT, SongRenderer.SAMPLE_RATE / 5 * 2);
        return output;
    }

    private void stream(SourceDataLine output, float[] samples, Runnable onFinished) {
        byte[] bytes = new byte[CHUNK * 2];
        int position = startSample;
        while (playing && line == output && position < samples.length) {
            int count = Math.min(CHUNK, samples.length - position);
            for (int index = 0; index < count; index++) {
                int value = Math.round(Math.clamp(samples[position + index], -1f, 1f) * 32767);
                bytes[index * 2] = (byte) value;
                bytes[index * 2 + 1] = (byte) (value >> 8);
            }

            output.write(bytes, 0, count * 2);
            position += count;
        }

        if (playing && line == output) {
            output.drain();
            playing = false;
            onFinished.run();
        }
    }
}
