package dev.railroadide.railroad.ide.syntaxhighlighting;

import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Highlights text with an ordered list of regular-expression rules. At each position the first rule that matches
 * wins, so rules for comments and strings come before rules for the words that may appear inside them.
 * <p>
 * Patterns are compiled in multiline mode, so {@code ^} and {@code $} match at line boundaries.
 */
public final class RuleSyntaxHighlighting {
    private static final String NUMBER = "(?<![\\w.])[+-]?(?:0[xX][0-9a-fA-F_]+|\\d[\\d_]*(?:\\.\\d[\\d_]*)?"
        + "(?:[eE][+-]?\\d+)?)(?![\\w.])";
    private static final String DOUBLE_QUOTED = "\"(?:\\\\.|[^\"\\\\\\n])*\"";
    private static final String SINGLE_QUOTED = "'(?:\\\\.|[^'\\\\\\n])*'";

    /**
     * TOML, used by {@code mods.toml} and {@code neoforge.mods.toml}.
     */
    public static final RuleSyntaxHighlighting TOML = new RuleSyntaxHighlighting(
        new Rule("comment", "#[^\\n]*"),
        new Rule("string", "\"\"\"[\\s\\S]*?\"\"\"|'''[\\s\\S]*?'''"),
        new Rule("type", "^[ \\t]*\\[\\[?[^\\]\\n]*\\]\\]?"),
        new Rule("name", "[A-Za-z0-9_.\\-]+(?=[ \\t]*=)|" + DOUBLE_QUOTED + "(?=[ \\t]*=)"),
        new Rule("string", DOUBLE_QUOTED + "|'[^'\\n]*'"),
        new Rule("keyword", "\\b(?:true|false|inf|nan)\\b"),
        new Rule("constant", "\\b\\d{4}-\\d{2}-\\d{2}(?:[T ]\\d{2}:\\d{2}(?::\\d{2}(?:\\.\\d+)?)?"
            + "(?:Z|[+-]\\d{2}:\\d{2})?)?"),
        new Rule("number", NUMBER));

    /**
     * Java properties files and Minecraft {@code .lang} files.
     */
    public static final RuleSyntaxHighlighting PROPERTIES = new RuleSyntaxHighlighting(
        new Rule("comment", "^[ \\t]*[#!][^\\n]*"),
        new Rule("name", "^[ \\t]*[^=:\\s#!][^=:\\n]*?(?=[ \\t]*[=:])"),
        new Rule("variable", "\\$\\{[^}\\n]*\\}"),
        new Rule("escape", "§[0-9a-fk-orA-FK-OR]|%(?:\\d+\\$)?[sdf]|\\\\[nt\\\\u]"),
        new Rule("keyword", "\\b(?:true|false)\\b"),
        new Rule("number", NUMBER));

    /**
     * INI-style files such as {@code .editorconfig} and old Forge {@code .cfg} configs.
     */
    public static final RuleSyntaxHighlighting INI = new RuleSyntaxHighlighting(
        new Rule("comment", "^[ \\t]*[#;][^\\n]*"),
        new Rule("type", "^[ \\t]*\\[[^\\]\\n]*\\]"),
        new Rule("name", "^[ \\t]*[^=\\n\\[#;{}]+?(?=[ \\t]*[=:{])"),
        new Rule("string", DOUBLE_QUOTED),
        new Rule("keyword", "\\b(?:true|false)\\b"),
        new Rule("number", NUMBER));

    /**
     * YAML.
     */
    public static final RuleSyntaxHighlighting YAML = new RuleSyntaxHighlighting(
        new Rule("comment", "(?:^|(?<=\\s))#[^\\n]*"),
        new Rule("keyword", "^(?:---|\\.\\.\\.)"),
        new Rule("string", DOUBLE_QUOTED + "|'(?:''|[^'\\n])*'"),
        new Rule("name", "[\\w.\\-/]+(?=:(?:[ \\t]|$))"),
        new Rule("variable", "[&*][\\w\\-]+"),
        new Rule("annotation", "![\\w!/]*"),
        new Rule("keyword", "\\b(?:true|false|yes|no|on|off|null)\\b|~"),
        new Rule("number", NUMBER));

