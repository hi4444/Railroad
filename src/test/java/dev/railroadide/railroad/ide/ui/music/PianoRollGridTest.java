package dev.railroadide.railroad.ide.ui.music;

import dev.railroadide.railroad.minecraft.music.SequencerSong;
import dev.railroadide.railroad.minecraft.music.SynthVoice;
import javafx.application.Platform;
import javafx.scene.canvas.Canvas;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.event.EventType;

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

    /**
     * Drawing on a cell taken by another instrument stacks a new note there instead of grabbing the old one, while
     * erasing removes the drawing instrument's note first.
     */
    @Test
    public void notesOfDifferentInstrumentsStackOnOneCell() throws Exception {
        onFxThread(() -> {
            var song = new SequencerSong();
            int bass = song.addInstrument(SequencerSong.Instrument.synth(SynthVoice.ELECTRIC_PIANO));
            song.addNote(new SequencerSong.Note(2, 1, 60, 0, 100));
            var instrument = new AtomicInteger(bass);
            var grid = new PianoRollGrid(song, instrument::get, () -> 1);

            click(grid, MouseButton.PRIMARY, 2, 60);
            assertEquals(2, song.notes().size());
            assertEquals(List.of(0, bass), song.notes().stream().map(SequencerSong.Note::instrument).toList());

            click(grid, MouseButton.PRIMARY, 2, 60);
            assertEquals(2, song.notes().size());

            click(grid, MouseButton.SECONDARY, 2, 60);
            assertEquals(List.of(0), song.notes().stream().map(SequencerSong.Note::instrument).toList());

            instrument.set(0);
            click(grid, MouseButton.PRIMARY, 2, 60);
            assertEquals(1, song.notes().size());
            return null;
        });
    }

    /**
     * New notes take the chosen volume, and selected notes can be given their own volume, kept within 1 to 100.
     */
    @Test
    public void notesHaveTheirOwnVolume() throws Exception {
        onFxThread(() -> {
            var song = new SequencerSong();
            song.addNote(new SequencerSong.Note(0, 1, 60, 0, 100));
            var volume = new AtomicInteger(40);
            var edits = new AtomicInteger();
            var grid = new PianoRollGrid(song, () -> 0, () -> 1);
            grid.setNoteVelocity(volume::get);
            grid.setOnEdited(edits::incrementAndGet);

            click(grid, MouseButton.PRIMARY, 4, 62);
            assertEquals(40, song.noteAt(4, 62).velocity());
            assertEquals(100, song.noteAt(0, 60).velocity());

            int editsAfterDrawing = edits.get();
            assertFalse(grid.setSelectionVelocity(70));
            grid.selectAll();
            assertTrue(grid.setSelectionVelocity(70));
            assertEquals(List.of(70, 70), song.notes().stream().map(SequencerSong.Note::velocity).toList());
            assertFalse(grid.setSelectionVelocity(70));
            assertTrue(grid.setSelectionVelocity(500));
            assertTrue(song.notes().stream().allMatch(note -> note.velocity() == 100));
            assertEquals(2, grid.selectedNotes().size());
            assertEquals(editsAfterDrawing + 2, edits.get());
            return null;
        });
    }

    private static void click(PianoRollGrid grid, MouseButton button, int step, int pitch) {
        Canvas canvas = grid.getChildrenUnmodifiable().stream().filter(Canvas.class::isInstance)
            .map(Canvas.class::cast).findFirst().orElseThrow();
        double x = 56 + step * 22 + 5;
        double y = 20 + (PianoRollGrid.HIGHEST_PITCH - pitch) * 14 + 5;
        for (EventType<MouseEvent> type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
            canvas.fireEvent(new MouseEvent(type, x, y, x, y, button, 1, false, false, false, false,
                button == MouseButton.PRIMARY, false, button == MouseButton.SECONDARY, true, false, true, null));
        }
    }

    private static <T> T onFxThread(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(30, TimeUnit.SECONDS);
    }
}
