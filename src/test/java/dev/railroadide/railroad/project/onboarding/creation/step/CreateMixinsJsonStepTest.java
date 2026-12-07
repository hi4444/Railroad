package dev.railroadide.railroad.project.onboarding.creation.step;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class CreateMixinsJsonStepTest {
    @Test
    public void compatibilityLevelFollowsTheToolchain() {
        assertEquals("JAVA_25", CreateMixinsJsonStep.compatibilityLevel("""
            java {
                toolchain.languageVersion = JavaLanguageVersion.of(25)
            }
            """));
        assertEquals("JAVA_21",
            CreateMixinsJsonStep.compatibilityLevel("java.toolchain.languageVersion = JavaLanguageVersion.of( 21 )"));
    }

    @Test
    public void compatibilityLevelDefaultsToJava21() {
        assertEquals("JAVA_21", CreateMixinsJsonStep.compatibilityLevel("plugins { id 'java' }"));
        assertEquals("JAVA_21", CreateMixinsJsonStep.compatibilityLevel(""));
    }
}
