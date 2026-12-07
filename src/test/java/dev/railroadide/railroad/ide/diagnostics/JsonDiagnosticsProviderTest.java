package dev.railroadide.railroad.ide.diagnostics;

import dev.railroadide.railroad.ide.diagnostics.EditorDiagnostic.TextEditorDiagnostic;
import dev.railroadide.railroad.ide.sst.document.api.DocumentId;
import dev.railroadide.railroad.ide.sst.document.api.DocumentUri;
import dev.railroadide.railroad.ide.sst.document.api.DocumentVersion;
import dev.railroadide.railroad.ide.sst.document.api.TextDocumentSnapshot;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JsonDiagnosticsProviderTest {
    @Test
    public void validJsonOfAnyShapeHasNoErrors() {
        for (String json : List.of("{\"pack\": {\"pack_format\": 48, \"description\": \"x\"}}", "[1, 2, 3]",
            "\"text\"", "", "  \n")) {
            assertTrue(diagnostics(json).isEmpty(), json);
        }
    }

    @Test
    public void syntaxErrorsAreUnderlinedOnTheirLine() {
        String json = "{\n  \"a\": 1,\n  \"b\" 2\n}";
        List<TextEditorDiagnostic> diagnostics = diagnostics(json);
        assertEquals(1, diagnostics.size());
        TextEditorDiagnostic error = diagnostics.getFirst();
        assertEquals(DiagnosticSeverity.ERROR, error.kind());
        assertEquals(2, error.location().line());
        assertTrue(error.location().range().end <= json.indexOf("\n}"));
    }

    @Test
    public void lenientSyntaxIsReported() {
        for (String json : List.of("{\"a\": 1,}", "{a: 1}", "{\"a\": 1} trailing", "// note\n{}")) {
            assertEquals(1, diagnostics(json).size(), json);
        }
    }

    private static List<TextEditorDiagnostic> diagnostics(String json) {
        var snapshot = new TextDocumentSnapshot(DocumentId.create(), DocumentUri.virtual("test", "/data.json"),
            DocumentVersion.initial(), "json", json, StandardCharsets.UTF_8);
        return new JsonDiagnosticsProvider().compute(snapshot);
    }
}
