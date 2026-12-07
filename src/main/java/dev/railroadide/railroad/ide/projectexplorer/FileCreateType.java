package dev.railroadide.railroad.ide.projectexplorer;

/**
 * Kinds of filesystem entries offered by the creation dialog.
 */
public enum FileCreateType {
    /**
     * Creates a generic file.
     */
    FILE,
    /**
     * Creates a directory.
     */
    FOLDER,
    /**
     * Creates a Java package as nested directories.
     */
    PACKAGE,
    /**
     * Creates a Java class source file.
     */
    JAVA_CLASS,
    /**
     * Creates a JSON file.
     */
    JSON,
    /**
     * Creates a plain text file.
     */
    TXT,
    /**
     * Creates an empty music sequence for the piano-roll sequencer.
     */
    MUSIC_SEQUENCE,
    /**
     * Creates a Minecraft resource or data file, such as a model, recipe or loot table.
     */
    MINECRAFT_RESOURCE
}
