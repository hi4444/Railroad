package dev.railroadide.railroad.ide.ui.music;

import dev.railroadide.railroad.minecraft.music.SequencerSong;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers editing several selected notes at once in the piano roll.
 */
public class PianoRollGridTest {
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
     * Selected notes move, transpose, bend, duplicate and delete together, and stop at the edges of the roll.
     */
    @Test
    public void selectionEditsMoveEveryNote() throws Exception {
        onFxThread(() -> {
            var song = new SequencerSong();
            song.addNote(new SequencerSong.Note(0, 2, 60, 0, 100));
            song.addNote(new SequencerSong.Note(4, 2, 64, 0, 100));
            var edits = new AtomicInteger();
            var grid = new PianoRollGrid(song, () -> 0, () -> 1);
            grid.setOnEdited(edits::incrementAndGet);
            grid.selectAll();
            assertEquals(0, grid.selectionStart());
            assertEquals(6, grid.selectionEnd());
            assertTrue(grid.shiftSelection(2, 12));
            assertEquals(List.of(72, 76), song.notes().stream().map(SequencerSong.Note::pitch).sorted().toList());
            assertFalse(grid.shiftSelection(-3, 0));
            assertFalse(grid.shiftSelection(0, PianoRollGrid.HIGHEST_PITCH));
            assertTrue(grid.bendSelection(2));
            assertTrue(song.notes().stream().allMatch(note -> note.bend() == 2));
            assertTrue(grid.duplicateSelection());
            assertEquals(4, song.notes().size());
            assertEquals(8, grid.selectionStart());
            assertEquals(2, grid.deleteSelection());
            assertEquals(2, song.notes().size());
            assertEquals(0, grid.selectedNotes().size());
            assertEquals(4, edits.get());
            return null;
        });
    }

    /**
     * Copied notes paste at the playhead, keep their spacing and become the selection.
     */
    @Test
    public void copiedNotesPasteAtThePlayhead() throws Exception {
        onFxThread(() -> {
            var song = new SequencerSong();
            song.addNote(new SequencerSong.Note(3, 1, 60, 0, 100));
            song.addNote(new SequencerSong.Note(5, 1, 62, 0, 100));
            var grid = new PianoRollGrid(song, () -> 0, () -> 1);
            grid.selectAll();
            assertEquals(2, grid.copySelection());
            grid.setPlayheadStep(16);
            assertEquals(2, grid.pasteAtPlayhead());
            assertEquals(16, grid.selectionStart());
            assertEquals(19, grid.selectionEnd());
            assertEquals(4, song.notes().size());
            return null;
        });
    }

    private static <T> T onFxThread(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(30, TimeUnit.SECONDS);
    }
}
