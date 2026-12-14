package dev.railroadide.railroad.ide.ui.music;

import dev.railroadide.railroad.minecraft.music.SequencerSong;
import dev.railroadide.railroad.minecraft.music.SequencerSongFormat;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers how the music sequencer loads, saves and closes its document.
 */
public class MusicSequencerPaneTest {
    /**
     * Starts the JavaFX toolkit once for the tests.
     *
     * @throws InterruptedException if interrupted while waiting
     */
    @BeforeAll
    public static void startToolkit() throws InterruptedException {
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(started::countDown);
        }

        assertTrue(started.await(10, TimeUnit.SECONDS));
    }

    /**
     * An empty file opens as a new song; edits are written on close, closing twice is harmless, and the saved song
     * opens again with the same notes.
     */
    @Test
    public void editsAreSavedOnCloseAndReload(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("theme.music.json");
        Files.writeString(file, "");
        onFxThread(() -> {
            var pane = new MusicSequencerPane(file);
            SequencerSong song = pane.getSong();
            assertEquals(1, song.instruments().size());
            assertFalse(pane.isDirty());
            song.addNote(new SequencerSong.Note(2, 3, 67, 0, 90));
            pane.edited();
            assertTrue(pane.isDirty());
            pane.close();
            assertFalse(pane.isDirty());
            pane.close();
            return null;
        });

        SequencerSong saved = SequencerSongFormat.read(file);
        assertEquals(1, saved.notes().size());
        assertEquals(new SequencerSong.Note(2, 3, 67, 0, 90), saved.notes().getFirst());
        int notes = onFxThread(() -> {
            var reopened = new MusicSequencerPane(file);
            int count = reopened.getSong().notes().size();
            reopened.close();
            return count;
        });

        assertEquals(1, notes);
    }

    /**
     * A file that cannot be read shows an error and is never overwritten, even when the editor closes.
     */
    @Test
    public void unreadableFilesAreLeftUntouched(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("broken.music.json");
        Files.writeString(file, "{ not json");
        onFxThread(() -> {
            var pane = new MusicSequencerPane(file);
            assertNull(pane.getSong());
            pane.save();
            pane.close();
            return null;
        });

        assertEquals("{ not json", Files.readString(file));
    }

    /**
     * Pointing the editor at a renamed file saves to the new location.
     */
    @Test
    public void renamedFilesSaveToTheNewPath(@TempDir Path directory) throws Exception {
        Path original = directory.resolve("a.music.json");
        Path renamed = directory.resolve("b.music.json");
        Files.writeString(original, "");
        onFxThread(() -> {
            var pane = new MusicSequencerPane(original);
            Files.move(original, renamed);
            pane.setFile(renamed);
            pane.getSong().addNote(new SequencerSong.Note(0, 1, 60, 0, 100));
            pane.edited();
            pane.close();
            return null;
        });

        assertFalse(Files.exists(original));
        assertEquals(1, SequencerSongFormat.read(renamed).notes().size());
    }

    /**
     * Closing the editor after its file was deleted leaves the file deleted instead of writing it back.
     */
    @Test
    public void deletedFilesAreNotRecreated(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("gone.music.json");
        Files.writeString(file, "");
        onFxThread(() -> {
            var pane = new MusicSequencerPane(file);
            pane.getSong().addNote(new SequencerSong.Note(0, 1, 60, 0, 100));
            pane.edited();
            Files.delete(file);
            pane.close();
            return null;
        });

        assertFalse(Files.exists(file));
    }

    /**
     * The music editor opened from the Tools menu has no file: saving writes nothing anywhere, and closing is safe.
     */
    @Test
    public void untitledSongsWriteNoFiles(@TempDir Path directory) throws Exception {
        onFxThread(() -> {
            var pane = MusicSequencerPane.untitled(directory);
            assertNull(pane.getFile());
            assertEquals(1, pane.getSong().instruments().size());
            pane.getSong().addNote(new SequencerSong.Note(0, 4, 64, 0, 100));
            pane.edited();
            pane.save();
            pane.close();
            pane.close();
            return null;
        });

        try (var files = Files.list(directory)) {
            assertEquals(0, files.count());
        }
    }

    /**
     * Music editor tabs after the first are numbered.
     */
    @Test
    public void musicEditorTabsAreNumbered() {
        assertFalse(MusicEditorTabs.title(1).isBlank());
        assertEquals(MusicEditorTabs.title(1) + " 2", MusicEditorTabs.title(2));
    }

    private static <T> T onFxThread(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(30, TimeUnit.SECONDS);
    }
}
