package dev.railroadide.railroad.ide.language.impl;

import dev.railroadide.railroad.ide.language.BaseLanguageSupport;
import dev.railroadide.railroad.ide.language.EditorOpenView;
import dev.railroadide.railroad.ide.language.LanguageCapabilities;
import dev.railroadide.railroad.ide.sst.document.api.DocumentId;
import dev.railroadide.railroad.ide.sst.provider.api.CapabilityKey;
import dev.railroadide.railroad.ide.sst.provider.api.CapabilityRegistry;
import dev.railroadide.railroad.ide.sst.provider.api.LanguageMatcher;
import dev.railroadide.railroad.ide.sst.provider.api.LanguageSession;
import dev.railroadide.railroad.ide.sst.provider.api.LanguageSessionContext;
import dev.railroadide.railroad.ide.syntaxhighlighting.JsonSyntaxHighlighting;
import dev.railroadide.railroad.ide.syntaxhighlighting.RuleSyntaxHighlighting;
import dev.railroadide.railroad.ide.ui.codeeditor.CodeEditorConfig;
import dev.railroadide.railroad.ide.ui.codeeditor.CodeEditorPane;
import dev.railroadide.railroad.ide.ui.codeeditor.SyntaxHighlightingProvider;
import dev.railroadide.railroad.plugin.spi.dto.Project;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Edits a text format that needs only syntax highlighting, such as TOML, YAML or a Gradle script.
 */
public final class HighlightedTextLanguageSupport extends BaseLanguageSupport {
    /**
     * The built-in highlighted formats.
     */
    public static final List<HighlightedTextLanguageSupport> BUILT_INS = List.of(
        new HighlightedTextLanguageSupport("toml", "TOML", Set.of("toml"), Set.of(),
            RuleSyntaxHighlighting.TOML::computeHighlighting),
        new HighlightedTextLanguageSupport("properties", "Properties", Set.of("properties", "lang"), Set.of(),
            RuleSyntaxHighlighting.PROPERTIES::computeHighlighting),
        new HighlightedTextLanguageSupport("ini", "INI", Set.of("ini", "cfg", "conf"),
            Set.of(".editorconfig", ".gitconfig"), RuleSyntaxHighlighting.INI::computeHighlighting),
        new HighlightedTextLanguageSupport("yaml", "YAML", Set.of("yml", "yaml"), Set.of(),
            RuleSyntaxHighlighting.YAML::computeHighlighting),
        new HighlightedTextLanguageSupport("xml", "XML", Set.of("xml", "fxml", "svg", "pom", "html", "htm"),
            Set.of(), RuleSyntaxHighlighting.XML::computeHighlighting),
        new HighlightedTextLanguageSupport("gradle", "Gradle", Set.of("gradle"), Set.of(),
            RuleSyntaxHighlighting.GROOVY_AND_KOTLIN::computeHighlighting),
        new HighlightedTextLanguageSupport("kotlin", "Kotlin", Set.of("kts", "kt"), Set.of(),
            RuleSyntaxHighlighting.GROOVY_AND_KOTLIN::computeHighlighting),
        new HighlightedTextLanguageSupport("mcfunction", "Minecraft Function", Set.of("mcfunction"), Set.of(),
            RuleSyntaxHighlighting.MCFUNCTION::computeHighlighting),
        new HighlightedTextLanguageSupport("mcmeta", "Minecraft Metadata", Set.of("mcmeta"), Set.of(),
            JsonSyntaxHighlighting::computeHighlighting),
        new HighlightedTextLanguageSupport("accesswidener", "Access Widener", Set.of("accesswidener"), Set.of(),
            RuleSyntaxHighlighting.ACCESS_WIDENER::computeHighlighting),
        new HighlightedTextLanguageSupport("accesstransformer", "Access Transformer", Set.of(),
            Set.of("accesstransformer.cfg"), RuleSyntaxHighlighting.ACCESS_TRANSFORMER::computeHighlighting),
        new HighlightedTextLanguageSupport("css", "CSS", Set.of("css"), Set.of(),
            RuleSyntaxHighlighting.CSS::computeHighlighting),
        new HighlightedTextLanguageSupport("shellscript", "Shell Script", Set.of("sh", "bash"), Set.of("gradlew"),
            RuleSyntaxHighlighting.SHELL::computeHighlighting),
        new HighlightedTextLanguageSupport("batch", "Batch", Set.of("bat", "cmd"), Set.of(),
            RuleSyntaxHighlighting.BATCH::computeHighlighting),
        new HighlightedTextLanguageSupport("ignore", "Ignore File", Set.of("gitignore"),
            Set.of(".gitignore", ".gitattributes"), RuleSyntaxHighlighting.IGNORE::computeHighlighting));

    private final Set<String> fileNames;
    private final SyntaxHighlightingProvider highlighting;

    /**
     * Creates a highlighted format.
     *
     * @param languageId the stable language identifier
     * @param displayName the name shown to users
     * @param extensions the file extensions of the format
     * @param fileNames whole file names of the format, for files without a telling extension
     * @param highlighting computes the syntax styles of the text
     */
    public HighlightedTextLanguageSupport(
        String languageId,
        String displayName,
        Set<String> extensions,
        Set<String> fileNames,
        SyntaxHighlightingProvider highlighting
    ) {
        super(languageId, displayName, extensions);
        this.fileNames = Set.copyOf(fileNames);
        this.highlighting = highlighting;
    }

    @Override
    public LanguageMatcher matcher() {
        return LanguageMatcher.any(Stream.concat(
            fileExtensions().stream().map(LanguageMatcher::extension),
            fileNames.stream().map(LanguageMatcher::exactName)).toArray(LanguageMatcher[]::new));
    }

    @Override
    public Set<CapabilityKey<?>> supportedCapabilities() {
        return Set.of(LanguageCapabilities.HIGHLIGHTING);
    }

    @Override
    public LanguageSession openSession(LanguageSessionContext context) {
        return new LanguageSession(CapabilityRegistry.builder()
            .add(LanguageCapabilities.HIGHLIGHTING, highlighting).build());
    }

    @Override
    public EditorOpenView open(Project project, DocumentId documentId, Path file) {
        var editor = new HighlightedCodeEditorPane(project, documentId, file,
            CodeEditorConfig.fromLanguageSupport(project, file, this, highlighting));
        return new EditorOpenView(editor, editor, languageId());
    }

    private static final class HighlightedCodeEditorPane extends CodeEditorPane {
        private HighlightedCodeEditorPane(Project project, DocumentId documentId, Path file, CodeEditorConfig config) {
            super(project, documentId, file, config);
        }

        @Override
        protected boolean shouldRequestSignatureHelp(String text, int caret, boolean textChanged) {
            return false;
        }
    }
}
