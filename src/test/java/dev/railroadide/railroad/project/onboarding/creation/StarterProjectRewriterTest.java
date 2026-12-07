package dev.railroadide.railroad.project.onboarding.creation;

import dev.railroadide.railroad.project.onboarding.creation.step.DownloadStarterProjectStep;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers turning the loaders' starter projects into the user's mod.
 */
public class StarterProjectRewriterTest {
    private static final StarterProjectRewriter FABRIC = new StarterProjectRewriter("com.example", "dev.cool.coolmod",
        "CoolMod", "coolmod", "Cool Mod");
    private static final StarterProjectRewriter FORGE = new StarterProjectRewriter("com.example.examplemod",
        "dev.cool.coolmod", "CoolMod", "coolmod", "Cool Mod");

    /**
     * Packages, class names, mod ids and the mod name are renamed together, without touching longer names that only
     * start the same way.
     */
    @Test
    public void namesAreRenamedEverywhere() {
        assertEquals("package dev.cool.coolmod.client;\nimport dev.cool.coolmod.CoolMod;\nclass CoolModClient {}",
            FABRIC.rewrite("package com.example.client;\nimport com.example.ExampleMod;\nclass ExampleModClient {}"));
        assertEquals("\"main\": [\"dev.cool.coolmod.CoolMod\"], \"mixins\": [\"coolmod.mixins.json\"]",
            FABRIC.rewrite("\"main\": [\"com.example.ExampleMod\"], \"mixins\": [\"modid.mixins.json\"]"));
        assertEquals("public static final String MODID = \"coolmod\"; // Cool Mod",
            FORGE.rewrite("public static final String MODID = \"examplemod\"; // Example Mod"));
        assertEquals("com.examples.Other uses modId", FORGE.rewrite("com.examples.Other uses modId"));
        assertEquals("@EventBusSubscriber(modid = CoolMod.MODID)",
            FORGE.rewrite("@EventBusSubscriber(modid = ExampleMod.MODID)"));
        assertEquals("mod_id=coolmod", FORGE.rewrite("mod_id=examplemod"));
        assertEquals("CoolModClient.java", FABRIC.rewriteFileName("ExampleModClient.java"));
        assertEquals("coolmod.client.mixins.json", FABRIC.rewriteFileName("modid.client.mixins.json"));
        assertEquals("icon.png", FABRIC.rewriteFileName("icon.png"));
    }

    /**
     * Properties are only changed when the starter already declares them.
     */
    @Test
    public void onlyExistingPropertiesChange() {
        String properties = "minecraft_version=1.21.1\nmod_id=examplemod\n";
        String changed = StarterProjectRewriter.setExistingProperty(properties, "minecraft_version", "1.21.4");
        assertEquals("minecraft_version=1.21.4\nmod_id=examplemod\n", changed);
        assertEquals(changed, StarterProjectRewriter.setExistingProperty(changed, "neo_version", "21.4.1"));
    }

    /**
     * Fabric builds switch from Yarn to official mappings, with Parchment layered on when chosen, and lose the client
     * source set when it is turned off.
     */
    @Test
    public void fabricBuildsFollowTheChosenOptions() {
        String build = """
            repositories {
            }

            loom {
            \tsplitEnvironmentSourceSets()

            \tmods {
            \t\t"modid" {
            \t\t\tsourceSet sourceSets.main
            \t\t\tsourceSet sourceSets.client
            \t\t}
            \t}
            }

            dependencies {
            \tmappings "net.fabricmc:yarn:${project.yarn_mappings}:v2"
            }
            """;
        String official = StarterProjectRewriter.useOfficialFabricMappings(build, null);
        assertTrue(official.contains("\tmappings loom.officialMojangMappings()"));
        assertFalse(official.contains("yarn"));
        String parchment = StarterProjectRewriter.useOfficialFabricMappings(build, "2024.11.17");
        assertTrue(parchment.contains("parchment-${project.minecraft_version}:2024.11.17@zip"));
        assertTrue(parchment.contains("maven.parchmentmc.org"));
        String single = StarterProjectRewriter.removeFabricSplitSources(build);
        assertFalse(single.contains("splitEnvironmentSourceSets"));
        assertFalse(single.contains("sourceSets.client"));
        assertTrue(single.contains("sourceSet sourceSets.main"));
        String widened = StarterProjectRewriter.addFabricAccessWidener(build, "coolmod.accesswidener");
        assertTrue(
            widened.contains("loom {\n\taccessWidenerPath = file(\"src/main/resources/coolmod.accesswidener\")"));
        assertEquals("plain", StarterProjectRewriter.useOfficialFabricMappings("plain", null));
    }

    /**
     * Forge and NeoForge builds get the chosen version, mappings and access transformer.
     */
    @Test
    public void forgeBuildsFollowTheChosenOptions() {
        String build = """
            group = 'com.example.examplemod'
            minecraft {
                mappings channel: 'official', version: '1.21.1'
                // accessTransformer = file('src/main/resources/META-INF/accesstransformer.cfg')
            }
            dependencies {
                implementation minecraft.dependency('net.minecraftforge:forge:1.21.1-52.1.0')
            }
            """;
        String changed = StarterProjectRewriter.setForgeDependency(build, "1.21.1-52.1.21");
        changed = StarterProjectRewriter.setForgeMappings(changed, "parchment", "2024.11.17-1.21.1");
        changed = StarterProjectRewriter.enableForgeAccessTransformer(changed);
        changed = StarterProjectRewriter.setStringAssignment(changed, "group", "dev.cool");
        assertTrue(changed.contains("net.minecraftforge:forge:1.21.1-52.1.21'"));
        assertTrue(changed.contains("mappings channel: 'parchment', version: '2024.11.17-1.21.1'"));
        assertTrue(changed.contains("    accessTransformer = file("));
        assertTrue(changed.startsWith("group = 'dev.cool'\n"));
        String neoforge = "neoForge {\n    version = project.neo_version\n    parchment {\n        mappingsVersion = x\n"
            + "    }\n    runs {}\n}\n";
        assertEquals("neoForge {\n    version = project.neo_version\n    runs {}\n}\n",
            StarterProjectRewriter.removeNeoforgeParchment(neoforge));
    }

    /**
     * Literal metadata values are replaced, while values that Gradle fills in are left for the properties file.
     */
    @Test
    public void tomlValuesAreFilledIn() {
        String toml = "license=\"All Rights Reserved\"\nauthors=\"${mod_authors}\"\ndescription='''\nOld.\n'''\n";
        String changed = StarterProjectRewriter.setTomlString(toml, "license", "MIT");
        changed = StarterProjectRewriter.setTomlString(changed, "authors", "Someone");
        changed = StarterProjectRewriter.setTomlDescription(changed, "A \"cool\" mod.");
        assertEquals("license=\"MIT\"\nauthors=\"${mod_authors}\"\ndescription='''A \"cool\" mod.'''\n", changed);
    }

    /**
     * The Fabric example mod is tried at the exact version first, then at the version's major release.
     */
    @Test
    public void fabricBranchesFallBackToTheMajorRelease() {
        assertEquals(List.of("1.21.1", "1.21"), DownloadStarterProjectStep.fabricBranches("1.21.1"));
        assertEquals(List.of("26.1"), DownloadStarterProjectStep.fabricBranches("26.1"));
        assertEquals(List.of("26.1.2", "26.1"), DownloadStarterProjectStep.fabricBranches("26.1.2"));
    }
}
