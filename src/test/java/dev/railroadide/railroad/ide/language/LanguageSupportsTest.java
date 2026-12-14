package dev.railroadide.railroad.ide.language;

import dev.railroadide.railroad.ide.language.impl.JavaLanguageSupport;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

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
            assertEquals(10, second.size());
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
