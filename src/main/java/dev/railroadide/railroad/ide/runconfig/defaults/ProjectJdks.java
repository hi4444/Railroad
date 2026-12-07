package dev.railroadide.railroad.ide.runconfig.defaults;

import dev.railroadide.railroad.Railroad;
import dev.railroadide.railroad.gradle.model.GradleBuildModel;
import dev.railroadide.railroad.java.JDK;
import dev.railroadide.railroad.java.JDKManager;
import dev.railroadide.railroad.plugin.spi.dto.Project;
import dev.railroadide.railroadplugin.dto.RailroadJavaLanguageSettings;
import dev.railroadide.railroadplugin.dto.RailroadProject;
import org.gradle.api.JavaVersion;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Picks the JDK new run configurations start with, so a project runs on the Java it is built for rather than whichever
 * JDK was found first.
 */
public final class ProjectJdks {
    private ProjectJdks() {
    }

    /**
     * Returns the JDK a project builds with: the one its Gradle build uses, otherwise an installed JDK for the Java
     * release it targets, otherwise the first JDK found.
     *
     * @param project the project the run configuration belongs to, or null
     * @return the JDK to start with, or null when no JDK is installed
     */
    public static @Nullable JDK defaultFor(@Nullable Project project) {
        return defaultFor(javaSettings(project).orElse(null));
    }

    /**
     * Returns the JDK for a Gradle module's Java settings: the one the build uses, otherwise an installed JDK for the
     * Java release it targets, otherwise the first JDK found.
     *
     * @param javaSettings the module's Java settings, or null when unknown
     * @return the JDK to start with, or null when no JDK is installed
     */
    public static @Nullable JDK defaultFor(@Nullable RailroadJavaLanguageSettings javaSettings) {
        Optional<RailroadJavaLanguageSettings> settings = Optional.ofNullable(javaSettings);
        Path javaHome = settings.map(RailroadJavaLanguageSettings::getJdk)
            .map(jdk -> jdk.getJavaHome() == null ? null : jdk.getJavaHome().toPath())
            .orElse(null);
        int release = settings.map(ProjectJdks::targetRelease).orElse(0);
        return choose(JDKManager.getAvailableJDKs(), javaHome, release).orElseGet(JDKManager::getDefaultJDK);
    }

    /**
     * Chooses from installed JDKs: the one at {@code javaHome}, otherwise the lowest one that can run {@code release},
     * preferring that exact release.
     *
     * @param jdks the installed JDKs
     * @param javaHome the JDK the build uses, or null when unknown
     * @param release the Java release the project targets, such as 21, or 0 when unknown
     * @return the chosen JDK, or empty when none fits
     */
    public static Optional<JDK> choose(List<JDK> jdks, @Nullable Path javaHome, int release) {
        if (javaHome != null) {
            Path normalizedHome = javaHome.toAbsolutePath().normalize();
            Optional<JDK> sameHome = jdks.stream()
                .filter(jdk -> jdk.path().toAbsolutePath().normalize().equals(normalizedHome))
                .findFirst();
            if (sameHome.isPresent())
                return sameHome;
        }

        if (release <= 0)
            return Optional.empty();

        return jdks.stream()
            .filter(jdk -> jdk.version().major() >= release)
            .min(Comparator.comparingInt((JDK jdk) -> jdk.version().major()));
    }

    private static Optional<RailroadJavaLanguageSettings> javaSettings(@Nullable Project project) {
        if (project == null || project.getGradleManager() == null || !project.getGradleManager().isGradleProject())
            return Optional.empty();

        try {
            return project.getGradleManager().getGradleModelService().getCachedModel()
                .map(GradleBuildModel::project)
                .map(RailroadProject::javaLanguageSettings);
        } catch (RuntimeException exception) {
            Railroad.LOGGER.warn("Could not read the Java settings of {}", project.getPath(), exception);
            return Optional.empty();
        }
    }

    private static int targetRelease(RailroadJavaLanguageSettings settings) {
        JavaVersion version = settings.getTargetCompatibility() != null
            ? settings.getTargetCompatibility()
            : settings.getSourceCompatibility();
        if (version == null)
            return 0;

        try {
            return Integer.parseInt(version.getMajorVersion());
        } catch (NumberFormatException exception) {
            return 0;
        }
    }
}
