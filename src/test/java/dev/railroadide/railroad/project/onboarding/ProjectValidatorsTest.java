package dev.railroadide.railroad.project.onboarding;

import dev.railroadide.railroad.form.ValidationResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Covers the checks on where a new project is created.
 */
public class ProjectValidatorsTest {
    @TempDir
    public Path parent;

    /**
     * A parent folder with other things in it is fine, since the project gets its own folder inside it.
     *
     * @throws IOException if the test files cannot be written
     */
    @Test
    public void otherFilesInTheParentFolderAreFine() throws IOException {
        Files.writeString(parent.resolve("notes.txt"), "unrelated");
        Files.createDirectories(parent.resolve("OtherProject/src"));

        assertEquals(ValidationResult.ok(), ProjectValidators.validateProjectFolder(parent.toString(), "MyMod"));
        assertEquals(ValidationResult.ok(), ProjectValidators.validateProjectFolder(parent.toString(), " "));
        assertEquals(ValidationResult.ok(), ProjectValidators.validateProjectFolder(null, "MyMod"));
    }

    /**
     * An empty folder with the project's name can be reused, but one with files in it gets a warning.
     *
     * @throws IOException if the test files cannot be written
     */
    @Test
    public void anExistingProjectFolderWithFilesWarns() throws IOException {
        Path projectFolder = Files.createDirectories(parent.resolve("MyMod"));
        assertEquals(ValidationResult.ok(), ProjectValidators.validateProjectFolder(parent.toString(), "MyMod"));

        Files.writeString(projectFolder.resolve("build.gradle"), "");
        assertEquals(ValidationResult.warning("railroad.project.creation.location.warning.project_exists"),
            ProjectValidators.validateProjectFolder(parent.toString(), "MyMod"));
    }

    /**
     * A file that already has the project's name blocks creation.
     *
     * @throws IOException if the test file cannot be written
     */
    @Test
    public void aFileWithTheProjectNameIsAnError() throws IOException {
        Files.writeString(parent.resolve("MyMod"), "");

        assertEquals(ValidationResult.error("railroad.project.creation.location.error.project_is_file"),
            ProjectValidators.validateProjectFolder(parent.toString(), "MyMod"));
    }
}
