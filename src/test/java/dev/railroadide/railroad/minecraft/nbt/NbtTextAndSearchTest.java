package dev.railroadide.railroad.minecraft.nbt;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class NbtTextAndSearchTest {
    @Test
    public void compactSnbtUsesCommandSyntax() {
        Map<String, NbtTag> entries = new LinkedHashMap<>();
        entries.put("id", new NbtTag.StringTag("minecraft:diamond_sword"));
        entries.put("Count", new NbtTag.ByteTag((byte) 1));
        entries.put("Damage", new NbtTag.ShortTag((short) 3));
        entries.put("Seed", new NbtTag.LongTag(42));
        entries.put("Speed", new NbtTag.FloatTag(0.5f));
        entries.put("Scale", new NbtTag.DoubleTag(2.0));
        entries.put("has space", new NbtTag.StringTag("say \"hi\""));
        entries.put("Pos", NbtTag.ListTag.of(List.of(new NbtTag.IntTag(1), new NbtTag.IntTag(-2))));
        entries.put("Bytes", new NbtTag.ByteArrayTag(new byte[]{1, -1}));

        entries.put("Ints", new NbtTag.IntArrayTag(new int[]{3}));

        entries.put("Longs", new NbtTag.LongArrayTag(new long[]{}));

        entries.put("Empty", new NbtTag.CompoundTag(Map.of()));

        assertEquals("{id: \"minecraft:diamond_sword\", Count: 1b, Damage: 3s, Seed: 42L, Speed: 0.5f, Scale: 2.0d, "
            + "\"has space\": 'say \"hi\"', Pos: [1, -2], Bytes: [B; 1b, -1b], Ints: [I; 3], Longs: [L;], Empty: {}}",
            SnbtWriter.write(new NbtTag.CompoundTag(entries), false));
    }

    @Test
    public void prettySnbtIndentsCompoundsAndKeepsNumberListsInline() {
        Map<String, NbtTag> inner = new LinkedHashMap<>();
        inner.put("a", new NbtTag.IntTag(1));
        Map<String, NbtTag> entries = new LinkedHashMap<>();
        entries.put("numbers", NbtTag.ListTag.of(List.of(new NbtTag.IntTag(1), new NbtTag.IntTag(2))));
        entries.put("items", NbtTag.ListTag.of(List.of(new NbtTag.CompoundTag(inner))));

        assertEquals("""
            {
                numbers: [1, 2],
                items: [
                    {
                        a: 1
                    }
                ]
            }""", SnbtWriter.write(new NbtTag.CompoundTag(entries), true));
    }

    @Test
    public void snbtQuotingEscapesSpecialCharacters() {
        assertEquals("\"back\\\\slash\"", SnbtWriter.quote("back\\slash"));
        assertEquals("\"line\\nbreak\"", SnbtWriter.quote("line\nbreak"));
        assertEquals("\"both \\\" and '\"", SnbtWriter.quote("both \" and '"));
        assertTrue(SnbtWriter.isPlainKey("minecraft.item-1+x_y"));
        assertFalse(SnbtWriter.isPlainKey("has space"));
        assertFalse(SnbtWriter.isPlainKey(""));
    }

    @Test
    public void longOutputIsTruncated() {
        String text = SnbtWriter.write(new NbtTag.IntArrayTag(new int[1000]), false, 50);
        assertEquals(50 + SnbtWriter.TRUNCATION_MARKER.length(), text.length());
        assertTrue(text.endsWith(SnbtWriter.TRUNCATION_MARKER));
    }

    @Test
    public void pathsPrintInDataCommandSyntaxAndResolve() {
        NbtTag root = NbtReaderWriterTest.sample();
        NbtPath path = NbtPath.ROOT.child("compounds").child(0).child("Name");
        assertEquals("compounds[0].Name", path.toString());
        assertEquals(new NbtTag.StringTag("Steve"), path.resolve(root).orElseThrow());

        assertEquals("\"empty list\"", NbtPath.ROOT.child("empty list").toString());
        assertEquals(new NbtTag.LongTag(Long.MAX_VALUE), NbtPath.ROOT.child("longs").child(1).resolve(root)
            .orElseThrow());
        assertTrue(NbtPath.ROOT.child("missing").resolve(root).isEmpty());
        assertTrue(NbtPath.ROOT.child("ints").child(5).resolve(root).isEmpty());
        assertTrue(NbtPath.ROOT.child("int").child("x").resolve(root).isEmpty());
        assertEquals(root, NbtPath.ROOT.resolve(root).orElseThrow());
    }

    @Test
    public void searchMatchesKeysValuesAndArrayElementsInOrder() {
        NbtTag root = NbtReaderWriterTest.sample();
        List<NbtPath> steve = NbtSearch.find(root, "steve", false, 100);
        assertEquals(List.of("player.Name", "compounds[0].Name"), steve.stream().map(NbtPath::toString).toList());

        assertTrue(NbtSearch.find(root, "steve", true, 100).isEmpty());
        assertEquals(List.of("ints[0]"), NbtSearch.find(root, "7", false, 100).stream()
            .filter(path -> path.toString().startsWith("ints")).map(NbtPath::toString).toList());
        assertEquals(List.of("player.Health", "compounds[0].Health"),
            NbtSearch.find(root, "health", false, 100).stream().map(NbtPath::toString).toList());
        assertEquals(1, NbtSearch.find(root, "health", false, 1).size());
        assertTrue(NbtSearch.find(root, "  ", false, 100).isEmpty());
        for (NbtPath path : NbtSearch.find(root, "e", false, 100)) {
            assertTrue(path.resolve(root).isPresent(), path.toString());
        }
    }
}
