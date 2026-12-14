package dev.railroadide.railroad.minecraft.music;

import com.google.gson.JsonParser;
import dev.railroadide.railroad.minecraft.music.vorbis.OggVorbisDecoder;
import dev.railroadide.railroad.minecraft.music.vorbis.VorbisEncoder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.io.ByteArrayInputStream;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import com.google.gson.JsonObject;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers rendering songs, custom sounds and writing WAV, Ogg and resource pack output.
 */
public class SongExportTest {
    /**
     * A WAV file has a mono 16-bit header and clipped samples.
     */
    @Test
    public void wavHeaderIsMono16Bit() {
        byte[] wav = WavWriter.write(new float[]{0, 1, -2}, 22050);
        ByteBuffer buffer = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals("RIFF", new String(wav, 0, 4, StandardCharsets.US_ASCII));
        assertEquals(wav.length - 8, buffer.getInt(4));
        assertEquals(1, buffer.getShort(22));
        assertEquals(22050, buffer.getInt(24));
        assertEquals(16, buffer.getShort(34));
        assertEquals(6, buffer.getInt(40));
        assertEquals(32767, buffer.getShort(46));
        assertEquals(-32767, buffer.getShort(48));
    }

    /**
     * Notes land at their step, every synth voice renders, and loud mixes are limited.
     */
    @Test
    public void renderingPlacesNotesAndLimitsPeaks(@TempDir Path directory) throws IOException {
        var song = new SequencerSong();
        song.setBeatsPerMinute(150);
        song.addNote(new SequencerSong.Note(8, 4, 69, 0, 100));
        float[] rendered = new SongRenderer(directory).render(song);
        int start = (int) Math.round(8 * song.secondsPerStep() * SongRenderer.SAMPLE_RATE);
        for (int index = 0; index < start; index++) {
            assertEquals(0, rendered[index], "sample " + index);
        }

        assertTrue(peak(rendered, start, start + 2000) > 0.1);
        for (SynthVoice voice : SynthVoice.values()) {
            float[] note = voice.render(60, 0.25, SongRenderer.SAMPLE_RATE);
            assertTrue(peak(note, 0, note.length) > 0.05, voice.name());
            assertTrue(peak(note, 0, note.length) <= 1.01, voice.name());
        }

        for (int pitch = 40; pitch < 80; pitch++) {
            song.addNote(new SequencerSong.Note(0, 16, pitch, 0, 100));
        }

        float[] loud = new SongRenderer(directory).render(song);
        assertEquals(SongRenderer.PEAK_LIMIT, peak(loud, 0, loud.length), 1e-4);
    }

    /**
     * Custom sounds load from stereo WAV files, are mixed to mono and resampled, and follow the note pitch.
     */
    @Test
    public void customSoundsArePitchedFromTheirRoot(@TempDir Path directory) throws IOException {
        int sourceRate = 22050;
        ByteBuffer stereo = ByteBuffer.allocate(sourceRate * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int index = 0; index < sourceRate; index++) {
            short value = (short) (Math.sin(2 * Math.PI * 441 * index / sourceRate) * 16000);
            stereo.putShort(value).putShort((short) 0);
        }

        var format = new AudioFormat(sourceRate, 16, 2, true, false);
        try (var stream = new AudioInputStream(
            new ByteArrayInputStream(stereo.array()), format, sourceRate)) {
            AudioSystem.write(stream, AudioFileFormat.Type.WAVE,
                directory.resolve("tone.wav").toFile());
        }

        float[] loaded = AudioSampleLoader.load(directory.resolve("tone.wav"), SongRenderer.SAMPLE_RATE);
        assertEquals(SongRenderer.SAMPLE_RATE, loaded.length, 2);
        assertEquals(16000 / 32768.0 / 2, peak(loaded, 0, loaded.length), 0.01);

        var renderer = new SongRenderer(directory);
        var instrument = SequencerSong.Instrument.sound("Tone", "tone.wav", 60);
        assertEquals(441, frequency(renderer.renderNote(instrument, 60, 0.5)), 5);
        assertEquals(882, frequency(renderer.renderNote(instrument, 72, 0.5)), 10);
        assertThrows(IOException.class, () -> renderer.renderNote(
            SequencerSong.Instrument.sound("Missing", "missing.wav", 60), 60, 0.5));
    }

