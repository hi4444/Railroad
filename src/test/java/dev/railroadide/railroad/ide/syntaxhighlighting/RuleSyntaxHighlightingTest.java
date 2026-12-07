package dev.railroadide.railroad.ide.syntaxhighlighting;

import org.fxmisc.richtext.model.StyleSpan;
import org.fxmisc.richtext.model.StyleSpans;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class RuleSyntaxHighlightingTest {
    @Test
    public void tomlHighlightsTablesKeysValuesAndComments() {
        Map<String, String> styles = styles(RuleSyntaxHighlighting.TOML, """
            # mod list
            [[mods]]
            modId = "examplemod"
            version = 1.5
            clientSideOnly = false
            """);
        assertEquals("comment", styles.get("# mod list"));
        assertEquals("type", styles.get("[[mods]]"));
        assertEquals("name", styles.get("modId"));
        assertEquals("string", styles.get("\"examplemod\""));
        assertEquals("number", styles.get("1.5"));
        assertEquals("keyword", styles.get("false"));
    }

    @Test
    public void commentsAndStringsHideTheWordsInsideThem() {
        Map<String, String> styles = styles(RuleSyntaxHighlighting.GROOVY_AND_KOTLIN, """
            // if true
            def name = "class"
            dependencies {
            """);
        assertEquals("comment", styles.get("// if true"));
        assertEquals("keyword", styles.get("def"));
        assertEquals("string", styles.get("\"class\""));
        assertEquals("method", styles.get("dependencies"));
    }

    @Test
    public void spansCoverTheWholeText() {
        String text = "key=value\n# note\n";
        StyleSpans<Collection<String>> spans = RuleSyntaxHighlighting.PROPERTIES.computeHighlighting(text);
        assertEquals(text.length(), spans.length());
    }

    private static Map<String, String> styles(RuleSyntaxHighlighting highlighting, String text) {
        Map<String, String> styles = new LinkedHashMap<>();
        int offset = 0;
        for (StyleSpan<Collection<String>> span : highlighting.computeHighlighting(text)) {
            if (!span.getStyle().isEmpty()) {
                styles.put(text.substring(offset, offset + span.getLength()), span.getStyle().iterator().next());
            }

            offset += span.getLength();
        }

        return styles;
    }
}
