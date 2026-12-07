package dev.railroadide.railroad.project.onboarding.creation.step;

import dev.railroadide.railroad.project.License;
import dev.railroadide.railroad.project.LicenseRegistry;
import dev.railroadide.railroad.project.MappingChannelRegistry;
import dev.railroadide.railroad.project.ProjectContext;
import dev.railroadide.railroad.project.ProjectData;
import dev.railroadide.railroad.project.ProjectType;
import dev.railroadide.railroad.project.ProjectTypeRegistry;
import dev.railroadide.railroad.project.creation.CreationStep;
import dev.railroadide.railroad.project.creation.ProgressReporter;
import dev.railroadide.railroad.project.creation.service.FilesService;
import dev.railroadide.railroad.project.minecraft.MappingChannel;
import dev.railroadide.railroad.project.onboarding.creation.StarterProjectRewriter;
import dev.railroadide.railroad.project.onboarding.keys.FabricProjectKeys;
import dev.railroadide.railroad.project.onboarding.keys.ForgeProjectKeys;
import dev.railroadide.railroad.project.onboarding.keys.MavenProjectKeys;
import dev.railroadide.railroad.project.onboarding.keys.MinecraftProjectKeys;
import dev.railroadide.railroad.switchboard.pojo.FabricLoaderVersion;
import dev.railroadide.railroad.switchboard.pojo.MinecraftVersion;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Turns a freshly unpacked starter project into the user's mod: moves the example package to the user's package,
 * renames the example main class, mod id and mod name everywhere, and fills in the build settings chosen during
 * onboarding.
 *
 * @param files service used to move, read and write project files
 */
public record CustomizeStarterProjectStep(FilesService files) implements CreationStep {
    private static final Set<String> TEXT_EXTENSIONS = Set.of("java", "json", "json5", "toml", "gradle", "kts",
        "properties", "mcmeta");
    private static final Set<String> SKIPPED_FOLDERS = Set.of(".git", ".gradle", "build", "run", "gradle");
    private static final Pattern PACKAGE_DECLARATION = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;");
    private static final String MOVE_FOLDER = ".railroad-move";

    @Override
    public String id() {
        return "railroad:customize_starter_project";
    }

    @Override
    public String translationKey() {
        return "railroad.project.creation.task.customize_starter_project";
    }

    @Override
    public void run(ProjectContext ctx, ProgressReporter reporter) throws Exception {
        ProjectData data = ctx.data();
        ProjectType type = data.get(ProjectData.DefaultKeys.TYPE, ProjectType.class);
        if (type == null)
            throw new IllegalStateException("Project type not set in project data");

        Path projectDir = ctx.projectDir();
        String modId = data.getAsString(MinecraftProjectKeys.MOD_ID);
        String newPackage = data.getAsString(MavenProjectKeys.GROUP_ID) + "." + modId;
        String oldPackage = findStarterPackage(projectDir);
        var rewriter = new StarterProjectRewriter(oldPackage, newPackage,
            data.getAsString(MinecraftProjectKeys.MAIN_CLASS), modId, data.getAsString(MinecraftProjectKeys.MOD_NAME));

        if (type.equals(ProjectTypeRegistry.FABRIC) && !data.getAsBoolean(FabricProjectKeys.SPLIT_SOURCES, false)) {
            reporter.info("Removing the client source set...");
            Path client = projectDir.resolve("src/client");
            if (files.exists(client)) {
                files.deleteDirectory(client);
            }
        }

        reporter.info("Moving " + oldPackage + " to " + newPackage + "...");
        movePackage(projectDir, oldPackage, newPackage);
        reporter.info("Renaming example files...");
        renameFiles(projectDir.resolve("src"), rewriter);
        reporter.info("Renaming the example mod in the sources...");
        for (Path file : textFiles(projectDir)) {
            String content = files.readString(file);
            String rewritten = rewriter.rewrite(content);
            if (!rewritten.equals(content)) {
                files.writeString(file, rewritten);
            }
        }

        reporter.info("Applying the build settings...");
        Path properties = projectDir.resolve("gradle.properties");
        if (files.exists(properties)) {
            files.writeString(properties, customizeProperties(files.readString(properties), type, data));
        }

        Path buildScript = projectDir.resolve("build.gradle");
        if (files.exists(buildScript)) {
            files.writeString(buildScript, customizeBuildScript(files.readString(buildScript), type, data));
        }
    }

