package dev.railroadide.railroad.ide.projectexplorer.task;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Covers moving a file dropped on another folder in the project explorer.
 */
public class FileMoveTaskTest {
    /**
     * The file ends up only in the new folder, not in both.
     *
     * @param project temporary project folder
     * @throws Exception if the move fails
     */
    @Test
    public void movedFilesLeaveTheirOldFolder(@TempDir Path project) throws Exception {
        Path source = Files.writeString(Files.createDirectories(project.resolve("a")).resolve("Main.java"),
            "class A {}");
        Path target = Files.createDirectories(project.resolve("b")).resolve("Main.java");

        new FileMoveTask(source, target).call();

        assertFalse(Files.exists(source));
        assertEquals("class A {}", Files.readString(target));
    }

    /**
     * Moving onto an existing file replaces it after the user agreed to.
     *
     * @param project temporary project folder
     * @throws Exception if the move fails
     */
    @Test
    public void movesReplaceExistingFiles(@TempDir Path project) throws Exception {
        Path source = Files.writeString(project.resolve("new.txt"), "new");
        Path target = Files.writeString(Files.createDirectories(project.resolve("b")).resolve("new.txt"), "old");

        new FileMoveTask(source, target).call();

        assertFalse(Files.exists(source));
        assertEquals("new", Files.readString(target));
    }
}
