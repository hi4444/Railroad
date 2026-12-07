package dev.railroadide.railroad.ide.ui.console;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ConsoleHighlighterTest {
    @Test
    public void minecraftLogLinesColourTheirParts() {
        String line = "[12:04:33] [Render thread/WARN] (Minecraft) Missing texture";

        assertEquals(Set.of("console-line-warn", "console-muted"), classesAt(line, "12:04:33"));
        assertEquals(Set.of("console-line-warn", "console-source"), classesAt(line, "Render thread"));
        assertEquals(Set.of("console-line-warn", "console-level-warn"), classesAt(line, "WARN"));
        assertEquals(Set.of("console-line-warn", "console-source"), classesAt(line, "Minecraft"));
        assertEquals(Set.of("console-line-warn"), classesAt(line, "Missing texture"));
    }

    @Test
    public void errorAndInfoLevelsAreRecognised() {
        String error = "2026-12-07 10:15:02.118 ERROR [main] Failed to load config";
        assertEquals(Set.of("console-line-error", "console-level-error"), classesAt(error, "ERROR"));
        assertEquals(Set.of("console-line-error", "console-source"), classesAt(error, "main"));

        String info = "[10:15:02] [Server thread/INFO] (Minecraft) Done";
        assertEquals(Set.of("console-level-info"), classesAt(info, "INFO"));
        assertEquals(Set.of(), classesAt(info, "Done"));
    }

    @Test
    public void levelWordsInsideMessagesAreIgnored() {
        assertEquals(List.of(new ConsoleHighlighter.Span(31, Set.of())),
            ConsoleHighlighter.highlight("Counting ERRORS in the log file"));
        assertEquals(Set.of(), classesAt("Loaded 3 mods without an error", "error"));
    }

    @Test
    public void exceptionsAndStackFramesStandOut() {
        assertEquals(Set.of("console-exception"),
            classesAt("java.lang.IllegalStateException: Not ready", "IllegalStateException"));
        assertEquals(Set.of("console-exception"),
            classesAt("Caused by: java.io.IOException: Disk full", "Disk full"));

        String frame = "\tat com.example.mod.ExampleMod.init(ExampleMod.java:42)";
        assertEquals(Set.of("console-stack-frame"), classesAt(frame, "com.example"));
        assertEquals(Set.of("console-stack-frame", "console-location"), classesAt(frame, "ExampleMod.java:42"));
        assertEquals(Set.of("console-stack-frame"), classesAt("\t... 12 more", "12 more"));
    }

    @Test
    public void gradleLinesAreRecognised() {
        assertEquals(Set.of("console-task"), classesAt("> Task :compileJava UP-TO-DATE", ":compileJava"));
        assertEquals(Set.of("console-muted"), classesAt("> Task :compileJava UP-TO-DATE", "UP-TO-DATE"));
        assertEquals(Set.of("console-success"), classesAt("BUILD SUCCESSFUL in 4s", "in 4s"));
        assertEquals(Set.of("console-line-error"), classesAt("BUILD FAILED in 2s", "FAILED"));
    }

    @Test
    public void linksAreUnderlined() {
        String line = "See https://docs.neoforged.net/docs/gettingstarted for help";
        assertEquals(Set.of("console-url"), classesAt(line, "https://docs.neoforged.net/docs/gettingstarted"));
        assertEquals(Set.of(), classesAt(line, "for help"));
    }

    @Test
    public void spansCoverTheWholeLine() {
        String line = "[12:04:33] [Render thread/ERROR] Crash at https://example.com/report";
        int total = ConsoleHighlighter.highlight(line).stream().mapToInt(ConsoleHighlighter.Span::length).sum();

        assertEquals(line.length(), total);
        assertTrue(ConsoleHighlighter.highlight("").isEmpty());
    }

    private static Set<String> classesAt(String line, String text) {
        int start = line.indexOf(text);
        assertTrue(start >= 0, text + " is not in the line");
        int end = start + text.length();

        Set<String> classes = null;
        int position = 0;
        for (ConsoleHighlighter.Span span : ConsoleHighlighter.highlight(line)) {
            int spanEnd = position + span.length();
            if (spanEnd > start && position < end) {
                if (classes == null) {
                    classes = span.styleClasses();
                } else {
                    assertEquals(classes, span.styleClasses(), text + " is split across differently styled runs");
                }
            }

            position = spanEnd;
        }

        return classes;
    }
}
