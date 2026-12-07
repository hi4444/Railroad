package dev.railroadide.railroad.ide.language;

import dev.railroadide.railroad.ide.language.impl.HighlightedTextLanguageSupport;
import dev.railroadide.railroad.ide.language.impl.JavaLanguageSupport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class LanguageSupportsTest {

    @Test
    public void initializeRegistersBuiltInSupportsOnce() {
        try {
            LanguageSupports.reset();

            LanguageSupports.initialize();
            List<LanguageSupport> first = LanguageSupportRegistry.all();
            LanguageSupports.initialize();
            List<LanguageSupport> second = LanguageSupportRegistry.all();

            assertEquals(first, second);
            assertTrue(LanguageSupportRegistry.contains(JavaLanguageSupport.LANGUAGE_ID));
            assertEquals(10 + HighlightedTextLanguageSupport.BUILT_INS.size(), second.size());
        } finally {
            LanguageSupports.reset();
            LanguageSupports.initialize();
        }
    }

    @Test
    public void musicSequencesOpenInTheSequencerAndOtherJsonStaysJson() {
        LanguageSupports.initialize();

        assertEquals("music_sequence", LanguageSupportRegistry.find(Path.of("songs", "theme.music.json"))
            .orElseThrow().languageId());
        assertNotEquals("music_sequence", LanguageSupportRegistry.find(Path.of("sounds.json"))
            .orElseThrow().languageId());
    }

    @Test
    public void modFilesOpenWithTheirOwnHighlighting() {
        LanguageSupports.initialize();

        assertEquals("toml", languageOf(Path.of("META-INF", "neoforge.mods.toml")));
        assertEquals("gradle", languageOf(Path.of("build.gradle")));
        assertEquals("groovy", languageOf(Path.of("Script.groovy")));
        assertEquals("kotlin", languageOf(Path.of("settings.gradle.kts")));
        assertEquals("properties", languageOf(Path.of("gradle.properties")));
        assertEquals("properties", languageOf(Path.of("lang", "en_us.lang")));
        assertEquals("accesstransformer", languageOf(Path.of("META-INF", "accesstransformer.cfg")));
        assertEquals("ini", languageOf(Path.of("config", "example.cfg")));
        assertEquals("shellscript", languageOf(Path.of("gradlew")));
        assertEquals("mcmeta", languageOf(Path.of("pack.mcmeta")));
        assertEquals("ignore", languageOf(Path.of(".gitignore")));
    }

    private static String languageOf(Path path) {
        return LanguageSupportRegistry.find(path).orElseThrow().languageId();
    }

    @Test
    public void resetClearsRegisteredSupports() {
        try {
            LanguageSupports.reset();
            LanguageSupports.initialize();

            assertFalse(LanguageSupportRegistry.all().isEmpty());

            LanguageSupports.reset();

            assertTrue(LanguageSupportRegistry.all().isEmpty());
            assertFalse(LanguageSupportRegistry.contains(JavaLanguageSupport.LANGUAGE_ID));
        } finally {
            LanguageSupports.reset();
            LanguageSupports.initialize();
        }
    }
}
