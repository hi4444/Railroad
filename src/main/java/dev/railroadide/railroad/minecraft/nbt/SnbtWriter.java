package dev.railroadide.railroad.minecraft.nbt;

import java.util.Iterator;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Formats tags as stringified NBT (SNBT), the text form accepted by commands such as {@code /give} and
 * {@code /data merge}.
 */
public final class SnbtWriter {
    /**
     * Text appended when output is cut short by a length limit.
     */
    public static final String TRUNCATION_MARKER = "…";

    private static final Pattern PLAIN_KEY = Pattern.compile("[A-Za-z0-9._+-]+");
    private static final String INDENT = "    ";
    private final StringBuilder output = new StringBuilder();
    private final boolean pretty;
    private final int maximumLength;

    private SnbtWriter(boolean pretty, int maximumLength) {
        this.pretty = pretty;
        this.maximumLength = maximumLength;
    }

    /**
     * Formats a tag.
     *
     * @param tag the tag to format
     * @param pretty whether to place compound entries and list elements on indented lines
     * @return the SNBT text
     */
    public static String write(NbtTag tag, boolean pretty) {
        return write(tag, pretty, Integer.MAX_VALUE);
    }

    /**
     * Formats a tag, stopping once the text reaches a length limit.
     *
     * @param tag the tag to format
     * @param pretty whether to place compound entries and list elements on indented lines
     * @param maximumLength the longest text to produce before appending {@link #TRUNCATION_MARKER}
     * @return the SNBT text, possibly truncated
     */
    public static String write(NbtTag tag, boolean pretty, int maximumLength) {
        var writer = new SnbtWriter(pretty, maximumLength);
        try {
            writer.append(tag, 0);
        } catch (LimitReached _) {
            writer.output.setLength(maximumLength);
            writer.output.append(TRUNCATION_MARKER);
        }

        return writer.output.toString();
    }

    /**
     * Tells whether a compound key can be written without quotes.
     *
     * @param key the key to check
     * @return whether the key needs no quoting
     */
    public static boolean isPlainKey(String key) {
        return PLAIN_KEY.matcher(key).matches();
    }

    /**
     * Quotes a string, preferring double quotes unless the text contains them.
     *
     * @param text the text to quote
     * @return the quoted and escaped text
     */
    public static String quote(String text) {
        char quote = text.indexOf('"') >= 0 && text.indexOf('\'') < 0 ? '\'' : '"';
        StringBuilder builder = new StringBuilder(text.length() + 2).append(quote);
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            switch (character) {
                case '\\' -> builder.append("\\\\");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> {
                    if (character == quote) {
                        builder.append('\\');
                    }

                    builder.append(character);
                }
            }
        }

        return builder.append(quote).toString();
    }

    private void append(NbtTag tag, int depth) {
        switch (tag) {
            case NbtTag.ByteTag byteTag -> text(byteTag.value() + "b");
            case NbtTag.ShortTag shortTag -> text(shortTag.value() + "s");
            case NbtTag.IntTag intTag -> text(Integer.toString(intTag.value()));
            case NbtTag.LongTag longTag -> text(longTag.value() + "L");
            case NbtTag.FloatTag floatTag -> text(floatTag.value() + "f");
            case NbtTag.DoubleTag doubleTag -> text(doubleTag.value() + "d");
            case NbtTag.StringTag stringTag -> text(quote(stringTag.value()));
            case NbtTag.ByteArrayTag array -> {
                text("[B;");
                byte[] values = array.values();
                for (int index = 0; index < values.length; index++) {
                    text((index == 0 ? "" : ",") + " " + values[index] + "b");
                }

                text("]");
            }

            case NbtTag.IntArrayTag array -> {
                text("[I;");
                int[] values = array.values();
                for (int index = 0; index < values.length; index++) {
                    text((index == 0 ? "" : ",") + " " + values[index]);
                }

                text("]");
            }

            case NbtTag.LongArrayTag array -> {
                text("[L;");
                long[] values = array.values();
                for (int index = 0; index < values.length; index++) {
                    text((index == 0 ? "" : ",") + " " + values[index] + "L");
                }

                text("]");
            }

            case NbtTag.ListTag list -> appendList(list, depth);
            case NbtTag.CompoundTag compound -> appendCompound(compound, depth);
        }
    }

    private void appendList(NbtTag.ListTag list, int depth) {
        if (list.elements().isEmpty()) {
            text("[]");
            return;
        }

        boolean multiline = pretty && list.elementType().compareTo(NbtTagType.STRING) >= 0;
        text("[");
        for (int index = 0; index < list.elements().size(); index++) {
            if (index > 0) {
                text(multiline ? "," : ", ");
            }

            if (multiline) {
                newLine(depth + 1);
            }

            append(list.elements().get(index), depth + 1);
        }

        if (multiline) {
            newLine(depth);
        }

        text("]");
    }

    private void appendCompound(NbtTag.CompoundTag compound, int depth) {
        if (compound.entries().isEmpty()) {
            text("{}");
            return;
        }

        text("{");
        Iterator<Map.Entry<String, NbtTag>> entries = compound.entries().entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<String, NbtTag> entry = entries.next();
            if (pretty) {
                newLine(depth + 1);
            }

            text(isPlainKey(entry.getKey()) ? entry.getKey() : quote(entry.getKey()));
            text(": ");
            append(entry.getValue(), depth + 1);
            if (entries.hasNext()) {
                text(pretty ? "," : ", ");
            }
        }

        if (pretty) {
            newLine(depth);
        }

        text("}");
    }

    private void newLine(int depth) {
        text("\n");
        text(INDENT.repeat(depth));
    }

    private void text(String text) {
        output.append(text);
        if (output.length() > maximumLength)
            throw new LimitReached();
    }

    private static final class LimitReached extends RuntimeException {
        private LimitReached() {
            super(null, null, false, false);
        }
    }
}