    /**
     * Fills in a starter's {@code gradle.properties} with the chosen versions and mod details. Only keys that the
     * starter already has are changed.
     *
     * @param properties the file contents
     * @param type the loader
     * @param data the choices made during onboarding
     * @return the changed contents
     */
    public static String customizeProperties(String properties, ProjectType type, ProjectData data) {
        String modId = data.getAsString(MinecraftProjectKeys.MOD_ID);
        String groupId = data.getAsString(MavenProjectKeys.GROUP_ID);
        String version = data.getAsString(MavenProjectKeys.VERSION, "1.0.0");
        MinecraftVersion minecraftVersion = data.get(MinecraftProjectKeys.MINECRAFT_VERSION, MinecraftVersion.class);
        String mappingVersion = data.getAsString(MinecraftProjectKeys.MAPPING_VERSION, null);
        MappingChannel channel = mappingChannel(type, data);

        Map<String, String> values = new LinkedHashMap<>();
        values.put("mod_id", modId);
        values.put("mod_name", data.getAsString(MinecraftProjectKeys.MOD_NAME));
        values.put("mod_license", license(data));
        values.put("mod_version", version);
        values.put("version", version);
        values.put("mod_group_id", groupId);
        values.put("maven_group", groupId);
        values.put("group", groupId);
        values.put("archives_base_name", data.getAsString(MavenProjectKeys.ARTIFACT_ID, modId));
        authors(data).ifPresent(authors -> values.put("mod_authors", authors));
        if (minecraftVersion != null) {
            values.put("minecraft_version", minecraftVersion.id());
        }

        if (type.equals(ProjectTypeRegistry.FABRIC)) {
            FabricLoaderVersion loader = data.get(FabricProjectKeys.FABRIC_LOADER_VERSION, FabricLoaderVersion.class);
            if (loader != null) {
                values.put("loader_version", loader.version());
            }

            if (data.contains(FabricProjectKeys.FABRIC_API_VERSION)) {
                values.put("fabric_version", data.getAsString(FabricProjectKeys.FABRIC_API_VERSION));
                values.put("fabric_api_version", data.getAsString(FabricProjectKeys.FABRIC_API_VERSION));
            }

            if (channel == MappingChannelRegistry.YARN && mappingVersion != null) {
                values.put("yarn_mappings", mappingVersion);
            }
        } else if (type.equals(ProjectTypeRegistry.FORGE)) {
            String forgeVersion = data.getAsString(ForgeProjectKeys.FORGE_VERSION, null);
            if (forgeVersion != null && minecraftVersion != null) {
                values.put("forge_version", forgeVersion.replaceFirst("^" + Pattern.quote(minecraftVersion.id())
                    + "-", ""));
            }

            values.put("mapping_channel", forgeMappingChannel(channel));
            if (mappingVersion != null) {
                values.put("mapping_version", forgeMappingVersion(channel, mappingVersion, minecraftVersion));
            }
        } else if (type.equals(ProjectTypeRegistry.NEOFORGE)) {
            if (data.contains(ForgeProjectKeys.FORGE_VERSION)) {
                values.put("neo_version", data.getAsString(ForgeProjectKeys.FORGE_VERSION, null));
            }

            if (channel == MappingChannelRegistry.PARCHMENT && mappingVersion != null && minecraftVersion != null) {
                values.put("parchment_mappings_version", mappingVersion);
                values.put("parchment_minecraft_version", minecraftVersion.id());
            }
        }

        String result = properties;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (entry.getValue() != null) {
                result = StarterProjectRewriter.setExistingProperty(result, entry.getKey(), entry.getValue());
            }
        }

