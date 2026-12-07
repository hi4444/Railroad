package dev.railroadide.railroad.ide.runconfig.defaults;

import dev.railroadide.railroad.java.JDK;
import dev.railroadide.railroad.utility.JavaVersion;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Covers how new run configurations pick the JDK a project is built for.
 */
public class ProjectJdksTest {
    private static final JDK JAVA_17 = jdk("jdk-17", 17);
    private static final JDK JAVA_21 = jdk("jdk-21", 21);
    private static final JDK JAVA_25 = jdk("jdk-25", 25);
    private static final List<JDK> INSTALLED = List.of(JAVA_25, JAVA_17, JAVA_21);

    /**
     * The JDK the Gradle build uses wins over any version match.
     */
    @Test
    public void theBuildsOwnJdkIsPreferred() {
        assertEquals(Optional.of(JAVA_25), ProjectJdks.choose(INSTALLED, JAVA_25.path(), 17));
    }

    /**
     * Without a known JDK home, the exact release is picked, then the lowest newer one.
     */
    @Test
    public void theTargetReleaseIsMatchedOrTheLowestNewerJdkIsUsed() {
        assertEquals(Optional.of(JAVA_21), ProjectJdks.choose(INSTALLED, null, 21));
        assertEquals(Optional.of(JAVA_17), ProjectJdks.choose(INSTALLED, Path.of("missing-jdk"), 8));
        assertEquals(Optional.of(JAVA_25), ProjectJdks.choose(INSTALLED, null, 22));
    }

    /**
     * Nothing is chosen when the project needs a newer Java than is installed or its target is unknown.
     */
    @Test
    public void noJdkIsChosenWhenNoneFits() {
        assertEquals(Optional.empty(), ProjectJdks.choose(INSTALLED, null, 26));
        assertEquals(Optional.empty(), ProjectJdks.choose(INSTALLED, null, 0));
    }

    private static JDK jdk(String name, int release) {
        return new JDK(Path.of(name).toAbsolutePath(), name, JavaVersion.fromMajor(release), JDK.Brand.ORACLE);
    }
}
