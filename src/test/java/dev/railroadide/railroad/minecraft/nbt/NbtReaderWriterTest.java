package dev.railroadide.railroad.minecraft.nbt;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class NbtReaderWriterTest {
    @Test
    public void everyTagTypeSurvivesBothByteOrders() throws NbtFormatException {
        var root = new NamedTag("Data", sample());
        for (NbtByteOrder order : NbtByteOrder.values()) {
            byte[] bytes = NbtWriter.write(root, order);
            assertEquals(root, NbtReader.read(bytes, order), order.name());
        }
    }

    @Test
    public void fileReadingDetectsEveryCompression() throws NbtFormatException {
        var root = new NamedTag("", sample());
        byte[] body = NbtWriter.write(root, NbtByteOrder.BIG_ENDIAN);
        for (NbtCompression compression : NbtCompression.values()) {
            NbtFile file = NbtFile.read(compression.compress(body));
            assertEquals(compression, file.compression());
            assertEquals(NbtByteOrder.BIG_ENDIAN, file.byteOrder());
            assertFalse(file.bedrockHeader());
            assertEquals(root, file.root());
        }
    }

    @Test
    public void fileReadingDetectsBedrockEncodings() throws NbtFormatException {
        var root = new NamedTag("", new NbtTag.CompoundTag(Map.of("LevelName", new NbtTag.StringTag("Welt"),
            "SpawnX", new NbtTag.IntTag(-128))));
        byte[] body = NbtWriter.write(root, NbtByteOrder.LITTLE_ENDIAN);

        NbtFile structure = NbtFile.read(body);
        assertEquals(NbtByteOrder.LITTLE_ENDIAN, structure.byteOrder());
        assertFalse(structure.bedrockHeader());
        assertEquals(root, structure.root());

        byte[] levelDat = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(10).putInt(body.length).put(body).array();
        NbtFile level = NbtFile.read(levelDat);
        assertTrue(level.bedrockHeader());
        assertEquals(root, level.root());
    }

    @Test
    public void javaStringsUseModifiedUtf8() throws NbtFormatException {
        String text = "null\u0000 accenté snowman☃ emoji🎵";
        var root = new NamedTag(text, new NbtTag.StringTag(text));
        byte[] bytes = NbtWriter.write(root, NbtByteOrder.BIG_ENDIAN);
        assertEquals(root, NbtReader.read(bytes, NbtByteOrder.BIG_ENDIAN));
        // The null character is two bytes and the emoji is two three-byte surrogates in modified UTF-8.
        assertEquals(text.length() + 1 + 1 + 2 + 2 * 2, ModifiedUtf8.encode(text).length);
    }

    @Test
    public void malformedDataFailsWithFormatException() {
        assertThrows(NbtFormatException.class, () -> NbtReader.read(new byte[0], NbtByteOrder.BIG_ENDIAN));
        assertThrows(NbtFormatException.class, () -> NbtReader.read(new byte[]{0}, NbtByteOrder.BIG_ENDIAN));
        assertThrows(NbtFormatException.class, () -> NbtReader.read(new byte[]{13, 0, 0}, NbtByteOrder.BIG_ENDIAN));
        byte[] hugeArray = {7, 0, 0, 0x7F, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF};

        assertThrows(NbtFormatException.class, () -> NbtReader.read(hugeArray, NbtByteOrder.BIG_ENDIAN));
        byte[] truncated = NbtWriter.write(new NamedTag("", sample()), NbtByteOrder.BIG_ENDIAN);
        byte[] cut = Arrays.copyOf(truncated, truncated.length / 2);
        assertThrows(NbtFormatException.class, () -> NbtReader.read(cut, NbtByteOrder.BIG_ENDIAN));
        assertThrows(NbtFormatException.class, () -> NbtFile.read(new byte[]{'h', 'i', '!'}));
    }

    @Test
    public void nestingBeyondTheLimitIsRejected() {
        NbtTag deep = new NbtTag.CompoundTag(Map.of());
        for (int depth = 0; depth < NbtReader.MAXIMUM_DEPTH + 1; depth++) {
            deep = NbtTag.ListTag.of(List.of(deep));
        }

        byte[] bytes = NbtWriter.write(new NamedTag("", deep), NbtByteOrder.BIG_ENDIAN);
        assertThrows(NbtFormatException.class, () -> NbtReader.read(bytes, NbtByteOrder.BIG_ENDIAN));
    }

    @Test
    public void listsRejectMixedElementTypes() {
        assertThrows(IllegalArgumentException.class, () -> new NbtTag.ListTag(NbtTagType.INT,
            List.of(new NbtTag.IntTag(1), new NbtTag.ByteTag((byte) 1))));
        assertThrows(IllegalArgumentException.class, () -> new NbtTag.ListTag(NbtTagType.END,
            List.of(new NbtTag.IntTag(1))));
    }

    public static NbtTag.CompoundTag sample() {
        Map<String, NbtTag> nested = new LinkedHashMap<>();
        nested.put("Name", new NbtTag.StringTag("Steve"));
        nested.put("Health", new NbtTag.FloatTag(20.0f));

        Map<String, NbtTag> entries = new LinkedHashMap<>();
        entries.put("byte", new NbtTag.ByteTag((byte) -5));
        entries.put("short", new NbtTag.ShortTag((short) 1234));
        entries.put("int", new NbtTag.IntTag(-70000));
        entries.put("long", new NbtTag.LongTag(1L << 40));
        entries.put("float", new NbtTag.FloatTag(1.5f));
        entries.put("double", new NbtTag.DoubleTag(-0.25));
        entries.put("bytes", new NbtTag.ByteArrayTag(new byte[]{1, 2, 3}));

        entries.put("text", new NbtTag.StringTag("hello \"world\""));
        entries.put("list", NbtTag.ListTag.of(List.of(new NbtTag.IntTag(1), new NbtTag.IntTag(2))));
        entries.put("empty list", NbtTag.ListTag.of(List.of()));
        entries.put("player", new NbtTag.CompoundTag(nested));
        entries.put("ints", new NbtTag.IntArrayTag(new int[]{7, -8}));

        entries.put("longs", new NbtTag.LongArrayTag(new long[]{Long.MIN_VALUE, Long.MAX_VALUE}));

        entries.put("compounds", NbtTag.ListTag.of(List.of(new NbtTag.CompoundTag(nested))));
        return new NbtTag.CompoundTag(entries);
    }
}