    /**
     * XML, including FXML and SVG.
     */
    public static final RuleSyntaxHighlighting XML = new RuleSyntaxHighlighting(
        new Rule("comment", "<!--[\\s\\S]*?-->"),
        new Rule("string", "<!\\[CDATA\\[[\\s\\S]*?\\]\\]>"),
        new Rule("annotation", "<\\?[\\s\\S]*?\\?>"),
        new Rule("keyword", "<![A-Za-z][^>]*>"),
        new Rule("type", "(?<=</?)[\\w:.\\-]+"),
        new Rule("field", "[\\w:.\\-]+(?=\\s*=\\s*[\"'])"),
        new Rule("string", "(?<==\\s{0,3})(?:\"[^\"]*\"|'[^']*')"),
        new Rule("constant", "&[#\\w]+;"),
        new Rule("operator", "</?|/?>"));

    /**
     * Groovy and Kotlin, including Gradle build scripts.
     */
    public static final RuleSyntaxHighlighting GROOVY_AND_KOTLIN = new RuleSyntaxHighlighting(
        new Rule("comment", "//[^\\n]*|/\\*[\\s\\S]*?\\*/"),
        new Rule("string", "\"\"\"[\\s\\S]*?\"\"\"|'''[\\s\\S]*?'''|" + DOUBLE_QUOTED + "|" + SINGLE_QUOTED),
        new Rule("annotation", "@\\w+"),
        new Rule("keyword", "\\b(?:abstract|as|boolean|break|by|byte|case|catch|char|class|companion|const|continue"
            + "|data|def|default|do|double|else|enum|extends|false|final|finally|float|for|fun|if|implements|import"
            + "|in|int|interface|internal|is|lateinit|long|new|null|object|open|override|package|private|protected"
            + "|public|return|sealed|short|static|super|switch|this|throw|true|try|typealias|val|var|void|when"
            + "|while)\\b"),
        new Rule("method", "\\b[a-zA-Z_]\\w*(?=\\s*[({])"),
        new Rule("number", NUMBER));

    /**
     * Minecraft function files.
     */
    public static final RuleSyntaxHighlighting MCFUNCTION = new RuleSyntaxHighlighting(
        new Rule("comment", "^[ \\t]*#[^\\n]*"),
        new Rule("string", DOUBLE_QUOTED + "|" + SINGLE_QUOTED),
        new Rule("keyword", "^[ \\t]*\\$?[a-z_]+|(?<=\\brun )[a-z_]+"),
        new Rule("annotation", "@[aeprsn](?:\\[[^\\]\\n]*\\])?"),
        new Rule("type", "#?\\b[a-z0-9_.\\-]+:[a-z0-9_./\\-]+"),
        new Rule("variable", "\\$\\([\\w]+\\)"),
        new Rule("number", "[~^]-?\\d*\\.?\\d*|" + NUMBER));

    /**
     * Fabric access wideners.
     */
    public static final RuleSyntaxHighlighting ACCESS_WIDENER = new RuleSyntaxHighlighting(
        new Rule("comment", "#[^\\n]*"),
        new Rule("keyword", "\\b(?:accessWidener|accessible|extendable|mutable|transitive-accessible"
            + "|transitive-extendable|transitive-mutable|class|method|field|named|intermediary|official"
            + "|v\\d)\\b"),
        new Rule("type", "\\([^)\\n]*\\)[\\w/$;\\[]*|\\bL[\\w/$]+;|\\b[\\w$]+(?:/[\\w$]+)+"));

    /**
     * Forge and NeoForge access transformers.
     */
    public static final RuleSyntaxHighlighting ACCESS_TRANSFORMER = new RuleSyntaxHighlighting(
        new Rule("comment", "#[^\\n]*"),
        new Rule("keyword", "\\b(?:public|protected|private|default)(?:[-+]f)?(?=\\s)"),
        new Rule("type", "\\([^)\\n]*\\)[\\w/$;\\[]*|\\b[\\w$]+(?:\\.[\\w$]+)+"),
        new Rule("method", "\\b[\\w$<>]+(?=\\()"));

