package dev.railroadide.railroad.project.onboarding.creation.step;

import dev.railroadide.railroad.project.LicenseRegistry;
import dev.railroadide.railroad.project.ProjectData;
import dev.railroadide.railroad.project.onboarding.keys.ForgeProjectKeys;
import dev.railroadide.railroad.project.onboarding.keys.MinecraftProjectKeys;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers filling in Forge and NeoForge mod metadata.
 */
public class UpdateForgeModsTomlStepTest {
    /**
     * The license, authors and links are filled in, and NeoForge registers the mixin config even though its starter
     * already carries a commented-out example.
     */
    @Test
    public void metadataIsFilledIn() {
        var data = new ProjectData();
        data.set(ProjectData.DefaultKeys.LICENSE, LicenseRegistry.MIT);
        data.set(ProjectData.DefaultKeys.AUTHOR, "Tester");
        data.set(ProjectData.DefaultKeys.ISSUES_URL, "https://example.invalid/issues");
        data.set(MinecraftProjectKeys.MOD_ID, "coolmod");
        data.set(ForgeProjectKeys.USE_MIXINS, true);
        String toml = """
            license="All Rights Reserved"
            #issueTrackerURL="https://change.me.example.invalid/" #optional
            # A plain comment that is dropped
            #authors="Love, Cheese and small house plants" #optional
            #[[mixins]]
            #config="${mod_id}.mixins.json"
            """;
        String updated = UpdateForgeModsTomlStep.update(toml, data, true);
        assertTrue(updated.contains("license=\"MIT\""));
        assertTrue(updated.contains("issueTrackerURL=\"https://example.invalid/issues\""));
        assertTrue(updated.contains("\nauthors=\"Tester\""));
        assertTrue(updated.contains("\n[[mixins]]\nconfig=\"coolmod.mixins.json\""));
        assertFalse(updated.contains("plain comment"));
        assertFalse(UpdateForgeModsTomlStep.update(toml, data, false).contains("\n[[mixins]]"));
    }
}
