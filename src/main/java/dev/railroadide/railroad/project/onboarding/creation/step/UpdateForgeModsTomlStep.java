package dev.railroadide.railroad.project.onboarding.creation.step;

import dev.railroadide.railroad.project.DisplayTest;
import dev.railroadide.railroad.project.ProjectContext;
import dev.railroadide.railroad.project.ProjectData;
import dev.railroadide.railroad.project.ProjectType;
import dev.railroadide.railroad.project.ProjectTypeRegistry;
import dev.railroadide.railroad.project.creation.CreationStep;
import dev.railroadide.railroad.project.creation.ProgressReporter;
import dev.railroadide.railroad.project.creation.service.FilesService;
import dev.railroadide.railroad.project.onboarding.creation.StarterProjectRewriter;
import dev.railroadide.railroad.project.onboarding.keys.ForgeProjectKeys;
import dev.railroadide.railroad.project.onboarding.keys.MinecraftProjectKeys;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Fills in the Forge or NeoForge mod metadata file with the license, authors, description and optional links chosen
 * during onboarding, and registers the mixin config for NeoForge projects that use mixins. Depending on the loader and
 * version the file is {@code mods.toml} or {@code neoforge.mods.toml}, kept in {@code src/main/resources} or in
 * {@code src/main/templates} for Gradle to expand.
 *
 * @param files service used to find, read and write the metadata file
 */
public record UpdateForgeModsTomlStep(FilesService files) implements CreationStep {
    private static final List<String> LOCATIONS = List.of(
        "src/main/templates/META-INF/neoforge.mods.toml",
        "src/main/resources/META-INF/neoforge.mods.toml",
        "src/main/templates/META-INF/mods.toml",
        "src/main/resources/META-INF/mods.toml");
    private static final Pattern KEPT_COMMENT = Pattern.compile("^#(\\w+=)|(\\[.+\\])");
    private static final Pattern MIXINS_TABLE = Pattern.compile("(?m)^\\[\\[mixins]]");

    @Override
    public String id() {
        return "railroad:update_forge_mods_toml";
    }

    @Override
    public String translationKey() {
        return "railroad.project.creation.task.update_forge_mods_toml";
    }

    @Override
    public void run(ProjectContext ctx, ProgressReporter reporter) throws Exception {
        Path toml = findToml(ctx.projectDir());
        reporter.info("Updating " + toml.getFileName() + "...");
        ProjectType type = ctx.data().get(ProjectData.DefaultKeys.TYPE, ProjectType.class);
        files.writeString(toml, update(String.join("\n", files.readLines(toml)) + "\n", ctx.data(),
            ProjectTypeRegistry.NEOFORGE.equals(type)));
    }

    /**
     * Applies the onboarding choices to the contents of a mod metadata file.
     *
     * @param toml the file contents
     * @param data the choices made during onboarding
     * @param neoforge whether the file belongs to a NeoForge project, which lists mixin configs in it
     * @return the changed contents
     */
    public static String update(String toml, ProjectData data, boolean neoforge) {
        boolean hasIssues = data.contains(ProjectData.DefaultKeys.ISSUES_URL);
        boolean hasUpdateJson = data.contains(ForgeProjectKeys.UPDATE_JSON_URL);
        boolean hasDisplayUrl = data.contains(ForgeProjectKeys.DISPLAY_URL);
        boolean hasCredits = data.contains(ProjectData.DefaultKeys.CREDITS);
        DisplayTest displayTest = data.getAsEnum(ForgeProjectKeys.DISPLAY_TEST, DisplayTest.class,
            DisplayTest.MATCH_VERSION);
        boolean clientSideOnly = data.getAsBoolean(ForgeProjectKeys.CLIENT_SIDE_ONLY, false);
        String authors = CustomizeStarterProjectStep.authors(data).orElse(null);

        List<String> lines = new ArrayList<>();
        for (String line : toml.split("\\R", -1)) {
            if (line.startsWith("#") && !KEPT_COMMENT.matcher(line).find())
                continue;

            if (line.startsWith("#issueTrackerURL=") && hasIssues) {
                line = "issueTrackerURL=\"" + data.getAsString(ProjectData.DefaultKeys.ISSUES_URL) + "\"";
            } else if (line.startsWith("#updateJSONURL=") && hasUpdateJson) {
                line = "updateJSONURL=\"" + data.getAsString(ForgeProjectKeys.UPDATE_JSON_URL) + "\"";
            } else if (line.startsWith("#displayURL=") && hasDisplayUrl) {
                line = "displayURL=\"" + data.getAsString(ForgeProjectKeys.DISPLAY_URL) + "\"";
            } else if (line.startsWith("#displayTest=")) {
                line = "displayTest=\"" + displayTest.name() + "\"";
            } else if (line.startsWith("#credits=") && hasCredits) {
                line = "credits=\"" + data.getAsString(ProjectData.DefaultKeys.CREDITS) + "\"";
            } else if (line.startsWith("#authors=") && authors != null) {
                line = "authors=\"" + authors.replace("\"", "\\\"") + "\"";
            } else if (line.startsWith("#clientSideOnly=")) {
                line = "clientSideOnly=" + clientSideOnly;
            }

            lines.add(line);
        }

        String result = String.join("\n", lines);
        result = StarterProjectRewriter.setTomlString(result, "license", CustomizeStarterProjectStep.license(data));
        if (authors != null) {
            result = StarterProjectRewriter.setTomlString(result, "authors", authors);
        }

        String description = data.getAsString(ProjectData.DefaultKeys.DESCRIPTION, null);
        if (description != null && !description.isBlank()) {
            result = StarterProjectRewriter.setTomlDescription(result, description);
        }

        if (neoforge && data.getAsBoolean(ForgeProjectKeys.USE_MIXINS, false)
            && !MIXINS_TABLE.matcher(result).find()) {
            result = result.stripTrailing() + "\n\n[[mixins]]\nconfig=\""
                + data.getAsString(MinecraftProjectKeys.MOD_ID) + ".mixins.json\"\n";
        }

        return result.endsWith("\n") ? result : result + "\n";
    }

    private Path findToml(Path projectDir) {
        for (String location : LOCATIONS) {
            Path candidate = projectDir.resolve(location);
            if (files.exists(candidate))
                return candidate;
        }

        throw new IllegalStateException("The starter project has no mods.toml file");
    }
}