    /**
     * Exporting writes a playable Ogg file and merges the sound event into an existing sounds.json.
     */
    @Test
    public void resourcePackExportMergesSoundsJson(@TempDir Path directory) throws IOException {
        Path soundsJson = directory.resolve("assets/mymod/sounds.json");
        Files.createDirectories(soundsJson.getParent());
        Files.writeString(soundsJson, "{\"click\": {\"sounds\": [\"mymod:click\"]}}");
        float[] song = new SongRenderer(directory).render(SequencerSongTest.sampleSongWithoutCustomSounds());
        byte[] ogg = VorbisEncoder.encode(song, SongRenderer.SAMPLE_RATE, VorbisEncoder.DEFAULT_QUALITY);
        Path written = ResourcePackSoundExporter.export(directory, "mymod", "music/theme", ogg, "subtitles.theme");
        assertEquals(directory.resolve("assets/mymod/sounds/music/theme.ogg"), written);
        assertArrayEquals(ogg, Files.readAllBytes(written));
        assertEquals(song.length, OggVorbisDecoder.decode(Files.readAllBytes(written)).samples().length);

        JsonObject json = JsonParser.parseString(Files.readString(soundsJson)).getAsJsonObject();
        assertTrue(json.has("click"));
        JsonObject event = json.getAsJsonObject("music.theme");
        assertEquals("subtitles.theme", event.get("subtitle").getAsString());
        JsonObject sound = event.getAsJsonArray("sounds").get(0).getAsJsonObject();
        assertEquals("mymod:music/theme", sound.get("name").getAsString());
        assertTrue(sound.get("stream").getAsBoolean());
        assertThrows(IllegalArgumentException.class,
            () -> ResourcePackSoundExporter.export(directory, "My Mod", "theme", ogg, ""));
        assertThrows(IOException.class, () -> ResourcePackSoundExporter.mergeSoundEvent("[]", "a", "b", ""));
    }

    private static float peak(float[] samples, int from, int to) {
        float peak = 0;
        for (int index = from; index < Math.min(to, samples.length); index++) {
            peak = Math.max(peak, Math.abs(samples[index]));
        }

        return peak;
    }

    /**
     * A note held longer than its sound keeps sounding until it is released, instead of stopping when the sound ends.
     */
    @Test
    public void longNotesHoldPastTheEndOfTheirSound(@TempDir Path directory) throws IOException {
        int rate = SongRenderer.SAMPLE_RATE;
        float[] tone = new float[rate / 5];
        for (int index = 0; index < tone.length; index++) {
            tone[index] = (float) (0.5 * Math.sin(2 * Math.PI * 440 * index / rate));
        }

        Files.write(directory.resolve("short.wav"), WavWriter.write(tone, rate));
        var renderer = new SongRenderer(directory);
        float[] held = renderer.renderNote(SequencerSong.Instrument.sound("Short", "short.wav", 60), 60, 1.0);

        assertEquals(rate * 1.04, held.length, 2);
        assertTrue(peak(held, (int) (rate * 0.9), rate) > 0.4);
        assertEquals(440, frequency(Arrays.copyOfRange(held, rate / 2, rate)), 10);

        float[] sustained = SongRenderer.sustained(tone, rate);
        assertEquals(rate, sustained.length);
        assertArrayEquals(Arrays.copyOf(tone, rate / 10), Arrays.copyOf(sustained, rate / 10));
        assertSame(tone, SongRenderer.sustained(tone, tone.length));
        assertEquals(100, SongRenderer.sustained(new float[100], 1000).length);
    }

    private static double frequency(float[] samples) {
        int crossings = 0;
        int length = Math.min(samples.length, SongRenderer.SAMPLE_RATE / 4);
        for (int index = 1; index < length; index++) {
            if (samples[index - 1] < 0 && samples[index] >= 0) {
                crossings++;
            }
        }

        return crossings / ((double) length / SongRenderer.SAMPLE_RATE);
    }
}
