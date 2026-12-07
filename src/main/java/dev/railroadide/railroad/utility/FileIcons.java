package dev.railroadide.railroad.utility;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.devicons.Devicons;
import org.kordamp.ikonli.fontawesome6.FontAwesomeRegular;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Picks the icon of a file from its name. Each icon carries the style classes {@code file-icon} and
 * {@code file-icon-<kind>}, which give every kind of file its own colour.
 */
public final class FileIcons {
    private FileIcons() {
    }

    /**
     * Kinds of files that have their own icon.
     */
    public enum Kind {
        /**
         * A directory.
         */
        FOLDER(FontAwesomeRegular.FOLDER),
        /**
         * Java source.
         */
        JAVA(Devicons.JAVA),
        /**
         * A compiled class.
         */
        CLASS(FontAwesomeSolid.COFFEE),
        /**
         * A Java or other archive.
         */
        ARCHIVE(FontAwesomeRegular.FILE_ARCHIVE),
        /**
         * A Gradle or Groovy script.
         */
        GRADLE(Devicons.GROOVY),
        /**
         * Kotlin source or a Kotlin Gradle script.
         */
        KOTLIN(FontAwesomeSolid.FILE_CODE),
        /**
         * A Mixin configuration.
         */
        MIXINS(FontAwesomeSolid.PUZZLE_PIECE),
        /**
         * A music sequence.
         */
        MUSIC(FontAwesomeSolid.MUSIC),
        /**
         * JSON or Minecraft metadata.
         */
        JSON(FontAwesomeSolid.CODE),
        /**
         * TOML, properties, YAML, INI and other configuration.
         */
        CONFIG(FontAwesomeSolid.SLIDERS_H),
        /**
         * A Minecraft language file.
         */
        LANG(FontAwesomeSolid.LANGUAGE),
        /**
         * NBT data, structures, schematics and region files.
         */
        NBT(FontAwesomeSolid.DATABASE),
        /**
         * A Minecraft function.
         */
        MCFUNCTION(FontAwesomeSolid.CUBES),
        /**
         * An access widener or access transformer.
         */
        ACCESS(FontAwesomeSolid.KEY),
        /**
         * An image.
         */
        IMAGE(FontAwesomeSolid.FILE_IMAGE),
        /**
         * An audio file.
         */
        AUDIO(FontAwesomeSolid.FILE_AUDIO),
        /**
         * A video file.
         */
        VIDEO(FontAwesomeRegular.FILE_VIDEO),
        /**
         * Markdown.
         */
        MARKDOWN(Devicons.MARKDOWN),
        /**
         * XML, FXML or HTML.
         */
        MARKUP(Devicons.HTML5),
        /**
         * A style sheet.
         */
        CSS(Devicons.CSS3),
        /**
         * A shell or batch script.
         */
        SCRIPT(Devicons.TERMINAL),
        /**
         * A Git configuration file.
         */
        GIT(Devicons.GIT),
        /**
         * A licence.
         */
        LICENSE(FontAwesomeSolid.BALANCE_SCALE),
        /**
         * A PDF document.
         */
        PDF(FontAwesomeRegular.FILE_PDF),
        /**
         * Source code in another language.
         */
        CODE(FontAwesomeRegular.FILE_CODE),
        /**
         * Plain text or any other file.
         */
        TEXT(FontAwesomeRegular.FILE_ALT);

        private final Ikon icon;

        Kind(Ikon icon) {
            this.icon = icon;
        }

        /**
         * Returns the icon of this kind.
         *
         * @return the icon
         */
        public Ikon icon() {
            return icon;
        }

        /**
         * Returns the style class that colours this kind.
         *
         * @return the style class, such as {@code file-icon-java}
         */
        public String styleClass() {
            return "file-icon-" + name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * Creates the icon of a file or directory.
     *
     * @param path the file or directory
     * @return a new icon
     */
    public static FontIcon icon(Path path) {
        Path fileName = path.getFileName();
        Kind kind = Files.isDirectory(path) ? Kind.FOLDER : kind(fileName == null ? "" : fileName.toString());
        var icon = new FontIcon(kind.icon());
        icon.getStyleClass().addAll("file-icon", kind.styleClass());
        return icon;
    }

    /**
     * Finds the kind of a file from its name.
     *
     * @param fileName the file name, without directories
     * @return the kind of the file
     */
    public static Kind kind(String fileName) {
        String name = fileName.toLowerCase(Locale.ROOT);
        if (name.endsWith(".music.json"))
            return Kind.MUSIC;

        if (name.endsWith(".mixins.json") || name.startsWith("mixins.") && name.endsWith(".json"))
            return Kind.MIXINS;

        if (name.equals("accesstransformer.cfg") || name.endsWith("_at.cfg"))
            return Kind.ACCESS;

        if (name.equals("gradlew"))
            return Kind.SCRIPT;

        if (name.startsWith("license") || name.startsWith("licence"))
            return Kind.LICENSE;

        if (name.equals(".gitignore") || name.equals(".gitattributes") || name.equals(".gitmodules"))
            return Kind.GIT;

        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1);
        return switch (extension) {
            case "java" -> Kind.JAVA;
            case "class" -> Kind.CLASS;
            case "jar", "zip", "rar", "7z", "tar", "gz", "xz", "bz2" -> Kind.ARCHIVE;
            case "gradle", "groovy" -> Kind.GRADLE;
            case "kt", "kts" -> Kind.KOTLIN;
            case "json", "json5", "mcmeta" -> Kind.JSON;
            case "toml", "properties", "yml", "yaml", "ini", "cfg", "conf", "editorconfig" -> Kind.CONFIG;
            case "lang" -> Kind.LANG;
            case "nbt", "snbt", "dat", "dat_old", "schem", "schematic", "litematic", "mca", "mcr", "mcc" -> Kind.NBT;
            case "mcfunction" -> Kind.MCFUNCTION;
            case "accesswidener" -> Kind.ACCESS;
            case "png", "jpg", "jpeg", "gif", "bmp", "webp", "svg", "ico" -> Kind.IMAGE;
            case "mp3", "wav", "flac", "ogg", "m4a", "wma", "aac", "nbs" -> Kind.AUDIO;
            case "mp4", "webm", "avi", "mov", "flv", "wmv", "mkv" -> Kind.VIDEO;
            case "md", "markdown" -> Kind.MARKDOWN;
            case "xml", "fxml", "html", "htm", "pom" -> Kind.MARKUP;
            case "css", "scss", "less" -> Kind.CSS;
            case "sh", "bash", "bat", "cmd", "ps1" -> Kind.SCRIPT;
            case "pdf" -> Kind.PDF;
            case "js", "ts", "py", "c", "cpp", "h", "hpp", "cs", "php", "rb", "go", "rs", "swift", "dart" -> Kind.CODE;
            default -> Kind.TEXT;
        };
    }
}
