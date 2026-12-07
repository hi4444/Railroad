package dev.railroadide.railroad.switchboard.repositories;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Covers reading NeoForge versions from the NeoForged Maven when Switchboard is unavailable.
 */
public class NeoforgeMavenVersionsTest {
    /**
     * Both NeoForge numbering schemes map to the right Minecraft version, and special builds map to none.
     */
    @Test
    public void versionsMapToMinecraft() {
        assertEquals(Optional.of("1.21.1"), NeoforgeMavenVersions.minecraftVersionOf("21.1.268"));
        assertEquals(Optional.of("1.21"), NeoforgeMavenVersions.minecraftVersionOf("21.0.167"));
        assertEquals(Optional.of("1.20.4"), NeoforgeMavenVersions.minecraftVersionOf("20.4.237"));
        assertEquals(Optional.of("1.20.2"), NeoforgeMavenVersions.minecraftVersionOf("20.2.3-beta"));
        assertEquals(Optional.of("26.3"), NeoforgeMavenVersions.minecraftVersionOf("26.3.0.117"));
        assertEquals(Optional.of("26.1.2"), NeoforgeMavenVersions.minecraftVersionOf("26.1.2.130"));
        assertEquals(Optional.empty(), NeoforgeMavenVersions.minecraftVersionOf("0.25w14craftmine.3-beta"));
    }

    /**
     * Metadata is read newest first, versions are picked per Minecraft version, and betas are skipped unless wanted.
     */
    @Test
    public void metadataIsParsedAndFiltered() {
        List<String> versions = NeoforgeMavenVersions.parse("""
            <metadata><versioning><versions>
            <version>21.1.9</version>
            <version>21.1.10</version>
            <version>21.1.11-beta</version>
            <version>26.3.0.117</version>
            </versions></versioning></metadata>
            """);
        assertEquals(List.of("26.3.0.117", "21.1.11-beta", "21.1.10", "21.1.9"), versions);
        List<String> forMinecraft = NeoforgeMavenVersions.versionsFor(versions, "1.21.1");
        assertEquals(List.of("21.1.11-beta", "21.1.10", "21.1.9"), forMinecraft);
        assertEquals("21.1.10", NeoforgeMavenVersions.latest(forMinecraft, false));
        assertEquals("21.1.11-beta", NeoforgeMavenVersions.latest(forMinecraft, true));
        assertNull(NeoforgeMavenVersions.latest(List.of(), false));
    }
}
