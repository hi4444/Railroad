package dev.railroadide.railroad.ide.ui.music;

import dev.railroadide.railroad.minecraft.music.SequencerSong;
import dev.railroadide.railroad.localization.L18n;
import javafx.geometry.Orientation;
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

import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * A piano roll: pitches run top to bottom with a keyboard on the left, time runs left to right in sixteenth-note steps.
 * Left click places a note and drags its length, dragging a note moves it, dragging its right edge resizes it, and
 * right click deletes. Clicking the ruler moves the playhead; clicking a key previews the pitch.
 */
public class PianoRollGrid extends Region {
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
    private static final String[] NOTE_NAMES = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};

    private static final Color PLAYHEAD_COLOR = Color.web("#e5534b");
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
    private double stepWidth = 22;
    private int playheadStep;
    private Drag drag;
    private Runnable onEdited = () -> {
    };

    private BiConsumer<Integer, Integer> onPreview = (_, _) -> {
    };

    private IntConsumer onSeek = _ -> {
    };

    private Consumer<String> onHover = _ -> {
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
            if (x >= KEYBOARD_WIDTH) {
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

        SequencerSong.Note existing = song.noteAt(step, pitch);
        if (event.getButton() == MouseButton.SECONDARY) {
            drag = new Drag(DragKind.ERASE, null, step, pitch);
            if (existing != null) {
                song.removeNote(existing);
                edited();
            }

            return;
        }

        if (event.getButton() != MouseButton.PRIMARY)
            return;

        if (existing != null) {
            boolean onRightEdge = x >= xOf(existing.end()) - RESIZE_HANDLE;
            drag = new Drag(onRightEdge ? DragKind.RESIZE : DragKind.MOVE, existing, step, pitch);
            onPreview.accept(existing.instrument(), existing.pitch());
            return;
        }

        var note = new SequencerSong.Note(step, Math.max(1, noteLength.getAsInt()), pitch,
            selectedInstrument.getAsInt(), 100);
        song.addNote(note);
        drag = new Drag(DragKind.RESIZE, note, step, pitch);
        onPreview.accept(note.instrument(), pitch);
        edited();
    }

    private void handleDrag(MouseEvent event) {
        handleMove(event);
        if (drag == null)
            return;

        int step = Math.max(0, stepAt(event.getX()));
        int pitch = Math.clamp(pitchAt(event.getY()), LOWEST_PITCH, HIGHEST_PITCH);
        switch (drag.kind()) {
            case ERASE -> {
                SequencerSong.Note existing = song.noteAt(step, pitch);
                if (existing != null) {
                    song.removeNote(existing);
                    edited();
                }
            }

            case RESIZE -> {
                int length = Math.max(1, step - drag.note().step() + 1);
                if (length != drag.note().length()) {
                    replaceDragged(new SequencerSong.Note(drag.note().step(), length, drag.note().pitch(),
                        drag.note().instrument(), drag.note().velocity()));
                }
            }

            case MOVE -> {
                int newStep = Math.max(0, drag.note().step() + step - drag.startStep());
                int newPitch = Math.clamp(drag.note().pitch() + pitch - drag.startPitch(), LOWEST_PITCH,
                    HIGHEST_PITCH);
                if (newStep != drag.note().step() || newPitch != drag.note().pitch()) {
                    var moved = new SequencerSong.Note(newStep, drag.note().length(), newPitch,
                        drag.note().instrument(), drag.note().velocity());
                    boolean pitchChanged = newPitch != drag.note().pitch();
                    replaceDragged(moved);
                    drag = new Drag(DragKind.MOVE, moved, step, pitch);
                    if (pitchChanged) {
                        onPreview.accept(moved.instrument(), moved.pitch());
                    }
                }
            }
        }
    }

    private void replaceDragged(SequencerSong.Note replacement) {
        song.replaceNote(drag.note(), replacement);
        drag = new Drag(drag.kind(), replacement, drag.startStep(), drag.startPitch());
        edited();
    }

    private void finishDrag() {
        if (drag != null && drag.note() != null && song.notes().contains(drag.note())) {
            // Re-adding replaces any note the dragged one now covers the start of.
            song.removeNote(drag.note());
            song.addNote(drag.note());
            edited();
        }

        drag = null;
    }

    private void handleMove(MouseEvent event) {
        int pitch = pitchAt(event.getY());
        if (event.getY() < RULER_HEIGHT || pitch < LOWEST_PITCH || pitch > HIGHEST_PITCH) {
            onHover.accept("");
            return;
        }

        int step = Math.max(0, stepAt(event.getX()));
        int beat = step / SequencerSong.STEPS_PER_BEAT;
        onHover.accept(event.getX() < KEYBOARD_WIDTH
            ? pitchName(pitch)
            : L18n.localize(
                "railroad.music_sequencer.hover", pitchName(pitch), beat / song.beatsPerBar() + 1,
                beat % song.beatsPerBar() + 1, step % SequencerSong.STEPS_PER_BEAT + 1));
        SequencerSong.Note note = song.noteAt(step, pitch);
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
        graphics.setFont(Font.font(10));
        for (SequencerSong.Note note : song.notes()) {
            if (note.end() < firstStep || note.step() > lastStep || note.pitch() < bottomPitch
                || note.pitch() > topPitch)
                continue;

            drawNote(graphics, note, note.instrument() == current);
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

    private void drawNote(GraphicsContext graphics, SequencerSong.Note note, boolean current) {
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
        if (noteWidth > 26) {
            graphics.setFill(Color.WHITE.deriveColor(0, 1, 1, opacity));
            graphics.fillText(pitchName(note.pitch()), x + 4, y + ROW_HEIGHT - 3.5);
        }
    }

    private void drawKeyboard(GraphicsContext graphics, Color text, int bottomPitch, int topPitch, double height) {
        graphics.setFill(text.deriveColor(0, 1, 1, 0.08));
        graphics.fillRect(0, RULER_HEIGHT, KEYBOARD_WIDTH, height - RULER_HEIGHT);
        for (int pitch = bottomPitch; pitch <= topPitch; pitch++) {
            double y = yOf(pitch);
            boolean black = isBlackKey(pitch);
            graphics.setFill(black ? Color.web("#26272b") : Color.web("#ececef"));
            graphics.fillRect(0, y, black ? KEYBOARD_WIDTH * 0.62 : KEYBOARD_WIDTH, ROW_HEIGHT - 1);
            if (Math.floorMod(pitch, 12) == 0) {
                graphics.setFill(Color.web("#55575e"));
                graphics.fillText(pitchName(pitch), KEYBOARD_WIDTH - 22, y + ROW_HEIGHT - 3.5);
            }
        }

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

    private enum DragKind {
        MOVE,
        RESIZE,
        ERASE
    }

    private record Drag(DragKind kind, SequencerSong.Note note, int startStep, int startPitch) {
    }
}
