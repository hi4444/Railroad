package dev.railroadide.railroad.ide.projectexplorer.task;

import javafx.concurrent.Task;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * A JavaFX task that moves one filesystem entry and replaces an existing destination.
 */
public class FileMoveTask extends Task<Void> {
    private final Path source;
    private final Path target;

    /**
     * Creates a move task for the supplied source and destination.
     *
     * @param source source path to move
     * @param target destination path, replacing an existing entry
     */
    public FileMoveTask(Path source, Path target) {
        this.source = source;
        this.target = target;
    }

    @Override
    protected Void call() throws IOException {
        Files.move(this.source, this.target, StandardCopyOption.REPLACE_EXISTING);
        return null;
    }
}