        return result;
    }

    /**
     * Fills in a starter's {@code build.gradle} with the chosen versions, mappings and options.
     *
     * @param buildScript the build script
     * @param type the loader
     * @param data the choices made during onboarding
     * @return the changed build script
     */
    public static String customizeBuildScript(String buildScript, ProjectType type, ProjectData data) {
        String result = StarterProjectRewriter.setStringAssignment(buildScript, "group",
            data.getAsString(MavenProjectKeys.GROUP_ID));
        result = StarterProjectRewriter.setStringAssignment(result, "version",
            data.getAsString(MavenProjectKeys.VERSION, "1.0.0"));
        MappingChannel channel = mappingChannel(type, data);
        String mappingVersion = data.getAsString(MinecraftProjectKeys.MAPPING_VERSION, null);
        MinecraftVersion minecraftVersion = data.get(MinecraftProjectKeys.MINECRAFT_VERSION, MinecraftVersion.class);
        if (type.equals(ProjectTypeRegistry.FABRIC)) {
            if (channel != MappingChannelRegistry.YARN) {
                result = StarterProjectRewriter.useOfficialFabricMappings(result,
                    channel == MappingChannelRegistry.PARCHMENT ? mappingVersion : null);
            }

            if (!data.getAsBoolean(FabricProjectKeys.SPLIT_SOURCES, false)) {
                result = StarterProjectRewriter.removeFabricSplitSources(result);
            }
        } else if (type.equals(ProjectTypeRegistry.FORGE)) {
            String forgeVersion = data.getAsString(ForgeProjectKeys.FORGE_VERSION, null);
            if (forgeVersion != null) {
                result = StarterProjectRewriter.setForgeDependency(result, forgeVersion);
            }

            if (mappingVersion != null) {
                result = StarterProjectRewriter.setForgeMappings(result, forgeMappingChannel(channel),
                    forgeMappingVersion(channel, mappingVersion, minecraftVersion));
            }

            if (data.getAsBoolean(ForgeProjectKeys.USE_ACCESS_TRANSFORMER, false)) {
                result = StarterProjectRewriter.enableForgeAccessTransformer(result);
            }
        } else if (type.equals(ProjectTypeRegistry.NEOFORGE) && channel != MappingChannelRegistry.PARCHMENT) {
            result = StarterProjectRewriter.removeNeoforgeParchment(result);
        }

        return result;
    }

    /**
     * Returns the license chosen during onboarding as an SPDX id or the custom text.
     *
     * @param data the choices made during onboarding
     * @return the license
     */
    public static String license(ProjectData data) {
        License license = data.getOrDefault(ProjectData.DefaultKeys.LICENSE, LicenseRegistry.LGPL, License.class);
        return license == LicenseRegistry.CUSTOM
            ? data.getAsString(ProjectData.DefaultKeys.LICENSE_CUSTOM)
            : license.getSpdxId();
    }

    /**
     * Returns the authors entered during onboarding.
     *
     * @param data the choices made during onboarding
     * @return the authors, or empty when none were entered
     */
    public static Optional<String> authors(ProjectData data) {
        return Optional.ofNullable(data.getAsString(ProjectData.DefaultKeys.AUTHOR, null))
            .filter(authors -> !authors.isBlank());
    }

    private static MappingChannel mappingChannel(ProjectType type, ProjectData data) {
        return data.getOrDefault(MinecraftProjectKeys.MAPPING_CHANNEL,
            MappingChannelRegistry.defaultFor(type), MappingChannel.class);
    }

    private static String forgeMappingChannel(MappingChannel channel) {
        return channel == MappingChannelRegistry.PARCHMENT ? "parchment" : "official";
    }

    private static String forgeMappingVersion(
        MappingChannel channel,
        String mappingVersion,
        MinecraftVersion minecraftVersion
    ) {
        if (channel == MappingChannelRegistry.PARCHMENT && minecraftVersion != null
            && !mappingVersion.endsWith("-" + minecraftVersion.id()))
            return mappingVersion + "-" + minecraftVersion.id();

        return mappingVersion;
    }

    private String findStarterPackage(Path projectDir) throws IOException {
        Path sources = projectDir.resolve("src");
        try (Stream<Path> walk = Files.walk(sources)) {
            Optional<Path> mainClass = walk
                .filter(path -> path.getFileName().toString()
                    .equals(StarterProjectRewriter.EXAMPLE_MAIN_CLASS + ".java"))
                .findFirst();
            if (mainClass.isEmpty())
                throw new IllegalStateException(
                    "The starter project has no " + StarterProjectRewriter.EXAMPLE_MAIN_CLASS
                        + " class to rename");

            Matcher matcher = PACKAGE_DECLARATION.matcher(files.readString(mainClass.get()));
            if (!matcher.find())
                throw new IllegalStateException("The starter's main class has no package declaration");

            return matcher.group(1);
        }
    }

    private void movePackage(Path projectDir, String oldPackage, String newPackage) throws IOException {
        if (oldPackage.equals(newPackage))
            return;

        Path sources = projectDir.resolve("src");
        List<Path> javaRoots;
        try (Stream<Path> sets = Files.list(sources)) {
            javaRoots = sets.map(set -> set.resolve("java")).filter(Files::isDirectory).toList();
        }

        for (Path javaRoot : javaRoots) {
            Path oldFolder = javaRoot.resolve(oldPackage.replace('.', '/'));
            if (!files.exists(oldFolder))
                continue;

            Path moving = javaRoot.resolve(MOVE_FOLDER);
            files.move(oldFolder, moving);
            deleteEmptyParents(oldFolder.getParent(), javaRoot);
            Path newFolder = javaRoot.resolve(newPackage.replace('.', '/'));
            files.createDirectories(newFolder.getParent());
            if (files.exists(newFolder)) {
                files.extractDirectoryContents(moving, newFolder);
                files.deleteDirectory(moving);
            } else {
                files.move(moving, newFolder);
            }
        }
    }

    private void deleteEmptyParents(Path folder, Path stopAt) throws IOException {
        Path current = folder;
        while (current != null && !current.equals(stopAt) && files.exists(current) && files.isDirectoryEmpty(current)) {
            files.delete(current);
            current = current.getParent();
        }
    }

    private void renameFiles(Path sources, StarterProjectRewriter rewriter) throws IOException {
        List<Path> paths;
        try (Stream<Path> walk = Files.walk(sources)) {
            paths = walk.sorted(Comparator.comparingInt(Path::getNameCount).reversed()).toList();
        }

        for (Path path : paths) {
            String name = path.getFileName().toString();
            String renamed = rewriter.rewriteFileName(name);
            if (!renamed.equals(name)) {
                files.move(path, path.resolveSibling(renamed));
            }
        }
    }

    private static List<Path> textFiles(Path projectDir) throws IOException {
        try (Stream<Path> walk = Files.walk(projectDir)) {
            return walk
                .filter(Files::isRegularFile)
                .filter(path -> projectDir.relativize(path).getNameCount() == 1
                    || !SKIPPED_FOLDERS.contains(projectDir.relativize(path).getName(0).toString()))
                .filter(path -> TEXT_EXTENSIONS.contains(extension(path)))
                .toList();
        }
    }

    private static String extension(Path path) {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
