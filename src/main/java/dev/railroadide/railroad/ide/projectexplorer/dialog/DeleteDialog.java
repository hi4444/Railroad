package dev.railroadide.railroad.ide.projectexplorer.dialog;

import dev.railroadide.railroad.Railroad;
import dev.railroadide.railroad.Services;
import dev.railroadide.railroad.ide.language.LanguageSupportRegistry;
import dev.railroadide.railroad.plugin.defaults.FileSystemDocument;
import dev.railroadide.railroad.plugin.spi.events.DocumentEvent;
import dev.railroadide.railroad.utility.FileUtils;
import dev.railroadide.railroad.window.WindowBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// TODO: Should use the IDEStateService to delete the document
/**
 * Prompts for confirmation before deleting a file or directory.
 */
public class DeleteDialog {
    /**
     * Shows a deletion confirmation and deletes the entry if accepted.
     *
     * @param path filesystem path to operate on
     */
    public static void open(Path path) {
        WindowBuilder.createDialog(
            "railroad.dialog.delete.title",
            "railroad.dialog.delete.title",
            "railroad.dialog.delete.message",
            () -> {
                try {
                    Set<Path> deletedFiles = new LinkedHashSet<>(Services.EDITOR_TAB_MANAGER.openPathsUnder(path));
                    if (Files.isRegularFile(path)) {
                        deletedFiles.add(path.toAbsolutePath().normalize());
                    }

                    List<FileSystemDocument> deletedDocuments = deletedFiles.stream().filter(Files::isRegularFile)
                        .map(FileSystemDocument::new).toList();

                    if (Files.isDirectory(path)) {
                        FileUtils.deleteFolder(path);
                    } else {
                        Files.deleteIfExists(path);
                    }

                    for (FileSystemDocument document : deletedDocuments) {
                        Railroad.EVENT_BUS.publish(new DocumentEvent(document, DocumentEvent.EventType.DELETED));
                    }
                } catch (IOException exception) {
                    Railroad.LOGGER.error("Failed to delete file or directory: {}", path, exception);
                }
            },
            () -> {
            });
    }
}
