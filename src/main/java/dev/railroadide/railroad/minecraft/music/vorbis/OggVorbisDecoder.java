package dev.railroadide.railroad.minecraft.music.vorbis;

import com.jcraft.jogg.Packet;
import com.jcraft.jogg.Page;
import com.jcraft.jogg.StreamState;
import com.jcraft.jogg.SyncState;
import com.jcraft.jorbis.Block;
import com.jcraft.jorbis.Comment;
import com.jcraft.jorbis.DspState;
import com.jcraft.jorbis.Info;

import java.io.IOException;
import java.util.Arrays;

/**
 * Decodes Ogg Vorbis files to mono samples with JOrbis, so custom sounds can come from existing Minecraft sound files.
 */
public final class OggVorbisDecoder {
    private OggVorbisDecoder() {
    }

    /**
     * Decodes a whole file, averaging all channels into one.
     *
     * @param data the file bytes
     * @return the decoded audio
     * @throws IOException if the data is not a readable Ogg Vorbis stream
     */
    public static DecodedAudio decode(byte[] data) throws IOException {
        var sync = new SyncState();
        var stream = new StreamState();
        var page = new Page();
        var packet = new Packet();
        var info = new Info();
        var comment = new Comment();
        sync.init();
        int offset = sync.buffer(data.length);
        System.arraycopy(data, 0, sync.data, offset, data.length);
        sync.wrote(data.length);
        if (sync.pageout(page) != 1)
            throw new IOException("Not an Ogg stream");

        stream.init(page.serialno());
        info.init();
        comment.init();
        if (stream.pagein(page) < 0 || stream.packetout(packet) != 1 || info.synthesis_headerin(comment, packet) < 0)
            throw new IOException("Not a Vorbis stream");

        int headers = 1;
        while (headers < 3) {
            int result = sync.pageout(page);
            if (result == 0)
                throw new IOException("The Vorbis headers are incomplete");

            if (result < 0)
                continue;

            stream.pagein(page);
            while (headers < 3) {
                result = stream.packetout(packet);
                if (result == 0)
                    break;

                if (result < 0 || info.synthesis_headerin(comment, packet) < 0)
                    throw new IOException("Corrupt Vorbis header");

                headers++;
            }
        }

        var dsp = new DspState();
        var block = new Block(dsp);
        dsp.synthesis_init(info);
        block.init(dsp);
        float[][][] pcm = new float[1][][];
        int[] indexes = new int[info.channels];
        float[] samples = new float[info.rate * 4];
        int count = 0;
        long lastGranule = -1;
        int startTrim = -1;
        boolean ended = false;
        while (!ended) {
            int result = sync.pageout(page);
            if (result == 0)
                break;

            if (result < 0)
                continue;

            stream.pagein(page);
            while (true) {
                result = stream.packetout(packet);
                if (result == 0)
                    break;

                if (result < 0)
                    continue;

                if (block.synthesis(packet) == 0) {
                    dsp.synthesis_blockin(block);
                }

                int available;
                while ((available = dsp.synthesis_pcmout(pcm, indexes)) > 0) {
                    if (count + available > samples.length) {
                        samples = Arrays.copyOf(samples, Math.max(samples.length * 2, count + available));
                    }

                    for (int index = 0; index < available; index++) {
                        float sum = 0;
                        for (int channel = 0; channel < info.channels; channel++) {
                            sum += pcm[0][channel][indexes[channel] + index];
                        }

                        samples[count++] = sum / info.channels;
                    }

                    dsp.synthesis_read(available);
                }
            }

            ended = page.eos() != 0;
            if (page.granulepos() >= 0) {
                lastGranule = page.granulepos();
                // Like vorbisfile, samples decoded beyond the first audio page's granule position are leading
                // padding; the last page's granule position instead trims the end.
                if (startTrim < 0 && !ended) {
                    startTrim = (int) Math.max(0, count - lastGranule);
                }
            }
        }

        int start = Math.max(0, startTrim);
        int end = count;
        if (lastGranule >= 0) {
            end = (int) Math.min(count, start + lastGranule);
        }

        return new DecodedAudio(Arrays.copyOfRange(samples, start, Math.max(start, end)), info.rate, info.channels);
    }

    /**
     * Decoded audio.
     *
     * @param samples the mono samples
     * @param sampleRate the sample rate in hertz
     * @param channels the number of channels in the source
     */
    public record DecodedAudio(float[] samples, int sampleRate, int channels) {
    }
}
