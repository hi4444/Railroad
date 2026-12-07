package dev.railroadide.railroad.ide.projectexplorer;

import dev.railroadide.railroad.Services;
import dev.railroadide.railroad.ide.language.jvm.JvmSourceSets;
import dev.railroadide.railroad.ide.sst.document.api.DocumentStore;
import dev.railroadide.railroad.ide.sst.document.api.WorkspaceSnapshot;

import javax.lang.model.SourceVersion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Checks names and creates files, folders and Java packages for the project explorer's creation dialog.
 */
public final class FileCreation {
    private static final Set<String> SOURCE_LANGUAGES = Set.of("java", "kotlin", "groovy", "scala");
    private static final Set<String> RESERVED_WINDOWS_NAMES = Set.of("con", "prn", "aux", "nul", "com1", "com2", "com3",
        "com4", "com5", "com6", "com7", "com8", "com9", "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8",
        "lpt9");
    private static final Pattern RESOURCE_PATH = Pattern.compile("[a-z0-9_.-]+");
    private static final String DEFAULT_NAMESPACE = "example";

    private FileCreation() {
    }

    /**
     * Lists the templates offered for one kind of creation, the default first.
     *
     * @param type what the user asked to create
     * @return the templates to choose from
     */
    public static List<FileTemplate> templatesFor(FileCreateType type) {
        return switch (type) {
            case FILE -> List.of(FileTemplate.EMPTY_FILE, FileTemplate.TEXT, FileTemplate.MARKDOWN, FileTemplate.JSON,
                FileTemplate.PROPERTIES, FileTemplate.YAML, FileTemplate.TOML);
            case FOLDER -> List.of(FileTemplate.FOLDER, FileTemplate.PACKAGE);
            case PACKAGE -> List.of(FileTemplate.PACKAGE, FileTemplate.FOLDER);
            case JAVA_CLASS -> List.of(FileTemplate.JAVA_CLASS, FileTemplate.JAVA_INTERFACE, FileTemplate.JAVA_ENUM,
                FileTemplate.JAVA_RECORD, FileTemplate.JAVA_ANNOTATION, FileTemplate.JAVA_EXCEPTION);
            case JSON -> List.of(FileTemplate.JSON);
            case TXT -> List.of(FileTemplate.TEXT);
            case MINECRAFT_RESOURCE -> List.of(FileTemplate.ITEM_MODEL, FileTemplate.BLOCK_MODEL,
                FileTemplate.BLOCKSTATE, FileTemplate.SHAPED_RECIPE, FileTemplate.SHAPELESS_RECIPE,
                FileTemplate.BLOCK_LOOT_TABLE, FileTemplate.TAG, FileTemplate.LANGUAGE, FileTemplate.PACK_MCMETA);
        };
    }

    /**
     * Checks a typed name before anything is created.
     *
     * @param directory the folder the entry is created in
     * @param name the typed name
     * @param template what is being created
     * @return the translation key of the problem, or empty when the name can be used
     */
    public static Optional<String> validate(Path directory, String name, FileTemplate template) {
        String trimmed = name.strip();
        if (trimmed.isEmpty())
            return Optional.of("railroad.dialog.create_file.error.empty");

        List<String> segments = segments(trimmed, template);
        for (String segment : segments) {
            Optional<String> problem = validateSegment(segment);
            if (problem.isPresent())
                return problem;
        }

        if (template.kind() == FileTemplate.Kind.PACKAGE || template.kind() == FileTemplate.Kind.JAVA) {
            for (String segment : segments) {
                if (!SourceVersion.isIdentifier(segment) || SourceVersion.isKeyword(segment))
                    return Optional.of("railroad.dialog.create_file.error.java_name");
            }
        }

        if (template.kind() == FileTemplate.Kind.MINECRAFT) {
            for (String segment : segments) {
                if (!RESOURCE_PATH.matcher(segment).matches())
                    return Optional.of("railroad.dialog.create_file.error.resource_name");
            }
        }

        if (Files.exists(target(directory, trimmed, template)))
            return Optional.of("railroad.dialog.create_file.error.exists");

        return Optional.empty();
    }

    /**
     * Works out where an entry will be created.
     *
     * @param directory the folder the entry is created in
     * @param name the typed name, already checked with {@link #validate}
     * @param template what is being created
     * @return the path of the file or folder
     */
    public static Path target(Path directory, String name, FileTemplate template) {
        List<String> segments = segments(name.strip(), template);
        Path path = directory;
        for (int index = 0; index < segments.size() - 1; index++) {
            path = path.resolve(segments.get(index));
        }

        String last = segments.getLast();
        String extension = template.extension();
        if (!extension.isEmpty() && !last.toLowerCase(Locale.ROOT).endsWith("." + extension)) {
            last = last + "." + extension;
        }

        return path.resolve(last);
    }

