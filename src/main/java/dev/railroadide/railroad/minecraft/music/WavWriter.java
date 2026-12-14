package dev.railroadide.railroad.minecraft.music;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Writes mono 16-bit PCM WAV files.
 */
public final class WavWriter {
    private WavWriter() {
    }

    /**
     * Encodes samples as a WAV file.
     *
     * @param samples mono samples between -1 and 1; values outside are clipped
     * @param sampleRate the sample rate in hertz
     * @return the file bytes
     */
    public static byte[] write(float[] samples, int sampleRate) {
        int dataLength = samples.length * 2;
        ByteBuffer buffer = ByteBuffer.allocate(44 + dataLength).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put(new byte[]{'R', 'I', 'F', 'F'}).putInt(36 + dataLength).put(new byte[]{'W', 'A', 'V', 'E'});

        buffer.put(new byte[]{'f', 'm', 't', ' '}).putInt(16).putShort((short) 1).putShort((short) 1);
        buffer.putInt(sampleRate).putInt(sampleRate * 2).putShort((short) 2).putShort((short) 16);
        buffer.put(new byte[]{'d', 'a', 't', 'a'}).putInt(dataLength);
        for (float sample : samples) {
            buffer.putShort((short) Math.round(Math.clamp(sample, -1f, 1f) * 32767));
        }

        return buffer.array();
    }
}
