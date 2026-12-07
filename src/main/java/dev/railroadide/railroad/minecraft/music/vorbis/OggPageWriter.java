package dev.railroadide.railroad.minecraft.music.vorbis;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Splits packets of one logical bitstream into Ogg pages.
 */
public final class OggPageWriter {
    /**
     * Pages are flushed once their body reaches this many bytes.
     */
    public static final int TARGET_PAGE_SIZE = 4096;

    private static final int[] CRC_TABLE = createCrcTable();

    private final OutputStream output;
    private final int serialNumber;
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();
    private final byte[] lacing = new byte[255];
    private int segmentCount;
    private int sequenceNumber;
    private long pageGranule = -1;
    private boolean pageStartsContinued;
    private boolean firstPage = true;

    /**
     * Creates a writer.
     *
     * @param output where pages are written
     * @param serialNumber the bitstream serial number
     */
    public OggPageWriter(OutputStream output, int serialNumber) {
        this.output = output;
        this.serialNumber = serialNumber;
    }

    /**
     * Computes the Ogg checksum of some bytes.
     *
     * @param data the bytes
     * @return the checksum
     */
    public static int crc(byte[] data) {
        int crc = 0;
        for (byte value : data) {
            crc = (crc << 8) ^ CRC_TABLE[((crc >>> 24) ^ value) & 0xFF];
        }

        return crc;
    }

    /**
     * Adds a packet.
     *
     * @param packet the packet bytes
     * @param granulePosition the granule position once this packet is decoded
     * @param flush whether to end the page after this packet
     * @param endOfStream whether this is the last packet of the stream
     * @throws IOException if writing fails
     */
    public void writePacket(byte[] packet, long granulePosition, boolean flush, boolean endOfStream)
        throws IOException {
        int offset = 0;
        boolean finished = false;
        while (!finished) {
            if (segmentCount == lacing.length) {
                writePage(false, offset > 0);
            }

            int segment = Math.min(255, packet.length - offset);
            lacing[segmentCount++] = (byte) segment;
            body.write(packet, offset, segment);
            offset += segment;
            if (segment < 255) {
                finished = true;
                pageGranule = granulePosition;
            }
        }

        if (endOfStream) {
            writePage(true, false);
        } else if (flush || body.size() >= TARGET_PAGE_SIZE) {
            writePage(false, false);
        }
    }

    private void writePage(boolean endOfStream, boolean nextContinues) throws IOException {
        var page = new ByteArrayOutputStream(27 + segmentCount + body.size());
        page.writeBytes(new byte[]{'O', 'g', 'g', 'S', 0});

        int flags = (pageStartsContinued ? 1 : 0) | (firstPage ? 2 : 0) | (endOfStream ? 4 : 0);
        page.write(flags);
        writeLittleEndian(page, pageGranule, 8);
        writeLittleEndian(page, serialNumber, 4);
        writeLittleEndian(page, sequenceNumber++, 4);
        writeLittleEndian(page, 0, 4);
        page.write(segmentCount);
        page.write(lacing, 0, segmentCount);
        body.writeTo(page);
        byte[] bytes = page.toByteArray();
        int checksum = crc(bytes);
        for (int index = 0; index < 4; index++) {
            bytes[22 + index] = (byte) (checksum >>> (8 * index));
        }

        output.write(bytes);
        body.reset();
        segmentCount = 0;
        pageGranule = -1;
        firstPage = false;
        pageStartsContinued = nextContinues;
    }

    private static void writeLittleEndian(ByteArrayOutputStream stream, long value, int bytes) {
        for (int index = 0; index < bytes; index++) {
            stream.write((int) (value >>> (8 * index)));
        }
    }

    private static int[] createCrcTable() {
        int[] table = new int[256];
        for (int index = 0; index < 256; index++) {
            int value = index << 24;
            for (int bit = 0; bit < 8; bit++) {
                value = (value & 0x80000000) != 0 ? (value << 1) ^ 0x04C11DB7 : value << 1;
            }

            table[index] = value;
        }

        return table;
    }
}
