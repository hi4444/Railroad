package dev.railroadide.railroad.project.onboarding.creation.step;

import dev.railroadide.railroad.Railroad;
import dev.railroadide.railroad.project.ProjectContext;
import dev.railroadide.railroad.project.ProjectData;
import dev.railroadide.railroad.project.ProjectType;
import dev.railroadide.railroad.project.ProjectTypeRegistry;
import dev.railroadide.railroad.project.creation.CreationStep;
import dev.railroadide.railroad.project.creation.ProgressReporter;
import dev.railroadide.railroad.project.creation.mixin.MixinConfig;
import dev.railroadide.railroad.project.creation.service.FilesService;
import dev.railroadide.railroad.project.onboarding.keys.ForgeProjectKeys;
import dev.railroadide.railroad.project.onboarding.keys.MavenProjectKeys;
import dev.railroadide.railroad.project.onboarding.keys.MinecraftProjectKeys;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes a Mixin configuration with empty mixin lists, using the Java version from the project's build script.
 * Creation is skipped unless {@link ForgeProjectKeys#USE_MIXINS} is {@code true}.
 *
 * @param files service used to write the configuration under the project's resources directory
 */
public record CreateMixinsJsonStep(FilesService files) implements CreationStep {
    private static final Pattern JAVA_VERSION = Pattern.compile("JavaLanguageVersion\\.of\\(\\s*(\\d+)\\s*\\)");

    @Override
    public String id() {
        return "railroad:create_mixins_json";
    }

    @Override
    public String translationKey() {
        return "railroad.project.creation.task.create_mixins_json";
    }

    @Override
    public void run(ProjectContext ctx, ProgressReporter reporter) throws Exception {
        if (!ctx.data().getAsBoolean(ForgeProjectKeys.USE_MIXINS, false)) {
            reporter.info("Skipping mixins.json creation as mixins are not used.");
            Thread.sleep(1000); // sleeping to allow the user to read the message
            return;
        }

        reporter.info("Creating mixins.json...");

        Path mixinsPath = ctx.projectDir().resolve("src/main/resources")
            .resolve(ctx.data().getAsString(MinecraftProjectKeys.MOD_ID) + ".mixins.json");

        var config = new MixinConfig();
        config.setRequired(true);
        config.setMinVersion("0.8");
        String modId = ctx.data().getAsString(MinecraftProjectKeys.MOD_ID);
        String mixinPackage = ctx.data().getAsString(MavenProjectKeys.GROUP_ID) + "." + modId + ".mixin";
        config.setPackageName(mixinPackage);
        Path buildScript = ctx.projectDir().resolve("build.gradle");
        config
            .setCompatibilityLevel(compatibilityLevel(files.exists(buildScript) ? files.readString(buildScript) : ""));
        config.setMixins(new ArrayList<>());
        config.setClient(new ArrayList<>());
        if (!ctx.data().getAsBoolean(ForgeProjectKeys.CLIENT_SIDE_ONLY, false)) {
            config.setServer(new ArrayList<>());
        }

        config.setInjectors(Map.of("defaultRequire", 1));
        String json = Railroad.GSON.toJson(config);
        files.writeString(mixinsPath, json);
        files.createDirectories(ctx.projectDir().resolve("src/main/java").resolve(mixinPackage.replace('.', '/')));
        ProjectType type = ctx.data().get(ProjectData.DefaultKeys.TYPE, ProjectType.class);
        if (ProjectTypeRegistry.FORGE.equals(type) && files.exists(buildScript)) {
            reporter.info("Registering the mixin config in the jar manifest...");
            files.writeString(buildScript, files.readString(buildScript).stripTrailing() + """


                jar {
                    manifest {
                        attributes('MixinConfigs': '%s.mixins.json')
                    }
                }
                """.formatted(modId));
        }
    }

    /**
     * Picks the Mixin compatibility level matching the Java toolchain a build script asks for.
     *
     * @param buildScript the contents of the project's {@code build.gradle}
     * @return {@code JAVA_<version>} for the toolchain version, or {@code JAVA_21} when the script names none
     */
    public static String compatibilityLevel(String buildScript) {
        Matcher matcher = JAVA_VERSION.matcher(buildScript);
        return "JAVA_" + (matcher.find() ? matcher.group(1) : "21");
    }
}
