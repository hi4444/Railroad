package dev.railroadide.railroad.ide.language;

import dev.railroadide.railroad.ide.language.impl.GroovyLanguageSupport;
import dev.railroadide.railroad.ide.language.impl.HighlightedTextLanguageSupport;
import dev.railroadide.railroad.ide.language.impl.ImageLanguageSupport;
import dev.railroadide.railroad.ide.language.impl.JavaLanguageSupport;
import dev.railroadide.railroad.ide.language.impl.JsonLanguageSupport;
import dev.railroadide.railroad.ide.language.impl.MarkdownLanguageSupport;
import dev.railroadide.railroad.ide.language.impl.MusicSequenceLanguageSupport;
import dev.railroadide.railroad.ide.language.impl.NbtLanguageSupport;
import dev.railroadide.railroad.ide.language.impl.PlainTextLanguageSupport;
import dev.railroadide.railroad.ide.language.impl.RegionLanguageSupport;
import dev.railroadide.railroad.ide.language.impl.SnbtLanguageSupport;
import java.util.List;
import java.util.stream.Stream;

/**
 * Installs built-ins into the same owned runtime used for plugin contributions.
 */
public final class LanguageSupports {
    private static final List<LanguageSupport> BUILT_INS = Stream.concat(Stream.of(new JavaLanguageSupport(),
        new GroovyLanguageSupport(), new JsonLanguageSupport(), new MarkdownLanguageSupport(),
        new SnbtLanguageSupport(), PlainTextLanguageSupport.INSTANCE, ImageLanguageSupport.INSTANCE,
        NbtLanguageSupport.INSTANCE, RegionLanguageSupport.INSTANCE, MusicSequenceLanguageSupport.INSTANCE),
        HighlightedTextLanguageSupport.BUILT_INS.stream()).toList();

    private LanguageSupports() {
    }

    /**
     * Registers built-in languages whose IDs are not already present in the shared runtime.
     */
    public static synchronized void initialize() {
        for (LanguageSupport support : BUILT_INS) {
            if (LanguageSupportRegistry.runtime().get(support.id()).isEmpty()) {
                LanguageSupportRegistry.runtime().register("railroad", support);
            }
        }
    }

    /**
     * Clears all language registrations and closes their sessions in the shared runtime.
     */
    public static void reset() {
        LanguageSupportRegistry.clear();
    }
}
