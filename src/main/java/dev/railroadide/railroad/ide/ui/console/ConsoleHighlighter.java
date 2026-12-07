package dev.railroadide.railroad.ide.ui.console;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.NavigableSet;

/**
 * Colours plain console lines that carry no ANSI colours of their own, such as Minecraft, Log4j and Gradle output.
 * <p>
 * It recognises log levels, timestamps, logger and thread names, exceptions, stack frames, Gradle task and build
 * result lines, and web links. Each line is styled on its own, so a line must be complete before it is highlighted.
 */
public final class ConsoleHighlighter {
    private static final int LEVEL_SEARCH_LIMIT = 100;
    private static final Pattern STACK_FRAME = Pattern
        .compile("^\\s+(?:at\\s+\\S.*|\\.\\.\\. \\d+ (?:more|common frames omitted))$");
    private static final Pattern FRAME_LOCATION = Pattern.compile("\\(([^()]+:\\d+)\\)");
    private static final Pattern EXCEPTION = Pattern.compile(
        "^(?:Exception in thread \"[^\"]*\" |\\s*Caused by: |\\s*Suppressed: )?(?:[a-z_$][\\w$]*\\.)+[A-Z][\\w$]*"
            + "(?:Exception|Error|Throwable)\\b(?::.*)?$");
    private static final Pattern BUILD_SUCCESS = Pattern.compile("^BUILD SUCCESSFUL\\b.*$");
    private static final Pattern BUILD_FAILURE = Pattern.compile("^(?:BUILD FAILED\\b|FAILURE: ).*$");
    private static final Pattern GRADLE_TASK = Pattern.compile("^> Task (\\S+)(.*)$");
    private static final Pattern TIMESTAMP = Pattern.compile(
        "^\\[?(?:\\d{4}-\\d{2}-\\d{2}[ T])?\\d{2}:\\d{2}:\\d{2}(?:[.,]\\d{1,9})?\\]?");
    private static final Pattern LEVEL = Pattern.compile(
        "(?:^|[\\[/\\s])(FATAL|ERROR|SEVERE|WARN|WARNING|INFO|DEBUG|TRACE)(?=[\\]:\\s]|$)");
    private static final Pattern THREAD_AND_LEVEL = Pattern.compile("\\[([^\\[\\]/]+)/[A-Z]+\\]");
    private static final Pattern SOURCE = Pattern.compile("\\s*[\\[(]([\\w.$ -]+)[\\])]");
    private static final Pattern URL = Pattern.compile("https?://[^\\s\"'<>)\\]]+");

    private ConsoleHighlighter() {
    }

    /**
     * A run of characters sharing the same style classes.
     *
     * @param length the number of characters in the run
     * @param styleClasses the style classes for the run, empty for unstyled text
     */
    public record Span(int length, Set<String> styleClasses) {
    }

    /**
     * Works out the style classes for one console line.
     *
     * @param line the line without its line break
     * @return runs covering the whole line in order, or an empty list for an empty line
     */
    public static List<Span> highlight(String line) {
        if (line.isEmpty())
            return List.of();

        List<Mark> marks = new ArrayList<>();
        if (STACK_FRAME.matcher(line).matches()) {
            marks.add(new Mark(0, line.length(), "console-stack-frame"));
            Matcher location = FRAME_LOCATION.matcher(line);
            if (location.find()) {
                marks.add(new Mark(location.start(1), location.end(1), "console-location"));
            }
        } else if (EXCEPTION.matcher(line).matches()) {
            marks.add(new Mark(0, line.length(), "console-exception"));
        } else if (BUILD_SUCCESS.matcher(line).matches()) {
            marks.add(new Mark(0, line.length(), "console-success"));
        } else if (BUILD_FAILURE.matcher(line).matches()) {
            marks.add(new Mark(0, line.length(), "console-line-error"));
        } else {
            Matcher task = GRADLE_TASK.matcher(line);
            if (task.matches()) {
                marks.add(new Mark(task.start(1), task.end(1), "console-task"));
                marks.add(new Mark(task.start(2), task.end(2), "console-muted"));
            } else {
                markLogLine(line, marks);
            }
        }

        Matcher url = URL.matcher(line);
        while (url.find()) {
            marks.add(new Mark(url.start(), url.end(), "console-url"));
        }

        return toSpans(line.length(), marks);
    }

    private static void markLogLine(String line, List<Mark> marks) {
        Matcher timestamp = TIMESTAMP.matcher(line);
        int levelSearchStart = 0;
        if (timestamp.find()) {
            marks.add(new Mark(timestamp.start(), timestamp.end(), "console-muted"));
            levelSearchStart = timestamp.end();
        }

        Matcher level = LEVEL.matcher(line);
        level.region(levelSearchStart, Math.min(line.length(), LEVEL_SEARCH_LIMIT));
        if (!level.find())
            return;

        String name = level.group(1);
        switch (name) {
            case "FATAL", "ERROR", "SEVERE" -> marks.add(new Mark(0, line.length(), "console-line-error"));
            case "WARN", "WARNING" -> marks.add(new Mark(0, line.length(), "console-line-warn"));
            case "DEBUG", "TRACE" -> marks.add(new Mark(0, line.length(), "console-muted"));
            default -> {
            }
        }

        String levelClass = switch (name) {
            case "SEVERE", "FATAL" -> "error";
            case "WARNING" -> "warn";
            default -> name.toLowerCase(Locale.ROOT);
        };

        marks.add(new Mark(level.start(1), level.end(1), "console-level-" + levelClass));

        Matcher threadAndLevel = THREAD_AND_LEVEL.matcher(line);
        threadAndLevel.region(levelSearchStart, Math.min(line.length(), LEVEL_SEARCH_LIMIT));
        if (threadAndLevel.find()) {
            marks.add(new Mark(threadAndLevel.start(1), threadAndLevel.end(1), "console-source"));
        }

        int afterLevel = level.end(1);
        if (afterLevel < line.length() && line.charAt(afterLevel) == ']') {
            afterLevel++;
        }

        markSourceAt(line, levelSearchStart, name, marks);
        markSourceAt(line, afterLevel, name, marks);
    }

    private static void markSourceAt(String line, int position, String level, List<Mark> marks) {
        Matcher source = SOURCE.matcher(line);
        source.region(position, line.length());
        if (source.lookingAt() && !source.group(1).equals(level)) {
            marks.add(new Mark(source.start(1), source.end(1), "console-source"));
        }
    }

    private static List<Span> toSpans(int length, List<Mark> marks) {
        NavigableSet<Integer> boundaries = new TreeSet<>(List.of(0, length));
        for (Mark mark : marks) {
            boundaries.add(mark.start());
            boundaries.add(mark.end());
        }

        List<Span> spans = new ArrayList<>();
        Integer start = boundaries.first();
        for (Integer end : boundaries.tailSet(start, false)) {
            Set<String> classes = new LinkedHashSet<>();
            for (Mark mark : marks) {
                if (mark.start() <= start && mark.end() >= end) {
                    classes.add(mark.styleClass());
                }
            }

            Span previous = spans.isEmpty() ? null : spans.getLast();
            if (previous != null && previous.styleClasses().equals(classes)) {
                spans.set(spans.size() - 1, new Span(previous.length() + end - start, classes));
            } else {
                spans.add(new Span(end - start, Set.copyOf(classes)));
            }

            start = end;
        }

        return spans;
    }

    private record Mark(int start, int end, String styleClass) {
    }
}
