package dev.railroadide.railroad.ide.ui.music;

import dev.railroadide.railroad.minecraft.music.SequencerSong;
import dev.railroadide.railroad.localization.L18n;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.UnaryOperator;

/**
 * A piano roll: pitches run top to bottom with a keyboard on the left, time runs left to right in sixteenth-note steps.
 * With the draw tool, left click places a note and drags its length, dragging a note moves it, dragging its right edge
 * resizes it, and right click deletes. With the select tool, or while Shift is held, dragging on empty space selects
 * the notes in a box, and dragging a selected note moves the whole selection. Alt-dragging a note up or down bends its
 * pitch. Clicking the ruler moves the playhead, right-clicking a loop section in the ruler asks to edit it, and
 * clicking
 * a key previews the pitch.
 */
public final class PianoRollGrid extends Region {
    /**
     * The lowest pitch shown, A0.
     */
    public static final int LOWEST_PITCH = 21;
    /**
     * The highest pitch shown, C8.
     */
    public static final int HIGHEST_PITCH = 108;

    private static final double ROW_HEIGHT = 14;
    private static final double KEYBOARD_WIDTH = 56;
    private static final double RULER_HEIGHT = 20;
    private static final double RESIZE_HANDLE = 6;
    private static final double MINIMUM_STEP_WIDTH = 6;
    private static final double MAXIMUM_STEP_WIDTH = 64;
    private static final int EXTRA_STEPS = 64;
    private static final Font LABEL_FONT = Font.font(10);
    private static final double LABEL_PADDING = 2;
    private static final String[] NOTE_NAMES = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};

    private static final Color PLAYHEAD_COLOR = Color.web("#e5534b");
    private static final Color LOOP_COLOR = Color.web("#3fb68b");
    private static final Color SELECTION_COLOR = Color.web("#f2f4f8");
    private static final Color STACK_BADGE_COLOR = Color.web("#1f2328", 0.85);
    private static final Color[] INSTRUMENT_COLORS = {Color.web("#4f8fe6"), Color.web("#e0823d"),
        Color.web("#4cb26b"), Color.web("#c95bd1"), Color.web("#d9c43b"), Color.web("#3fbcc4"), Color.web("#e05a6a"),
        Color.web("#8a7be8"), Color.web("#9bc24a"), Color.web("#c98c5b")};

    private final SequencerSong song;
    private final IntSupplier selectedInstrument;
    private final IntSupplier noteLength;
    private final Canvas canvas = new Canvas();
    private final ScrollBar horizontalBar = new ScrollBar();
    private final ScrollBar verticalBar = new ScrollBar();
    private final Label textColorProbe = new Label();
    private final Text labelMeasurer = new Text();
    private final Map<String, Double> labelWidths = new HashMap<>();
    private double stepWidth = 22;
    private final Set<SequencerSong.Note> selection = new LinkedHashSet<>();
    private final List<SequencerSong.Note> clipboard = new ArrayList<>();
    private int playheadStep;
    private Tool tool = Tool.DRAW;
    private IntSupplier noteVelocity = () -> 100;
    private Drag drag;
    private Runnable onEdited = () -> {
    };

    private BiConsumer<Integer, Integer> onPreview = (_, _) -> {
    };

    private IntConsumer onSeek = _ -> {
    };

    private Consumer<SequencerSong.Note> onDelete = _ -> {
    };

    private Consumer<String> onHover = _ -> {
    };

    private BiConsumer<SequencerSong.Loop, Point2D> onLoopMenu = (_, _) -> {
    };

    private Runnable onSelectionChanged = () -> {
    };

    /**
     * Creates a piano roll for a song.
     *
     * @param song the song to edit
     * @param selectedInstrument supplies the instrument new notes use
     * @param noteLength supplies the length in steps of new notes
     */
    public PianoRollGrid(SequencerSong song, IntSupplier selectedInstrument, IntSupplier noteLength) {
        this.song = Objects.requireNonNull(song);
        this.selectedInstrument = selectedInstrument;
        this.noteLength = noteLength;
        getStyleClass().add("piano-roll");
        textColorProbe.getStyleClass().add("piano-roll-text");
        textColorProbe.setManaged(false);
        textColorProbe.setOpacity(0);
        textColorProbe.setMouseTransparent(true);
        verticalBar.setOrientation(Orientation.VERTICAL);
        horizontalBar.valueProperty().addListener((_, _, _) -> draw());
        verticalBar.valueProperty().addListener((_, _, _) -> draw());
        getChildren().addAll(canvas, horizontalBar, verticalBar, textColorProbe);
        canvas.setOnMousePressed(this::handlePress);
        canvas.setOnMouseDragged(this::handleDrag);
        canvas.setOnMouseReleased(_ -> finishDrag());
        canvas.setOnMouseMoved(this::handleMove);
        canvas.setOnMouseExited(_ -> onHover.accept(""));
        canvas.setOnScroll(this::handleScroll);
        textColorProbe.textFillProperty().addListener((_, _, _) -> draw());
    }

    /**
     * Returns the name of a pitch, such as {@code C4} for 60.
     *
     * @param pitch the MIDI pitch
     * @return the note name with octave
     */
    public static String pitchName(int pitch) {
        return NOTE_NAMES[Math.floorMod(pitch, 12)] + (Math.floorDiv(pitch, 12) - 1);
    }

    /**
     * Returns the color used for an instrument's notes.
     *
     * @param instrument the instrument index
     * @return the color
     */
    public static Color instrumentColor(int instrument) {
        return INSTRUMENT_COLORS[Math.floorMod(instrument, INSTRUMENT_COLORS.length)];
    }

    /**
     * Sets what runs after the song was changed by the mouse.
     *
     * @param onEdited the callback
     */
    public void setOnEdited(Runnable onEdited) {
        this.onEdited = Objects.requireNonNull(onEdited);
    }

    /**
     * Sets what runs when a pitch should be heard: when a note is placed or a key is clicked.
     *
     * @param onPreview receives the instrument index and pitch
     */
    public void setOnPreview(BiConsumer<Integer, Integer> onPreview) {
        this.onPreview = Objects.requireNonNull(onPreview);
    }

    /**
     * Sets what runs after the user erases a note.
     *
     * @param onDelete receives the erased note
     */
    public void setOnDelete(Consumer<SequencerSong.Note> onDelete) {
        this.onDelete = Objects.requireNonNull(onDelete);
    }

    /**
     * Sets what runs when the ruler is clicked.
     *
     * @param onSeek receives the step clicked
     */
    public void setOnSeek(IntConsumer onSeek) {
        this.onSeek = Objects.requireNonNull(onSeek);
    }

    /**
     * Sets what receives a description of the cell under the mouse.
     *
     * @param onHover receives the text, empty when the mouse leaves
     */
    public void setOnHover(Consumer<String> onHover) {
        this.onHover = Objects.requireNonNull(onHover);
    }

    /**
     * Sets what runs when a loop section in the ruler is right-clicked.
     *
     * @param onLoopMenu receives the loop section and the screen position of the click
     */
    public void setOnLoopMenu(BiConsumer<SequencerSong.Loop, Point2D> onLoopMenu) {
        this.onLoopMenu = Objects.requireNonNull(onLoopMenu);
    }

    /**
     * Sets where new notes get their volume from.
     *
     * @param noteVelocity supplies the volume of new notes, 1 to 100
     */
    public void setNoteVelocity(IntSupplier noteVelocity) {
        this.noteVelocity = Objects.requireNonNull(noteVelocity);
    }

    /**
     * Sets what runs when the selected notes change.
     *
     * @param onSelectionChanged the callback
     */
    public void setOnSelectionChanged(Runnable onSelectionChanged) {
        this.onSelectionChanged = Objects.requireNonNull(onSelectionChanged);
    }

    /**
     * Returns the tool used by the left mouse button.
     *
     * @return the tool
     */
    public Tool getTool() {
        return tool;
    }

    /**
     * Chooses the tool used by the left mouse button.
     *
     * @param tool the tool
     */
    public void setTool(Tool tool) {
        this.tool = Objects.requireNonNull(tool);
        canvas.setCursor(Cursor.DEFAULT);
    }

    /**
     * Returns the selected notes.
     *
     * @return a copy of the selection in selection order
     */
    public List<SequencerSong.Note> selectedNotes() {
        return List.copyOf(selection);
    }

    /**
     * Returns the first step covered by the selection.
     *
     * @return the step, or -1 when nothing is selected
     */
    public int selectionStart() {
        return selection.stream().mapToInt(SequencerSong.Note::step).min().orElse(-1);
    }

    /**
     * Returns the step after the last selected note ends.
     *
     * @return the step, or -1 when nothing is selected
     */
    public int selectionEnd() {
        return selection.stream().mapToInt(SequencerSong.Note::end).max().orElse(-1);
    }

    /**
     * Selects every note.
     */
    public void selectAll() {
        selection.clear();
        selection.addAll(song.notes());
        selectionChanged();
    }

    /**
     * Clears the selection.
     */
    public void clearSelection() {
        if (selection.isEmpty())
            return;

        selection.clear();
        selectionChanged();
    }

    /**
     * Deletes the selected notes.
     *
     * @return how many notes were deleted
     */
    public int deleteSelection() {
        List<SequencerSong.Note> deleted = selection.stream().filter(song::removeNote).toList();
        selection.clear();
        if (deleted.isEmpty())
            return 0;

        onDelete.accept(deleted.getFirst());
        selectionChanged();
        edited();
        return deleted.size();
    }

    /**
     * Moves the selected notes in time and pitch, as long as every note stays on the roll.
     *
     * @param steps the steps to move by
     * @param semitones the semitones to move by
     * @return whether the notes moved
     */
    public boolean shiftSelection(int steps, int semitones) {
        if (selection.isEmpty() || !canShift(selection, steps, semitones))
            return false;

        replaceSelection(note -> note.shifted(steps, semitones));
        if (semitones != 0) {
            SequencerSong.Note first = selection.iterator().next();
            onPreview.accept(first.instrument(), first.pitch());
        }

        return true;
    }

    /**
     * Changes the bend of the selected notes.
     *
     * @param semitones the semitones to add to each bend
     * @return whether any note was selected
     */
    public boolean bendSelection(int semitones) {
        if (selection.isEmpty())
            return false;

        replaceSelection(note -> note.withBend(note.bend() + semitones));
        return true;
    }

    /**
     * Sets the volume of the selected notes.
     *
     * @param velocity the volume, limited to 1 to 100
     * @return whether any selected note changed
     */
    public boolean setSelectionVelocity(int velocity) {
        int limited = Math.clamp(velocity, 1, 100);
        if (selection.stream().allMatch(note -> note.velocity() == limited))
            return false;

        replaceSelection(note -> note.withVelocity(limited));
        return true;
    }

    /**
     * Removes the bend from the selected notes.
     *
     * @return whether any note was selected
     */
    public boolean resetSelectionBend() {
        if (selection.isEmpty())
            return false;

        replaceSelection(note -> note.withBend(0));
        return true;
    }

    /**
     * Copies the selected notes and places the copies right after them, selecting the copies.
     *
     * @return whether any note was selected
     */
    public boolean duplicateSelection() {
        if (selection.isEmpty())
            return false;

        int offset = selectionEnd() - selectionStart();
        placeCopies(List.copyOf(selection), offset);
        return true;
    }

    /**
     * Keeps a copy of the selected notes for {@link #pasteAtPlayhead()}.
     *
     * @return how many notes were copied
     */
    public int copySelection() {
        if (selection.isEmpty())
            return 0;

        int start = selectionStart();
        clipboard.clear();
        selection.forEach(note -> clipboard.add(note.shifted(-start, 0)));
        return clipboard.size();
    }

    /**
     * Places the copied notes at the playhead and selects them.
     *
     * @return how many notes were placed
     */
    public int pasteAtPlayhead() {
        List<SequencerSong.Note> pasted = clipboard.stream()
            .filter(note -> note.instrument() < song.instruments().size()).toList();
        if (pasted.isEmpty())
            return 0;

        placeCopies(pasted, playheadStep);
        return pasted.size();
    }

    /**
     * Returns the playhead position.
     *
     * @return the playhead step
     */
    public int getPlayheadStep() {
        return playheadStep;
    }

    /**
     * Moves the playhead, scrolling it into view.
     *
     * @param step the step
     */
    public void setPlayheadStep(int step) {
        playheadStep = Math.max(0, step);
        double x = playheadStep * stepWidth;
        double visible = Math.max(stepWidth, canvas.getWidth() - KEYBOARD_WIDTH);
        if (x < horizontalBar.getValue() || x > horizontalBar.getValue() + visible - stepWidth) {
            horizontalBar.setValue(Math.clamp(x - stepWidth * 2, 0, horizontalBar.getMax()));
        }

        draw();
    }

    /**
     * Moves the playhead to a time while playing, without fighting the user's scrolling when it is in view.
     *
     * @param step the step being heard
     */
    public void followPlayback(int step) {
        if (step != playheadStep) {
            setPlayheadStep(step);
        }
    }

    /**
     * Scrolls so a pitch is in the middle of the view.
     *
     * @param pitch the MIDI pitch
     */
    public void centerOnPitch(int pitch) {
        layout();
        double y = (HIGHEST_PITCH - pitch) * ROW_HEIGHT - (canvas.getHeight() - RULER_HEIGHT) / 2;
        verticalBar.setValue(Math.clamp(y, 0, verticalBar.getMax()));
    }

    /**
     * Redraws after the song changed outside the grid.
     */
    public void refresh() {
        if (selection.retainAll(new HashSet<>(song.notes()))) {
            onSelectionChanged.run();
        }

        updateScrollBars();
        draw();
    }

    @Override
    protected void layoutChildren() {
        double barWidth = verticalBar.prefWidth(-1);
        double barHeight = horizontalBar.prefHeight(-1);
        double width = Math.max(0, getWidth() - barWidth);
        double height = Math.max(0, getHeight() - barHeight);
        canvas.setWidth(width);
        canvas.setHeight(height);
        canvas.relocate(0, 0);
        verticalBar.resizeRelocate(width, 0, barWidth, height);
        horizontalBar.resizeRelocate(0, height, width, barHeight);
        updateScrollBars();
        draw();
    }

    @Override
    protected double computePrefWidth(double height) {
        return 800;
    }

    @Override
    protected double computePrefHeight(double width) {
        return 500;
    }

    private void updateScrollBars() {
        double contentWidth = (Math.max(song.lengthInSteps(), playheadStep) + EXTRA_STEPS) * stepWidth;
        double visibleWidth = Math.max(1, canvas.getWidth() - KEYBOARD_WIDTH);
        horizontalBar.setMax(Math.max(0, contentWidth - visibleWidth));
        horizontalBar.setVisibleAmount(visibleWidth / contentWidth * horizontalBar.getMax());
        horizontalBar.setUnitIncrement(stepWidth);
        horizontalBar.setBlockIncrement(visibleWidth * 0.8);
        double contentHeight = (HIGHEST_PITCH - LOWEST_PITCH + 1) * ROW_HEIGHT;
        double visibleHeight = Math.max(1, canvas.getHeight() - RULER_HEIGHT);
        verticalBar.setMax(Math.max(0, contentHeight - visibleHeight));
        verticalBar.setVisibleAmount(visibleHeight / contentHeight * verticalBar.getMax());
        verticalBar.setUnitIncrement(ROW_HEIGHT);
        verticalBar.setBlockIncrement(visibleHeight * 0.8);
        horizontalBar.setValue(Math.min(horizontalBar.getValue(), horizontalBar.getMax()));
        verticalBar.setValue(Math.min(verticalBar.getValue(), verticalBar.getMax()));
    }

    private int stepAt(double x) {
        return (int) Math.floor((x - KEYBOARD_WIDTH + horizontalBar.getValue()) / stepWidth);
    }

    private int pitchAt(double y) {
        return HIGHEST_PITCH - (int) Math.floor((y - RULER_HEIGHT + verticalBar.getValue()) / ROW_HEIGHT);
    }

    private double xOf(int step) {
        return KEYBOARD_WIDTH + step * stepWidth - horizontalBar.getValue();
    }

    private double yOf(int pitch) {
        return RULER_HEIGHT + (HIGHEST_PITCH - pitch) * ROW_HEIGHT - verticalBar.getValue();
    }

    private void handlePress(MouseEvent event) {
        requestFocus();
        double x = event.getX();
        double y = event.getY();
        if (y < RULER_HEIGHT) {
            if (x < KEYBOARD_WIDTH)
                return;

            SequencerSong.Loop loop = song.loopAt(Math.max(0, stepAt(x)));
            if (event.getButton() == MouseButton.SECONDARY && loop != null) {
                onLoopMenu.accept(loop, new Point2D(event.getScreenX(), event.getScreenY()));
            } else if (event.getButton() == MouseButton.PRIMARY) {
                onSeek.accept(Math.max(0, stepAt(x)));
            }

            return;
        }

        int pitch = pitchAt(y);
        if (pitch < LOWEST_PITCH || pitch > HIGHEST_PITCH)
            return;

        if (x < KEYBOARD_WIDTH) {
            onPreview.accept(selectedInstrument.getAsInt(), pitch);
            return;
        }

        int step = stepAt(x);
        if (step < 0)
            return;

        if (event.getButton() == MouseButton.SECONDARY) {
            drag = new Drag(DragKind.ERASE, null, step, pitch);
            erase(step, pitch);
            return;
        }

        if (event.getButton() != MouseButton.PRIMARY)
            return;

        boolean adding = event.isShiftDown() || event.isShortcutDown();
        SequencerSong.Note topmost = song.noteAt(step, pitch);
        boolean grabsAnyInstrument = tool == Tool.SELECT || adding || event.isAltDown()
            || topmost != null && selection.contains(topmost);
        SequencerSong.Note existing = grabsAnyInstrument
            ? topmost
            : song.noteAt(step, pitch, selectedInstrument.getAsInt());
        if (existing == null) {
            if (tool == Tool.SELECT || event.isShiftDown()) {
                drag = new Drag(DragKind.BOX, null, step, pitch);
                drag.boxStart = new Point2D(x, y);
                drag.boxEnd = drag.boxStart;
                drag.baseSelection = adding ? List.copyOf(selection) : List.of();
                selection.retainAll(drag.baseSelection);
                selectionChanged();
                return;
            }

            clearSelection();
            var note = new SequencerSong.Note(step, Math.max(1, noteLength.getAsInt()), pitch,
                selectedInstrument.getAsInt(), Math.clamp(noteVelocity.getAsInt(), 1, 100));
            song.addNote(note);
            drag = new Drag(DragKind.CREATE, note, step, pitch);
            onPreview.accept(note.instrument(), pitch);
            edited();
            return;
        }

        if (adding) {
            if (!selection.remove(existing)) {
                selection.add(existing);
            }

            selectionChanged();
        } else if (!selection.contains(existing) && (tool == Tool.SELECT || !selection.isEmpty())) {
            selection.clear();
            if (tool == Tool.SELECT) {
                selection.add(existing);
            }

            selectionChanged();
        }

        if (event.isAltDown()) {
            startGroupDrag(DragKind.BEND, selection.contains(existing) ? List.copyOf(selection) : List.of(existing),
                existing, step, pitch);
            return;
        }

        if (selection.contains(existing) && (selection.size() > 1 || tool == Tool.SELECT)) {
            startGroupDrag(DragKind.GROUP_MOVE, List.copyOf(selection), existing, step, pitch);
            onPreview.accept(existing.instrument(), existing.pitch());
            return;
        }

        boolean onRightEdge = x >= xOf(existing.end()) - RESIZE_HANDLE;
        drag = new Drag(onRightEdge ? DragKind.RESIZE : DragKind.MOVE, existing, step, pitch);
        onPreview.accept(existing.instrument(), existing.pitch());
    }

    private void erase(int step, int pitch) {
        SequencerSong.Note own = song.noteAt(step, pitch, selectedInstrument.getAsInt());
        SequencerSong.Note erased = own != null ? own : song.noteAt(step, pitch);
        if (erased != null && song.removeNote(erased)) {
            onDelete.accept(erased);
            edited();
        }
    }

    private void startGroupDrag(
        DragKind kind,
        List<SequencerSong.Note> notes,
        SequencerSong.Note grabbed,
        int step,
        int pitch
    ) {
        drag = new Drag(kind, grabbed, step, pitch);
        drag.originals = notes;
        drag.currents = new ArrayList<>(notes);
    }

    private void handleDrag(MouseEvent event) {
        handleMove(event);
        if (drag == null)
            return;

        int step = Math.max(0, stepAt(event.getX()));
        int pitch = Math.clamp(pitchAt(event.getY()), LOWEST_PITCH, HIGHEST_PITCH);
        switch (drag.kind) {
            case ERASE -> erase(step, pitch);

            case CREATE, RESIZE -> {
                int length = Math.max(1, step - drag.note.step() + 1);
                if (drag.kind == DragKind.CREATE && step <= drag.startStep) {
                    length = Math.max(1, noteLength.getAsInt());
                }

                if (length != drag.note.length()) {
                    replaceDragged(drag.note.withLength(length));
                }
            }

            case MOVE -> {
                int newStep = Math.max(0, drag.note.step() + step - drag.startStep);
                int newPitch = Math.clamp(drag.note.pitch() + pitch - drag.startPitch, LOWEST_PITCH, HIGHEST_PITCH);
                if (newStep != drag.note.step() || newPitch != drag.note.pitch()) {
                    SequencerSong.Note moved = drag.note.shifted(newStep - drag.note.step(),
                        newPitch - drag.note.pitch());
                    boolean pitchChanged = newPitch != drag.note.pitch();
                    replaceDragged(moved);
                    drag.startStep = step;
                    drag.startPitch = pitch;
                    if (pitchChanged) {
                        onPreview.accept(moved.instrument(), moved.pitch());
                    }
                }
            }

            case GROUP_MOVE -> {
                int steps = step - drag.startStep;
                int semitones = pitch - drag.startPitch;
                if (!canShift(drag.originals, steps, semitones))
                    return;

                boolean pitchChanged = drag.currents.getFirst().pitch() != drag.originals.getFirst().pitch()
                    + semitones;
                updateGroup(note -> note.shifted(steps, semitones));
                if (pitchChanged) {
                    onPreview.accept(drag.note.instrument(),
                        drag.currents.get(drag.originals.indexOf(drag.note)).pitch());
                }
            }

            case BEND -> {
                int semitones = pitch - drag.startPitch;
                updateGroup(note -> note.withBend(note.bend() + semitones));
            }

            case BOX -> {
                drag.boxEnd = new Point2D(Math.clamp(event.getX(), KEYBOARD_WIDTH, canvas.getWidth()),
                    Math.clamp(event.getY(), RULER_HEIGHT, canvas.getHeight()));
                selection.clear();
                selection.addAll(drag.baseSelection);
                selection.addAll(notesInBox(drag.boxStart, drag.boxEnd));
                selectionChanged();
            }
        }
    }

    private void updateGroup(UnaryOperator<SequencerSong.Note> change) {
        boolean changed = false;
        for (int index = 0; index < drag.originals.size(); index++) {
            SequencerSong.Note replacement = change.apply(drag.originals.get(index));
            SequencerSong.Note current = drag.currents.get(index);
            if (!replacement.equals(current)) {
                song.replaceNote(current, replacement);
                drag.currents.set(index, replacement);
                changed = true;
            }
        }

        if (!changed)
            return;

        selection.clear();
        selection.addAll(drag.currents);
        edited();
    }

    private List<SequencerSong.Note> notesInBox(Point2D corner, Point2D opposite) {
        int firstStep = stepAt(Math.min(corner.getX(), opposite.getX()));
        int lastStep = stepAt(Math.max(corner.getX(), opposite.getX()));
        int highPitch = pitchAt(Math.min(corner.getY(), opposite.getY()));
        int lowPitch = pitchAt(Math.max(corner.getY(), opposite.getY()));
        return song.notes().stream().filter(note -> note.pitch() >= lowPitch && note.pitch() <= highPitch
            && note.step() <= lastStep && note.end() > firstStep).toList();
    }

    private void replaceDragged(SequencerSong.Note replacement) {
        song.replaceNote(drag.note, replacement);
        drag.note = replacement;
        edited();
    }

    private void finishDrag() {
        if (drag == null)
            return;

        if (drag.currents != null) {
            List<SequencerSong.Note> settled = drag.currents.stream().filter(song::removeNote).toList();
            settled.forEach(song::addNote);
            if (!drag.currents.equals(drag.originals)) {
                edited();
            }
        } else if (drag.kind == DragKind.BOX) {
            draw();
        } else if (drag.note != null && song.removeNote(drag.note)) {
            // Re-adding replaces any note the dragged one now covers the start of.
            song.addNote(drag.note);
            edited();
        }

        drag = null;
    }

    private boolean canShift(Collection<SequencerSong.Note> notes, int steps, int semitones) {
        return notes.stream().allMatch(note -> note.step() + steps >= 0 && note.pitch() + semitones >= LOWEST_PITCH
            && note.pitch() + semitones <= HIGHEST_PITCH);
    }

    private void replaceSelection(UnaryOperator<SequencerSong.Note> change) {
        List<SequencerSong.Note> replacements = new ArrayList<>();
        for (SequencerSong.Note note : List.copyOf(selection)) {
            if (song.removeNote(note)) {
                replacements.add(change.apply(note));
            }
        }

        replacements.forEach(song::addNote);
        selection.clear();
        selection.addAll(replacements);
        selectionChanged();
        edited();
    }

    private void placeCopies(List<SequencerSong.Note> notes, int offset) {
        selection.clear();
        for (SequencerSong.Note note : notes) {
            SequencerSong.Note copy = note.shifted(offset, 0);
            song.addNote(copy);
            selection.add(copy);
        }

        selectionChanged();
        edited();
    }

    private void selectionChanged() {
        onSelectionChanged.run();
        draw();
    }

    private void handleMove(MouseEvent event) {
        int pitch = pitchAt(event.getY());
        if (event.getY() < RULER_HEIGHT || pitch < LOWEST_PITCH || pitch > HIGHEST_PITCH) {
            onHover.accept("");
            return;
        }

        int step = Math.max(0, stepAt(event.getX()));
        int beat = step / SequencerSong.STEPS_PER_BEAT;
        SequencerSong.Note note = tool == Tool.SELECT
            ? song.noteAt(step, pitch)
            : song.noteAt(step, pitch, selectedInstrument.getAsInt());
        SequencerSong.Note shown = note != null ? note : song.noteAt(step, pitch);
        String position = L18n.localize("railroad.music_sequencer.hover", pitchName(pitch),
            beat / song.beatsPerBar() + 1, beat % song.beatsPerBar() + 1, step % SequencerSong.STEPS_PER_BEAT + 1);
        onHover.accept(event.getX() < KEYBOARD_WIDTH
            ? pitchName(pitch)
            : shown == null
                ? position
                : L18n.localize("railroad.music_sequencer.hover.note", position,
                    shown.velocity()));
        boolean onEdge = note != null && event.getX() >= xOf(note.end()) - RESIZE_HANDLE;
        canvas.setCursor(onEdge ? Cursor.H_RESIZE : Cursor.DEFAULT);
    }

    private void handleScroll(ScrollEvent event) {
        if (event.isShortcutDown()) {
            double anchorStep = (event.getX() - KEYBOARD_WIDTH + horizontalBar.getValue()) / stepWidth;
            stepWidth = Math.clamp(stepWidth * (event.getDeltaY() > 0 ? 1.15 : 1 / 1.15), MINIMUM_STEP_WIDTH,
                MAXIMUM_STEP_WIDTH);
            updateScrollBars();
            horizontalBar.setValue(Math.clamp(anchorStep * stepWidth - (event.getX() - KEYBOARD_WIDTH), 0,
                horizontalBar.getMax()));
        } else if (event.isShiftDown() || Math.abs(event.getDeltaX()) > Math.abs(event.getDeltaY())) {
            double delta = event.getDeltaX() != 0 ? event.getDeltaX() : event.getDeltaY();
            horizontalBar.setValue(Math.clamp(horizontalBar.getValue() - delta, 0, horizontalBar.getMax()));
        } else {
            verticalBar.setValue(Math.clamp(verticalBar.getValue() - event.getDeltaY(), 0, verticalBar.getMax()));
        }

        event.consume();
    }

    private void edited() {
        onEdited.run();
        refresh();
    }

    private void draw() {
        double width = canvas.getWidth();
        double height = canvas.getHeight();
        if (width <= 0 || height <= 0)
            return;

        GraphicsContext graphics = canvas.getGraphicsContext2D();
        Paint textPaint = textColorProbe.getTextFill();
        Color text = textPaint instanceof Color color ? color : Color.GRAY;
        graphics.clearRect(0, 0, width, height);
        int firstStep = Math.max(0, stepAt(KEYBOARD_WIDTH));
        int lastStep = stepAt(width) + 1;
        int topPitch = Math.min(HIGHEST_PITCH, pitchAt(RULER_HEIGHT));
        int bottomPitch = Math.max(LOWEST_PITCH, pitchAt(height));

        for (int pitch = bottomPitch; pitch <= topPitch; pitch++) {
            double y = yOf(pitch);
            if (isBlackKey(pitch)) {
                graphics.setFill(text.deriveColor(0, 1, 1, 0.05));
                graphics.fillRect(KEYBOARD_WIDTH, y, width - KEYBOARD_WIDTH, ROW_HEIGHT);
            }

            graphics.setStroke(text.deriveColor(0, 1, 1, Math.floorMod(pitch, 12) == 0 ? 0.22 : 0.06));
            graphics.strokeLine(KEYBOARD_WIDTH, y + ROW_HEIGHT - 0.5, width, y + ROW_HEIGHT - 0.5);
        }

        int stepsPerBar = SequencerSong.STEPS_PER_BEAT * song.beatsPerBar();
        for (int step = firstStep; step <= lastStep; step++) {
            double x = Math.floor(xOf(step)) + 0.5;
            double opacity = step % stepsPerBar == 0 ? 0.3 : step % SequencerSong.STEPS_PER_BEAT == 0 ? 0.14 : 0.05;
            graphics.setStroke(text.deriveColor(0, 1, 1, opacity));
            graphics.strokeLine(x, RULER_HEIGHT, x, height);
        }

        int current = selectedInstrument.getAsInt();
        graphics.setFont(LABEL_FONT);
        Map<Long, Integer> stackSizes = new HashMap<>();
        for (SequencerSong.Note note : song.notes()) {
            if (note.end() < firstStep || note.step() > lastStep || note.pitch() < bottomPitch
                || note.pitch() > topPitch)
                continue;

            drawNote(graphics, note, note.instrument() == current, selection.contains(note));
            stackSizes.merge(cellKey(note.step(), note.pitch()), 1, Integer::sum);
        }

        drawStackSizes(graphics, stackSizes);

        if (drag != null && drag.kind == DragKind.BOX) {
            double left = Math.min(drag.boxStart.getX(), drag.boxEnd.getX());
            double top = Math.min(drag.boxStart.getY(), drag.boxEnd.getY());
            double boxWidth = Math.abs(drag.boxEnd.getX() - drag.boxStart.getX());
            double boxHeight = Math.abs(drag.boxEnd.getY() - drag.boxStart.getY());
            graphics.setFill(SELECTION_COLOR.deriveColor(0, 1, 1, 0.08));
            graphics.fillRect(left, top, boxWidth, boxHeight);
            graphics.setStroke(SELECTION_COLOR.deriveColor(0, 1, 1, 0.6));
            graphics.setLineDashes(4, 3);
            graphics.strokeRect(left + 0.5, top + 0.5, boxWidth, boxHeight);
            graphics.setLineDashes();
        }

        drawKeyboard(graphics, text, bottomPitch, topPitch, height);
        drawRuler(graphics, text, firstStep, lastStep, stepsPerBar, width);
        double playheadX = xOf(playheadStep);
        if (playheadX >= KEYBOARD_WIDTH) {
            graphics.setStroke(PLAYHEAD_COLOR);
            graphics.setLineWidth(2);
            graphics.strokeLine(playheadX, 0, playheadX, height);
            graphics.setLineWidth(1);
        }
    }

    private void drawNote(GraphicsContext graphics, SequencerSong.Note note, boolean current, boolean selected) {
        double x = xOf(note.step());
        double y = yOf(note.pitch());
        double noteWidth = Math.max(3, note.length() * stepWidth - 1);
        Color color = instrumentColor(note.instrument());
        boolean muted = note.instrument() < song.instruments().size()
            && song.instruments().get(note.instrument()).muted();
        double opacity = muted ? 0.25 : current ? 0.95 : 0.55;
        graphics.setFill(color.deriveColor(0, 1, 1, opacity * (0.55 + 0.45 * note.velocity() / 100.0)));
        graphics.fillRoundRect(x + 0.5, y + 1, noteWidth, ROW_HEIGHT - 2, 4, 4);
        graphics.setStroke(color.deriveColor(0, 1, current ? 1.3 : 1, opacity));
        graphics.strokeRoundRect(x + 0.5, y + 1, noteWidth, ROW_HEIGHT - 2, 4, 4);
        if (selected) {
            graphics.setStroke(SELECTION_COLOR);
            graphics.setLineWidth(2);
            graphics.strokeRoundRect(x + 0.5, y + 1, noteWidth, ROW_HEIGHT - 2, 4, 4);
            graphics.setLineWidth(1);
        }

        if (note.bend() != 0) {
            double startY = y + ROW_HEIGHT / 2;
            graphics.setStroke(Color.WHITE.deriveColor(0, 1, 1, opacity));
            graphics.setLineWidth(1.5);
            graphics.strokeLine(x + 2, startY, x + noteWidth, startY - note.bend() * ROW_HEIGHT);
            graphics.setLineWidth(1);
        }

        String label = noteLabel(note, noteWidth);
        if (label != null) {
            graphics.setFill(Color.WHITE.deriveColor(0, 1, 1, opacity));
            graphics.fillText(label, x + LABEL_PADDING, y + ROW_HEIGHT - 3.5);
        }
    }

    private void drawStackSizes(GraphicsContext graphics, Map<Long, Integer> stackSizes) {
        for (Map.Entry<Long, Integer> entry : stackSizes.entrySet()) {
            if (entry.getValue() < 2)
                continue;

            int step = (int) (entry.getKey() >> 8);
            int pitch = (int) (entry.getKey() & 0xFF);
            String count = Integer.toString(entry.getValue());
            double badgeWidth = labelWidth(count) + 4;
            double x = xOf(step) + stepWidth - badgeWidth - 1;
            double y = yOf(pitch) + 1;
            graphics.setFill(STACK_BADGE_COLOR);
            graphics.fillRoundRect(x, y, badgeWidth, ROW_HEIGHT - 2, 4, 4);
            graphics.setFill(Color.WHITE);
            graphics.fillText(count, x + 2, y + ROW_HEIGHT - 4.5);
        }
    }

    private static long cellKey(int step, int pitch) {
        return ((long) step << 8) | pitch;
    }

    private String noteLabel(SequencerSong.Note note, double noteWidth) {
        String name = pitchName(note.pitch());
        String bend = note.bend() == 0 ? "" : String.format(Locale.ROOT, " %+d", note.bend());
        for (String label : List.of(name + bend, name, NOTE_NAMES[Math.floorMod(note.pitch(), 12)])) {
            if (labelWidth(label) + LABEL_PADDING * 2 <= noteWidth)
                return label;
        }

        return null;
    }

    private double labelWidth(String label) {
        return labelWidths.computeIfAbsent(label, text -> {
            labelMeasurer.setFont(LABEL_FONT);
            labelMeasurer.setText(text);
            return labelMeasurer.getLayoutBounds().getWidth();
        });
    }

    private void drawKeyboard(GraphicsContext graphics, Color text, int bottomPitch, int topPitch, double height) {
        graphics.setFont(LABEL_FONT);
        graphics.setTextAlign(TextAlignment.RIGHT);
        graphics.setFill(text.deriveColor(0, 1, 1, 0.08));
        graphics.fillRect(0, RULER_HEIGHT, KEYBOARD_WIDTH, height - RULER_HEIGHT);
        for (int pitch = bottomPitch; pitch <= topPitch; pitch++) {
            double y = yOf(pitch);
            boolean black = isBlackKey(pitch);
            graphics.setFill(black ? Color.web("#26272b") : Color.web("#ececef"));
            graphics.fillRect(0, y, black ? KEYBOARD_WIDTH * 0.62 : KEYBOARD_WIDTH, ROW_HEIGHT - 1);
            boolean octaveStart = Math.floorMod(pitch, 12) == 0;
            graphics.setFill(black
                ? text.deriveColor(0, 1, 1, 0.55)
                : octaveStart ? Color.web("#2b2c30") : Color.web("#8a8c93"));
            graphics.fillText(pitchName(pitch), KEYBOARD_WIDTH - LABEL_PADDING, y + ROW_HEIGHT - 3.5);
        }

        graphics.setTextAlign(TextAlignment.LEFT);

        graphics.setStroke(text.deriveColor(0, 1, 1, 0.3));
        graphics.strokeLine(KEYBOARD_WIDTH - 0.5, RULER_HEIGHT, KEYBOARD_WIDTH - 0.5, height);
    }

    private void drawRuler(
        GraphicsContext graphics,
        Color text,
        int firstStep,
        int lastStep,
        int stepsPerBar,
        double width
    ) {
        graphics.clearRect(0, 0, width, RULER_HEIGHT);
        graphics.setFill(text.deriveColor(0, 1, 1, 0.06));
        graphics.fillRect(0, 0, width, RULER_HEIGHT);
        for (SequencerSong.Loop loop : song.loops()) {
            if (loop.end() < firstStep || loop.start() > lastStep)
                continue;

            double left = Math.max(KEYBOARD_WIDTH, xOf(loop.start()));
            double right = xOf(loop.end());
            graphics.setFill(LOOP_COLOR.deriveColor(0, 1, 1, 0.35));
            graphics.fillRect(left, 2, right - left, RULER_HEIGHT - 4);
            graphics.setFill(LOOP_COLOR.deriveColor(0, 1, 1, 0.08));
            graphics.fillRect(left, RULER_HEIGHT, right - left, canvas.getHeight() - RULER_HEIGHT);
            graphics.setFill(text);
            graphics.fillText("\u00d7" + loop.times(), right - 22, RULER_HEIGHT - 6);
        }

        graphics.setFill(text.deriveColor(0, 1, 1, 0.75));
        for (int step = firstStep - firstStep % stepsPerBar; step <= lastStep; step += stepsPerBar) {
            double x = xOf(step);
            if (x >= KEYBOARD_WIDTH - 1) {
                graphics.fillText(String.valueOf(step / stepsPerBar + 1), x + 3, RULER_HEIGHT - 6);
            }
        }

        graphics.setStroke(text.deriveColor(0, 1, 1, 0.3));
        graphics.strokeLine(0, RULER_HEIGHT - 0.5, width, RULER_HEIGHT - 0.5);
    }

    private static boolean isBlackKey(int pitch) {
        int note = Math.floorMod(pitch, 12);
        return note == 1 || note == 3 || note == 6 || note == 8 || note == 10;
    }

    /**
     * What the left mouse button does on empty space.
     */
    public enum Tool {
        /**
         * Places notes; Shift-drag still selects.
         */
        DRAW,
        /**
         * Selects notes in a box and moves the selection.
         */
        SELECT
    }

    private enum DragKind {
        CREATE,
        MOVE,
        RESIZE,
        ERASE,
        BOX,
        GROUP_MOVE,
        BEND
    }

    private static final class Drag {
        private final DragKind kind;
        private SequencerSong.Note note;
        private int startStep;
        private int startPitch;
        private List<SequencerSong.Note> originals;
        private List<SequencerSong.Note> currents;
        private List<SequencerSong.Note> baseSelection = List.of();
        private Point2D boxStart;
        private Point2D boxEnd;

        private Drag(DragKind kind, SequencerSong.Note note, int startStep, int startPitch) {
            this.kind = kind;
            this.note = note;
            this.startStep = startStep;
            this.startPitch = startPitch;
        }
    }
}
