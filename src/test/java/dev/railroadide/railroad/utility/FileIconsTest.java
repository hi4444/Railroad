package dev.railroadide.railroad.utility;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class FileIconsTest {
    @Test
    public void modFilesGetTheirOwnKinds() {
        assertEquals(FileIcons.Kind.JAVA, FileIcons.kind("ExampleMod.java"));
        assertEquals(FileIcons.Kind.GRADLE, FileIcons.kind("build.gradle"));
        assertEquals(FileIcons.Kind.KOTLIN, FileIcons.kind("settings.gradle.kts"));
        assertEquals(FileIcons.Kind.CONFIG, FileIcons.kind("neoforge.mods.toml"));
        assertEquals(FileIcons.Kind.CONFIG, FileIcons.kind("gradle.properties"));
        assertEquals(FileIcons.Kind.JSON, FileIcons.kind("pack.mcmeta"));
        assertEquals(FileIcons.Kind.MIXINS, FileIcons.kind("examplemod.mixins.json"));
        assertEquals(FileIcons.Kind.MUSIC, FileIcons.kind("theme.music.json"));
        assertEquals(FileIcons.Kind.LANG, FileIcons.kind("en_us.lang"));
        assertEquals(FileIcons.Kind.NBT, FileIcons.kind("level.dat"));
        assertEquals(FileIcons.Kind.NBT, FileIcons.kind("r.0.0.mca"));
        assertEquals(FileIcons.Kind.ACCESS, FileIcons.kind("accesstransformer.cfg"));
        assertEquals(FileIcons.Kind.ACCESS, FileIcons.kind("examplemod.accesswidener"));
        assertEquals(FileIcons.Kind.SCRIPT, FileIcons.kind("gradlew"));
        assertEquals(FileIcons.Kind.GIT, FileIcons.kind(".gitignore"));
        assertEquals(FileIcons.Kind.LICENSE, FileIcons.kind("LICENSE"));
        assertEquals(FileIcons.Kind.TEXT, FileIcons.kind("notes"));
    }

    @Test
    public void styleClassesNameTheKind() {
        assertEquals("file-icon-mcfunction", FileIcons.Kind.MCFUNCTION.styleClass());
    }
}