    /**
     * Cascading style sheets.
     */
    public static final RuleSyntaxHighlighting CSS = new RuleSyntaxHighlighting(
        new Rule("comment", "/\\*[\\s\\S]*?\\*/"),
        new Rule("string", DOUBLE_QUOTED + "|" + SINGLE_QUOTED),
        new Rule("annotation", "@[\\w-]+"),
        new Rule("field", "-?[\\w-]+(?=\\s*:[^{};]*;)"),
        new Rule("constant", "#[0-9a-fA-F]{3,8}\\b"),
        new Rule("keyword", "!important\\b"),
        new Rule("type", "[.#][\\w-]+|:{1,2}[\\w-]+"),
        new Rule("number", "-?\\d*\\.?\\d+(?:px|em|rem|%|s|ms|deg|pt|vh|vw)?\\b"));

    /**
     * POSIX shell scripts, such as {@code gradlew}.
     */
    public static final RuleSyntaxHighlighting SHELL = new RuleSyntaxHighlighting(
        new Rule("comment", "(?:^|(?<=\\s))#[^\\n]*"),
        new Rule("string", DOUBLE_QUOTED + "|'[^']*'"),
        new Rule("variable", "\\$\\{[^}\\n]*\\}|\\$[\\w@#?$!*-]"),
        new Rule("keyword", "\\b(?:if|then|else|elif|fi|for|while|until|do|done|case|esac|in|function|return"
            + "|export|local|readonly|exit|echo|set|unset|shift|source|eval|exec)\\b"),
        new Rule("number", NUMBER));

    /**
     * Windows batch files, such as {@code gradlew.bat}.
     */
    public static final RuleSyntaxHighlighting BATCH = new RuleSyntaxHighlighting(
        new Rule("comment", "(?i)^[ \\t]*(?:@?rem\\b|::)[^\\n]*"),
        new Rule("method", "^:\\w+"),
        new Rule("string", DOUBLE_QUOTED),
        new Rule("variable", "%[\\w~:,=-]+%|%%?~?\\w|![\\w]+!"),
        new Rule("keyword", "(?i)\\b(?:if|else|for|in|do|goto|call|set|setlocal|endlocal|echo|exit|not|exist"
            + "|defined|errorlevel|off|on|shift|pushd|popd)\\b"),
        new Rule("number", NUMBER));

    /**
     * Git ignore files.
     */
    public static final RuleSyntaxHighlighting IGNORE = new RuleSyntaxHighlighting(
        new Rule("comment", "^[ \\t]*#[^\\n]*"),
        new Rule("keyword", "^!"),
        new Rule("operator", "\\*\\*?|\\?|/$"));

    private final List<String> styles;
    private final Pattern pattern;

    /**
     * Combines rules into one highlighter.
     *
     * @param rules the rules, highest priority first
     */
    public RuleSyntaxHighlighting(Rule... rules) {
        List<String> styles = new ArrayList<>();
        var combined = new StringBuilder();
        for (int index = 0; index < rules.length; index++) {
            if (index > 0) {
                combined.append('|');
            }

            combined.append("(?<rule").append(index).append('>').append(rules[index].regex()).append(')');
            styles.add(rules[index].style());
        }

        this.styles = List.copyOf(styles);
        this.pattern = Pattern.compile(combined.toString(), Pattern.MULTILINE);
    }

    /**
     * Computes editor style spans for the supplied text.
     *
     * @param text the text to highlight
     * @return style spans holding one syntax CSS class for each highlighted range
     */
    public StyleSpans<Collection<String>> computeHighlighting(String text) {
        Matcher matcher = pattern.matcher(text);
        var spans = new StyleSpansBuilder<Collection<String>>();
        int previousEnd = 0;
        while (matcher.find()) {
            if (matcher.end() == matcher.start())
                continue;

            spans.add(Collections.emptyList(), matcher.start() - previousEnd);
            spans.add(Collections.singleton(style(matcher)), matcher.end() - matcher.start());
            previousEnd = matcher.end();
        }

        spans.add(Collections.emptyList(), text.length() - previousEnd);
        return spans.create();
    }

    private String style(Matcher matcher) {
        for (int index = 0; index < styles.size(); index++) {
            if (matcher.start("rule" + index) >= 0)
                return styles.get(index);
        }

        return "";
    }

    /**
     * One highlighting rule.
     *
     * @param style the CSS class given to matching text
     * @param regex the pattern matching the text; it must not contain named groups
     */
    public record Rule(String style, String regex) {
    }
}