    /**
     * Creates the entry with its starting content.
     *
     * @param directory the folder the entry is created in
     * @param name the typed name, already checked with {@link #validate}
     * @param template what is being created
     * @return the created file or folder
     * @throws IOException if the entry cannot be written
     */
    public static Path create(Path directory, String name, FileTemplate template) throws IOException {
        Path target = target(directory, name, template);
        if (template.kind() == FileTemplate.Kind.FOLDER || template.kind() == FileTemplate.Kind.PACKAGE)
            return Files.createDirectories(target);

        Files.createDirectories(target.getParent());
        Files.writeString(Files.createFile(target), content(target, template));
        return target;
    }

    /**
     * Fills in a template's starting content for a file at the given path.
     *
     * @param file the file being created
     * @param template what is being created
     * @return the content to write
     */
    public static String content(Path file, FileTemplate template) {
        String fileName = file.getFileName().toString();
        String extension = template.extension();
        String baseName = !extension.isEmpty() && fileName.toLowerCase(Locale.ROOT).endsWith("." + extension)
            ? fileName.substring(0, fileName.length() - extension.length() - 1)
            : fileName;
        String body = template.content().replace("${name}", baseName).replace("${namespace}",
            minecraftNamespace(file.getParent()));
        if (template.kind() != FileTemplate.Kind.JAVA)
            return body;

        String packageName = javaPackage(file.getParent());
        return packageName.isEmpty() ? body : "package " + packageName + ";\n\n" + body;
    }

    /**
     * Works out the Java package of a folder from the source root above it: a source root configured by the build when
     * the project has been imported, otherwise the nearest {@code src/<set>/java} folder.
     *
     * @param directory the folder
     * @return the dotted package name, or an empty string outside a source root or for the default package
     */
    public static String javaPackage(Path directory) {
        Optional<Path> configured = Services.IDE_STATE.getDocumentStore().map(DocumentStore::capture)
            .map(WorkspaceSnapshot::configuration)
            .flatMap(configuration -> JvmSourceSets.relativeSourcePath(configuration, directory));
        if (configured.isPresent()) {
            List<String> packageSegments = new ArrayList<>();
            configured.get().forEach(segment -> packageSegments.add(segment.toString()));
            return packageName(packageSegments);
        }

        List<String> segments = new ArrayList<>();
        directory.normalize().forEach(segment -> segments.add(segment.toString()));
        for (int index = segments.size() - 1; index >= 2; index--) {
            if (SOURCE_LANGUAGES.contains(segments.get(index)) && segments.get(index - 2).equals("src"))
                return packageName(segments.subList(index + 1, segments.size()));
        }

        return "";
    }

    private static String packageName(List<String> segments) {
        List<String> parts = segments.stream().filter(segment -> !segment.isEmpty()).toList();
        for (String part : parts) {
            if (!SourceVersion.isIdentifier(part) || SourceVersion.isKeyword(part))
                return "";
        }

        return String.join(".", parts);
    }

    /**
     * Works out the Minecraft namespace of a folder from the {@code assets} or {@code data} folder above it.
     *
     * @param directory the folder
     * @return the namespace, or {@code example} outside a resource or data pack
     */
    public static String minecraftNamespace(Path directory) {
        List<String> segments = new ArrayList<>();
        directory.normalize().forEach(segment -> segments.add(segment.toString()));
        for (int index = segments.size() - 2; index >= 0; index--) {
            String segment = segments.get(index);
            if ((segment.equals("assets") || segment.equals("data"))
                && RESOURCE_PATH.matcher(segments.get(index + 1)).matches())
                return segments.get(index + 1);
        }

        return DEFAULT_NAMESPACE;
    }

    private static List<String> segments(String name, FileTemplate template) {
        return switch (template.kind()) {
            case PACKAGE -> List.of(name.split("[./\\\\]", -1));
            case JAVA -> List.of(stripJavaExtension(name).split("[./\\\\]", -1));
            default -> List.of(name.split("[/\\\\]", -1));
        };
    }

    private static String stripJavaExtension(String name) {
        return name.toLowerCase(Locale.ROOT).endsWith(".java")
            ? name.substring(0, name.length() - ".java".length())
            : name;
    }

    private static Optional<String> validateSegment(String segment) {
        if (segment.isEmpty() || segment.equals(".") || segment.equals(".."))
            return Optional.of("railroad.dialog.create_file.error.invalid");

        for (char character : segment.toCharArray()) {
            if (character < 32 || "<>:\"|?*".indexOf(character) >= 0)
                return Optional.of("railroad.dialog.create_file.error.invalid");
        }

        if (segment.endsWith(".") || segment.endsWith(" ") || segment.startsWith(" "))
            return Optional.of("railroad.dialog.create_file.error.invalid");

        int dot = segment.indexOf('.');
        String base = (dot < 0 ? segment : segment.substring(0, dot)).toLowerCase(Locale.ROOT);
        if (RESERVED_WINDOWS_NAMES.contains(base))
            return Optional.of("railroad.dialog.create_file.error.reserved");

        return Optional.empty();
    }
}
