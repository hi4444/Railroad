package dev.railroadide.railroad.minecraft.nbt;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class NbtReaderWriterTest {
    @Test
    public void everyTagTypeSurvivesARoundTrip() throws NbtFormatException {
        var root = new NamedTag("Data", sample());
        assertEquals(root, NbtReader.read(NbtWriter.write(root)));
    }

    @Test
    public void fileReadingDetectsEveryCompression() throws NbtFormatException {
        var root = new NamedTag("", sample());
        byte[] body = NbtWriter.write(root);
        for (NbtCompression compression : NbtCompression.values()) {
            NbtFile file = NbtFile.read(compression.compress(body));
            assertEquals(compression, file.compression());
            assertEquals(root, file.root());
        }
    }

    @Test
    public void javaStringsUseModifiedUtf8() throws NbtFormatException {
        String text = "null\u0000 accenté snowman☃ emoji🎵";
        var root = new NamedTag(text, new NbtTag.StringTag(text));
        byte[] bytes = NbtWriter.write(root);
        assertEquals(root, NbtReader.read(bytes));
        // The null character is two bytes and the emoji is two three-byte surrogates in modified UTF-8.
        assertEquals(text.length() + 1 + 1 + 2 + 2 * 2, ModifiedUtf8.encode(text).length);
    }

    @Test
    public void malformedDataFailsWithFormatException() {
        assertThrows(NbtFormatException.class, () -> NbtReader.read(new byte[0]));
        assertThrows(NbtFormatException.class, () -> NbtReader.read(new byte[]{0}));

        assertThrows(NbtFormatException.class, () -> NbtReader.read(new byte[]{13, 0, 0}));

        byte[] hugeArray = {7, 0, 0, 0x7F, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF};

        assertThrows(NbtFormatException.class, () -> NbtReader.read(hugeArray));
        byte[] truncated = NbtWriter.write(new NamedTag("", sample()));
        byte[] cut = Arrays.copyOf(truncated, truncated.length / 2);
        assertThrows(NbtFormatException.class, () -> NbtReader.read(cut));
        assertThrows(NbtFormatException.class, () -> NbtFile.read(new byte[]{'h', 'i', '!'}));
    }

    @Test
    public void nestingBeyondTheLimitIsRejected() {
        NbtTag deep = new NbtTag.CompoundTag(Map.of());
        for (int depth = 0; depth < NbtReader.MAXIMUM_DEPTH + 1; depth++) {
            deep = NbtTag.ListTag.of(List.of(deep));
        }

        byte[] bytes = NbtWriter.write(new NamedTag("", deep));
        assertThrows(NbtFormatException.class, () -> NbtReader.read(bytes));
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
