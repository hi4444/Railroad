package dev.railroadide.railroad.ide.projectexplorer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers how the project explorer checks names and creates files, folders and packages.
 */
public class FileCreationTest {
    /**
     * Every creation type offers at least one template, and the folder and package entries offer each other.
     */
    @Test
    public void everyTypeHasTemplates() {
        for (FileCreateType type : FileCreateType.values()) {
            assertFalse(FileCreation.templatesFor(type).isEmpty(), type.name());
        }

        assertEquals(FileTemplate.PACKAGE, FileCreation.templatesFor(FileCreateType.PACKAGE).getFirst());
        assertTrue(FileCreation.templatesFor(FileCreateType.FOLDER).contains(FileTemplate.PACKAGE));
    }

    /**
     * A Java class gets the package of its source folder, and a dotted name creates sub-packages.
     */
    @Test
    public void javaFilesFollowTheSourceRoot(@TempDir Path project) throws Exception {
        Path directory = Files.createDirectories(project.resolve("src/main/java/com/example"));
        Path created = FileCreation.create(directory, "item.ModItem", FileTemplate.JAVA_CLASS);
        assertEquals(directory.resolve("item/ModItem.java"), created);
        assertEquals("package com.example.item;\n\npublic class ModItem {\n}\n", Files.readString(created));
        Path record = FileCreation.create(directory, "Point.java", FileTemplate.JAVA_RECORD);
        assertEquals(directory.resolve("Point.java"), record);
        assertTrue(Files.readString(record).startsWith("package com.example;"));
        Path outside = FileCreation.create(project, "Loose", FileTemplate.JAVA_INTERFACE);
        assertEquals("public interface Loose {\n}\n", Files.readString(outside));
    }

    /**
     * A package name becomes nested folders, and a folder name may contain slashes.
     */
    @Test
    public void packagesAndFoldersNest(@TempDir Path project) throws Exception {
        Path created = FileCreation.create(project, "com.example.blocks", FileTemplate.PACKAGE);
        assertTrue(Files.isDirectory(project.resolve("com/example/blocks")));
        assertEquals(project.resolve("com/example/blocks"), created);
        FileCreation.create(project, "assets/textures", FileTemplate.FOLDER);
        assertTrue(Files.isDirectory(project.resolve("assets/textures")));
    }

    /**
     * Extensions are added once, and an empty file keeps exactly the typed name.
     */
    @Test
    public void extensionsAreAddedOnce(@TempDir Path project) {
        assertEquals(project.resolve("notes.md"), FileCreation.target(project, "notes", FileTemplate.MARKDOWN));
        assertEquals(project.resolve("notes.md"), FileCreation.target(project, "notes.md", FileTemplate.MARKDOWN));
        assertEquals(project.resolve("theme.music.json"),
            FileCreation.target(project, "theme", FileTemplate.MUSIC_SEQUENCE));
        assertEquals(project.resolve(".gitignore"),
            FileCreation.target(project, ".gitignore", FileTemplate.EMPTY_FILE));
    }

    /**
     * Minecraft templates use the namespace of the {@code assets} or {@code data} folder they are created in.
     */
    @Test
    public void minecraftResourcesUseTheirNamespace(@TempDir Path project) throws Exception {
        Path models = Files.createDirectories(project.resolve("src/main/resources/assets/coolmod/models/item"));
        Path created = FileCreation.create(models, "ruby", FileTemplate.ITEM_MODEL);
        assertTrue(Files.readString(created).contains("\"coolmod:item/ruby\""));
        assertEquals("example", FileCreation.minecraftNamespace(project));
        assertEquals(Optional.of("railroad.dialog.create_file.error.resource_name"),
            FileCreation.validate(models, "Ruby", FileTemplate.ITEM_MODEL));
    }

    /**
     * Names that cannot be created are rejected with a reason instead of failing later.
     */
    @Test
    public void badNamesAreRejected(@TempDir Path project) throws Exception {
        Files.createFile(project.resolve("taken.txt"));
        assertEquals(Optional.of("railroad.dialog.create_file.error.empty"),
            FileCreation.validate(project, "  ", FileTemplate.TEXT));
        assertEquals(Optional.of("railroad.dialog.create_file.error.exists"),
            FileCreation.validate(project, "taken", FileTemplate.TEXT));
        assertEquals(Optional.of("railroad.dialog.create_file.error.invalid"),
            FileCreation.validate(project, "a<b", FileTemplate.TEXT));
        assertEquals(Optional.of("railroad.dialog.create_file.error.invalid"),
            FileCreation.validate(project, "../escape", FileTemplate.FOLDER));
        assertEquals(Optional.of("railroad.dialog.create_file.error.invalid"),
            FileCreation.validate(project, "a//b", FileTemplate.FOLDER));
        assertEquals(Optional.of("railroad.dialog.create_file.error.reserved"),
            FileCreation.validate(project, "con", FileTemplate.TEXT));
        assertEquals(Optional.of("railroad.dialog.create_file.error.java_name"),
            FileCreation.validate(project, "class", FileTemplate.JAVA_CLASS));
        assertEquals(Optional.of("railroad.dialog.create_file.error.java_name"),
            FileCreation.validate(project, "com.2fast", FileTemplate.PACKAGE));
        assertEquals(Optional.empty(), FileCreation.validate(project, "fresh", FileTemplate.TEXT));
    }
}
