package dev.railroadide.railroad.ide.diagnostics;

import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import dev.railroadide.railroad.ide.diagnostics.EditorDiagnostic.TextEditorDiagnostic;
import dev.railroadide.railroad.ide.sst.document.api.DocumentSnapshot;
import dev.railroadide.railroad.ide.sst.document.api.Location.TextLocation;
import dev.railroadide.railroad.ide.sst.document.api.TextDocumentSnapshot;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reports the first syntax error of a JSON document, underlined where the parser stopped.
 */
public final class JsonDiagnosticsProvider implements DiagnosticsProvider<TextEditorDiagnostic> {
    /**
     * Diagnostic code of malformed JSON.
     */
    public static final String SYNTAX_ERROR = "JSON_SYNTAX";

    private static final Pattern POSITION = Pattern.compile("line (\\d+) column (\\d+)");
    private static final Pattern DETAILS = Pattern.compile("\\s+at line \\d+ column \\d+.*$", Pattern.DOTALL);

    @Override
    public @NotNull List<TextEditorDiagnostic> compute(DocumentSnapshot snapshot) {
        if (!(snapshot instanceof TextDocumentSnapshot text) || text.text().isBlank())
            return List.of();

        String source = text.text();
        try (var reader = new JsonReader(new StringReader(source))) {
            reader.setStrictness(Strictness.STRICT);
            JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT)
                return List.of(error(text, reader.toString(), "Unexpected text after the JSON value"));

            return List.of();
        } catch (RuntimeException | IOException exception) {
            Throwable cause = exception.getCause() != null ? exception.getCause() : exception;
            String message = cause.getMessage() == null ? "Malformed JSON" : cause.getMessage();
            return List.of(error(text, message, DETAILS.matcher(message).replaceFirst("")));
        }
    }

    private static TextEditorDiagnostic error(TextDocumentSnapshot snapshot, String position, String message) {
        String source = snapshot.text();
        int offset = offset(source, position);
        int lineEnd = source.indexOf('\n', offset);
        int end = lineEnd < 0 ? source.length() : lineEnd;
        if (end > offset && source.charAt(end - 1) == '\r') {
            end--;
        }

        if (end <= offset) {
            offset = Math.max(0, Math.min(offset, source.length()) - 1);
            end = Math.min(source.length(), offset + 1);
        }

        return new TextEditorDiagnostic(TextLocation.from(snapshot, offset, end), DiagnosticSeverity.ERROR,
            SYNTAX_ERROR, message.isBlank() ? "Malformed JSON" : message);
    }

    /**
     * Converts the parser's one-based line and column into an offset, pointing at the character it stopped on.
     */
    private static int offset(String source, String position) {
        Matcher matcher = POSITION.matcher(position);
        if (!matcher.find())
            return source.length();

        int line = Integer.parseInt(matcher.group(1));
        int column = Integer.parseInt(matcher.group(2));
        int lineStart = 0;
        for (int current = 1; current < line && lineStart >= 0; current++) {
            int newline = source.indexOf('\n', lineStart);
            lineStart = newline < 0 ? -1 : newline + 1;
        }

        if (lineStart < 0)
            return source.length();

        return Math.clamp(lineStart + column - 2L, lineStart, source.length());
    }
}
