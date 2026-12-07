package dev.railroadide.railroad.minecraft.nbt;

/**
 * Identifies the thirteen NBT tag kinds by their binary identifier.
 */
public enum NbtTagType {
    /**
     * Marks the end of a compound; never stored as a value.
     */
    END(0, "End"),
    /**
     * Signed 8-bit integer.
     */
    BYTE(1, "Byte"),
    /**
     * Signed 16-bit integer.
     */
    SHORT(2, "Short"),
    /**
     * Signed 32-bit integer.
     */
    INT(3, "Int"),
    /**
     * Signed 64-bit integer.
     */
    LONG(4, "Long"),
    /**
     * 32-bit IEEE 754 floating point number.
     */
    FLOAT(5, "Float"),
    /**
     * 64-bit IEEE 754 floating point number.
     */
    DOUBLE(6, "Double"),
    /**
     * Length-prefixed array of signed bytes.
     */
    BYTE_ARRAY(7, "Byte Array"),
    /**
     * Length-prefixed string.
     */
    STRING(8, "String"),
    /**
     * Length-prefixed list of unnamed tags sharing one type.
     */
    LIST(9, "List"),
    /**
     * Ordered collection of named tags.
     */
    COMPOUND(10, "Compound"),
    /**
     * Length-prefixed array of signed 32-bit integers.
     */
    INT_ARRAY(11, "Int Array"),
    /**
     * Length-prefixed array of signed 64-bit integers.
     */
    LONG_ARRAY(12, "Long Array");

    private static final NbtTagType[] BY_IDENTIFIER = values();
    private final int identifier;
    private final String displayName;

    NbtTagType(int identifier, String displayName) {
        this.identifier = identifier;
        this.displayName = displayName;
    }

    /**
     * Resolves a binary tag identifier.
     *
     * @param identifier the identifier read from the stream
     * @return the matching tag type
     * @throws NbtFormatException if the identifier is not a known tag type
     */
    public static NbtTagType fromIdentifier(int identifier) throws NbtFormatException {
        if (identifier < 0 || identifier >= BY_IDENTIFIER.length)
            throw new NbtFormatException("Unknown NBT tag type " + identifier);

        return BY_IDENTIFIER[identifier];
    }

    /**
     * Returns the identifier written before tags of this type.
     *
     * @return the binary identifier
     */
    public int identifier() {
        return identifier;
    }

    /**
     * Returns the name shown for this type.
     *
     * @return the human-readable type name
     */
    public String displayName() {
        return displayName;
    }
}
