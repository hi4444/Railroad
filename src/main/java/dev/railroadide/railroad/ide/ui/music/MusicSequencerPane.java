package dev.railroadide.railroad.ide.ui.music;

import dev.railroadide.railroad.Railroad;
import dev.railroadide.railroad.localization.L18n;
import dev.railroadide.railroad.minecraft.music.AudioPreviewPlayer;
import dev.railroadide.railroad.minecraft.music.AudioSampleLoader;
import dev.railroadide.railroad.minecraft.music.ResourcePackSoundExporter;
import dev.railroadide.railroad.minecraft.music.FeedbackSounds;
import dev.railroadide.railroad.minecraft.music.SampledInstrument;
import dev.railroadide.railroad.minecraft.music.SequencerSong;
import dev.railroadide.railroad.minecraft.music.SequencerSongFormat;
import dev.railroadide.railroad.minecraft.music.SongRenderer;
import dev.railroadide.railroad.minecraft.music.SynthVoice;
import dev.railroadide.railroad.minecraft.music.WavWriter;
import dev.railroadide.railroad.minecraft.music.vorbis.VorbisEncoder;
import dev.railroadide.railroad.settings.Settings;
import dev.railroadide.railroad.ui.RRButton;
import dev.railroadide.railroad.ui.RRCheckBox;
import dev.railroadide.railroad.ui.RRTextField;
import dev.railroadide.railroad.ui.localized.LocalizedLabel;
import dev.railroadide.railroad.ui.localized.LocalizedMenuItem;
import dev.railroadide.railroad.ui.localized.LocalizedTooltip;
import dev.railroadide.railroad.ui.styling.ButtonVariant;
import dev.railroadide.railroad.window.DialogBuilder;
import dev.railroadide.railroad.window.WindowBuilder;
import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.ListCell;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;

import javax.sound.sampled.Mixer;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/**
 * Music sequencer: notes are drawn on a piano roll, played by built-in synth voices, recorded instruments or custom
 * sound files, and exported as mono Ogg Vorbis files for Minecraft, optionally straight into a resource pack with a
 * {@code sounds.json} entry.
 * <p>
 * A sequencer opened on a {@code .music.json} file saves changes to it automatically. One opened from the Tools menu
 * with {@link #untitled(Path)} has no file and keeps the song only while it is open.
 */
public final class MusicSequencerPane extends BorderPane {
    /**
     * Note lengths offered in the toolbar, in steps.
     */
    public static final List<Integer> NOTE_LENGTHS = List.of(1, 2, 3, 4, 6, 8, 12, 16);

    private static final float[] DELETE_SOUND = FeedbackSounds.pop(SongRenderer.SAMPLE_RATE);
    private static final KeyCombination SAVE_SHORTCUT = new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN);
    private static final Duration AUTO_SAVE_DELAY = Duration.millis(750);
    private static final String UNTITLED_NAME = "song";

    private final SequencerSong song;
    private final PianoRollGrid grid;
    private final AudioPreviewPlayer player = new AudioPreviewPlayer();
    private final PauseTransition autoSave = new PauseTransition(AUTO_SAVE_DELAY);
    private final AtomicInteger renderGeneration = new AtomicInteger();
    private final ComboBox<Integer> instrumentBox = new ComboBox<>();
    private final ComboBox<Integer> lengthBox = new ComboBox<>();
    private final Spinner<Double> tempoSpinner = new Spinner<>();
    private final Spinner<Integer> volumeSpinner = new Spinner<>();
    private final RRButton playButton = toolButton("railroad.music_sequencer.play", FontAwesomeSolid.PLAY);
    private final LocalizedLabel summaryLabel = new LocalizedLabel("");
    private final LocalizedLabel messageLabel = new LocalizedLabel("");
    private final LocalizedLabel hoverLabel = new LocalizedLabel("");
    private final AnimationTimer playheadTimer = new AnimationTimer() {
        @Override
        public void handle(long now) {
            if (player.isPlaying()) {
                SequencerSong heard = playingSong == null ? song : playingSong;
                int playedStep = (int) (player.position() / (heard.secondsPerStep() * SongRenderer.SAMPLE_RATE));
                grid.followPlayback(heard.songStep(playedStep));
            }
        }
    };

    private Path file;
    private Path directory;
    private SongRenderer renderer;
    private SequencerSong playingSong;
    private boolean dirty;
    private boolean closed;
    private boolean showingSelectionVolume;

    /**
     * Opens a song file. An empty file starts a new song; a file that cannot be read is shown as an error and never
     * overwritten.
     *
     * @param file the {@code .music.json} file
     */
    public MusicSequencerPane(Path file) {
        this.file = file;
        this.directory = file.toAbsolutePath().getParent();
        this.renderer = new SongRenderer(directory);
        getStyleClass().add("music-sequencer");
        SequencerSong loaded;
        try {
            loaded = SequencerSongFormat.read(file);
        } catch (IOException exception) {
            Railroad.LOGGER.warn("Failed to read music sequence {}", file, exception);
            loaded = null;
            var error = new LocalizedLabel("railroad.music_sequencer.error.read", Objects.requireNonNullElse(
                exception.getMessage(), exception.toString()));
            error.setWrapText(true);
            error.getStyleClass().add("music-sequencer-error");
            setCenter(error);
        }

        song = loaded;
        grid = song == null ? null : new PianoRollGrid(song, this::selectedInstrument, this::newNoteLength);
        if (song == null)
            return;

        showEditor();
    }

    private MusicSequencerPane(Path directory, SequencerSong song) {
        this.directory = directory;
        this.renderer = new SongRenderer(directory);
        getStyleClass().add("music-sequencer");
        this.song = song;
        this.grid = new PianoRollGrid(song, this::selectedInstrument, this::newNoteLength);
        showEditor();
    }

    /**
     * Starts a new song that is not saved to a file. It is kept only while the sequencer is open and is shared by
     * exporting it.
     *
     * @param directory the folder that file choosers and resource pack exports start in, usually the project folder,
     *            or null for none
     * @return a sequencer showing an empty song
     */
    public static MusicSequencerPane untitled(Path directory) {
        return new MusicSequencerPane(directory, new SequencerSong());
    }

    private void showEditor() {
        autoSave.setOnFinished(_ -> saveIfFileExists());
        setTop(createToolbar());
        setCenter(grid);
        setBottom(createStatusBar());
        configureGrid();
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
        updateSummary();
        int middlePitch = (int) Math.round(song.notes().stream().mapToInt(SequencerSong.Note::pitch).average()
            .orElse(60));
        Platform.runLater(() -> grid.centerOnPitch(middlePitch));
    }

    /**
     * Returns the edited file.
     *
     * @return the song file, or null for a song opened with {@link #untitled(Path)}
     */
    public Path getFile() {
        return file;
    }

    /**
     * Points the sequencer at the song file's new location after a rename or move. Custom sounds stay relative to the
     * new folder.
     *
     * @param file the new location
     */
    public void setFile(Path file) {
        this.file = Objects.requireNonNull(file);
        this.directory = file.toAbsolutePath().getParent();
        this.renderer = new SongRenderer(directory);
    }

    /**
     * Returns the song being edited.
     *
     * @return the song, or null when the file could not be read
     */
    public SequencerSong getSong() {
        return song;
    }

    /**
     * Writes the song to its file if it has unsaved changes. Does nothing for a song without a file.
     */
    public void save() {
        autoSave.stop();
        if (song == null || file == null || !dirty)
            return;

        try {
            SequencerSongFormat.write(song, file);
            dirty = false;
            messageLabel.setKey("railroad.music_sequencer.saved");
        } catch (IOException exception) {
            Railroad.LOGGER.error("Failed to save music sequence {}", file, exception);
            messageLabel.setKey("railroad.music_sequencer.error.save", exception.getMessage());
        }

        updateSummary();
    }

    private void saveIfFileExists() {
        if (song != null && (file == null || !Files.exists(file))) {
            autoSave.stop();
            return;
        }

        save();
    }

    /**
     * Tells whether there are changes not yet written to the file.
     *
     * @return whether the song has unsaved changes
     */
    public boolean isDirty() {
        return dirty;
    }

    /**
     * Saves pending changes, stops playback and releases the audio output; safe to repeat.
     */
    public void close() {
        if (closed)
            return;

        closed = true;
        saveIfFileExists();
        renderGeneration.incrementAndGet();
        playheadTimer.stop();
        player.close();
    }

    /**
     * Records a change made to the song: redraws, updates the summary and schedules an automatic save.
     */
    public void edited() {
        dirty = true;
        renderGeneration.incrementAndGet();
        messageLabel.setKey("");
        grid.refresh();
        updateSummary();
        autoSave.playFromStart();
    }

    private HBox createToolbar() {
        playButton.setOnAction(_ -> togglePlayback());
        RRButton rewind = toolButton("railroad.music_sequencer.rewind", FontAwesomeSolid.STEP_BACKWARD);
        rewind.setOnAction(_ -> {
            stopPlayback();
            grid.setPlayheadStep(0);
        });

        tempoSpinner.setValueFactory(new SpinnerValueFactory.DoubleSpinnerValueFactory(20, 400,
            song.beatsPerMinute(), 1));
        tempoSpinner.setEditable(true);
        tempoSpinner.setPrefWidth(84);
        tempoSpinner.setTooltip(new LocalizedTooltip("railroad.music_sequencer.tempo.tooltip"));
        tempoSpinner.valueProperty().addListener((_, _, tempo) -> {
            if (tempo != null && tempo != song.beatsPerMinute()) {
                song.setBeatsPerMinute(tempo);
                edited();
            }
        });

        refreshInstruments(0);
        instrumentBox.setCellFactory(_ -> new InstrumentCell());
        instrumentBox.setButtonCell(new InstrumentCell());
        instrumentBox.setTooltip(new LocalizedTooltip("railroad.music_sequencer.instrument.tooltip"));
        instrumentBox.valueProperty().addListener((_, _, _) -> {
            updateLengthBox();
            grid.refresh();
        });

        lengthBox.getItems().setAll(NOTE_LENGTHS);
        lengthBox.setValue(NOTE_LENGTHS.getFirst());
        lengthBox.setCellFactory(_ -> new LengthCell());
        lengthBox.setButtonCell(new LengthCell());
        lengthBox.setTooltip(new LocalizedTooltip("railroad.music_sequencer.length.tooltip"));
        updateLengthBox();

        volumeSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 100, 100, 5));
        volumeSpinner.setEditable(true);
        volumeSpinner.setPrefWidth(76);
        volumeSpinner.setTooltip(new LocalizedTooltip("railroad.music_sequencer.note_volume.tooltip"));
        volumeSpinner.valueProperty().addListener((_, _, volume) -> {
            if (volume != null && !showingSelectionVolume) {
                grid.setSelectionVelocity(volume);
            }
        });

        RRButton addInstrument = toolButton("railroad.music_sequencer.instrument.add", FontAwesomeSolid.PLUS);
        addInstrument.setOnAction(_ -> createAddInstrumentMenu().show(addInstrument, Side.BOTTOM, 0, 0));
        RRButton instrumentSettings = toolButton("railroad.music_sequencer.instrument.settings",
            FontAwesomeSolid.SLIDERS_H);
        instrumentSettings.setOnAction(_ -> showInstrumentDialog(selectedInstrument()));
        RRButton toolToggle = toolButton("railroad.music_sequencer.tool.draw", FontAwesomeSolid.PENCIL_ALT);
        toolToggle.setOnAction(_ -> toggleTool(toolToggle));
        RRButton editButton = toolButton("railroad.music_sequencer.edit", FontAwesomeSolid.MAGIC);
        editButton.setOnAction(_ -> createEditMenu().show(editButton, Side.BOTTOM, 0, 0));
        RRButton loopButton = toolButton("railroad.music_sequencer.loop.add", FontAwesomeSolid.REDO);
        loopButton.setOnAction(_ -> addLoop());
        RRButton outputButton = toolButton("railroad.music_sequencer.output", FontAwesomeSolid.HEADPHONES);
        outputButton.setOnAction(_ -> createOutputMenu().show(outputButton, Side.BOTTOM, 0, 0));
        RRButton saveButton = toolButton("railroad.music_sequencer.save", FontAwesomeSolid.SAVE);
        saveButton.setOnAction(_ -> {
            dirty = true;
            save();
        });

        saveButton.setVisible(file != null);
        saveButton.setManaged(file != null);

        var export = new RRButton("railroad.music_sequencer.export", FontAwesomeSolid.FILE_EXPORT);
        export.setVariant(ButtonVariant.SECONDARY);
        export.setOnAction(_ -> createExportMenu().show(export, Side.BOTTOM, 0, 0));

        var tempoLabel = new LocalizedLabel("railroad.music_sequencer.tempo");
        var volumeLabel = new LocalizedLabel("railroad.music_sequencer.note_volume");
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var toolbar = new HBox(playButton, rewind, tempoLabel, tempoSpinner, instrumentBox, addInstrument,
            instrumentSettings, lengthBox, volumeLabel, volumeSpinner, toolToggle, editButton, loopButton, outputButton,
            saveButton, spacer,
            export);
        toolbar.getChildren().forEach(child -> {
            if (child instanceof Region region && child != spacer) {
                region.setMinWidth(Region.USE_PREF_SIZE);
            }
        });

        toolbar.getStyleClass().add("music-sequencer-toolbar");
        return toolbar;
    }

    private HBox createStatusBar() {
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var statusBar = new HBox(summaryLabel, messageLabel, spacer, hoverLabel);
        statusBar.getStyleClass().add("music-sequencer-status");
        return statusBar;
    }

    private void configureGrid() {
        grid.setFocusTraversable(true);
        grid.setOnEdited(this::edited);
        grid.setOnPreview(this::previewNote);
        grid.setOnDelete(_ -> playDeleteSound());
        grid.setNoteVelocity(volumeSpinner::getValue);
        grid.setOnSelectionChanged(() -> {
            updateSummary();
            showSelectionVolume();
        });

        grid.setOnLoopMenu((loop, position) -> createLoopMenu(loop).show(grid, position.getX(), position.getY()));
        grid.setOnSeek(step -> {
            boolean playing = player.isPlaying();
            grid.setPlayheadStep(step);
            if (playing) {
                startPlayback();
            }
        });

        grid.setOnHover(hoverLabel::setText);
    }

    private int selectedInstrument() {
        Integer value = instrumentBox.getValue();
        return value == null ? 0 : Math.min(value, song.instruments().size() - 1);
    }

    private boolean selectedIsPercussion() {
        return song.instruments().get(selectedInstrument()).isPercussion();
    }

    private int newNoteLength() {
        return selectedIsPercussion() ? 1 : lengthBox.getValue();
    }

    private void updateLengthBox() {
        boolean percussion = selectedIsPercussion();
        if (percussion == lengthBox.isDisable())
            return;

        lengthBox.setDisable(percussion);
        messageLabel.setKey(percussion ? "railroad.music_sequencer.length.percussion" : "");
    }

    private void refreshInstruments(int selected) {
        instrumentBox.getItems().setAll(IntStream.range(0, song.instruments().size()).boxed().toList());
        instrumentBox.setValue(Math.clamp(selected, 0, song.instruments().size() - 1));
    }

    private void updateSummary() {
        double seconds = song.playedLengthInSteps() * song.secondsPerStep();
        String length = String.format(Locale.ROOT, "%d:%04.1f", (int) seconds / 60, seconds % 60);
        int selected = grid == null ? 0 : grid.selectedNotes().size();
        if (selected > 0) {
            summaryLabel.setKey("railroad.music_sequencer.summary.selected", song.notes().size(),
                song.instruments().size(), length, selected);
        } else {
            summaryLabel.setKey("railroad.music_sequencer.summary", song.notes().size(), song.instruments().size(),
                length);
        }
    }

    private void showSelectionVolume() {
        List<SequencerSong.Note> selected = grid.selectedNotes();
        if (selected.isEmpty())
            return;

        showingSelectionVolume = true;
        try {
            volumeSpinner.getValueFactory().setValue(selected.getLast().velocity());
        } finally {
            showingSelectionVolume = false;
        }
    }

    private void toggleTool(RRButton toolToggle) {
        boolean select = grid.getTool() == PianoRollGrid.Tool.DRAW;
        grid.setTool(select ? PianoRollGrid.Tool.SELECT : PianoRollGrid.Tool.DRAW);
        toolToggle.setIcon(select ? FontAwesomeSolid.MOUSE_POINTER : FontAwesomeSolid.PENCIL_ALT);
        ((LocalizedTooltip) toolToggle.getTooltip())
            .setKey(select ? "railroad.music_sequencer.tool.select" : "railroad.music_sequencer.tool.draw");
    }

    private ContextMenu createEditMenu() {
        boolean empty = grid.selectedNotes().isEmpty();
        var menu = new ContextMenu();
        menu.getItems().addAll(editItem("select_all", false, grid::selectAll),
            editItem("delete", empty, grid::deleteSelection), editItem("duplicate", empty, grid::duplicateSelection),
            editItem("copy", empty, grid::copySelection), editItem("paste", false, grid::pasteAtPlayhead),
            new SeparatorMenuItem(), editItem("transpose_up", empty, () -> grid.shiftSelection(0, 1)),
            editItem("transpose_down", empty, () -> grid.shiftSelection(0, -1)),
            editItem("octave_up", empty, () -> grid.shiftSelection(0, 12)),
            editItem("octave_down", empty, () -> grid.shiftSelection(0, -12)),
            editItem("later", empty, () -> grid.shiftSelection(1, 0)),
            editItem("earlier", empty, () -> grid.shiftSelection(-1, 0)), new SeparatorMenuItem(),
            editItem("bend_up", empty, () -> grid.bendSelection(1)),
            editItem("bend_down", empty, () -> grid.bendSelection(-1)),
            editItem("bend_reset", empty, grid::resetSelectionBend));
        return menu;
    }

    private static MenuItem editItem(String name, boolean disabled, Runnable action) {
        var item = new LocalizedMenuItem("railroad.music_sequencer.edit." + name);
        item.setDisable(disabled);
        item.setOnAction(_ -> action.run());
        return item;
    }

    private void addLoop() {
        int start = grid.selectionStart();
        int end = grid.selectionEnd();
        if (start < 0) {
            int stepsPerBar = SequencerSong.STEPS_PER_BEAT * song.beatsPerBar();
            start = grid.getPlayheadStep() - grid.getPlayheadStep() % stepsPerBar;
            end = start + stepsPerBar;
        }

        int loopStart = start;
        int loopEnd = end;
        askLoopTimes(2, times -> {
            if (song.addLoop(new SequencerSong.Loop(loopStart, loopEnd, times))) {
                edited();
            } else {
                messageLabel.setKey("railroad.music_sequencer.loop.overlaps");
            }
        });
    }

    private ContextMenu createLoopMenu(SequencerSong.Loop loop) {
        var times = new LocalizedMenuItem("railroad.music_sequencer.loop.times");
        times.setOnAction(_ -> askLoopTimes(loop.times(), newTimes -> {
            if (song.replaceLoop(loop, loop.withTimes(newTimes))) {
                edited();
            }
        }));

        var remove = new LocalizedMenuItem("railroad.music_sequencer.loop.remove");
        remove.setOnAction(_ -> {
            if (song.removeLoop(loop)) {
                edited();
            }
        });

        return new ContextMenu(times, remove);
    }

    private void askLoopTimes(int current, IntConsumer onChosen) {
        var times = new Spinner<Integer>(1, SequencerSong.Loop.MAXIMUM_TIMES, current);
        times.setEditable(true);
        WindowBuilder.createDialog("railroad.music_sequencer.loop.title",
            DialogBuilder.create().title("railroad.music_sequencer.loop.title")
                .contentNode(form(List.of(row("railroad.music_sequencer.loop.times_label", times))))
                .onConfirm(() -> onChosen.accept(times.getValue())));
    }

    private void handleKey(KeyEvent event) {
        if (SAVE_SHORTCUT.match(event)) {
            dirty = true;
            save();
            event.consume();
            return;
        }

        if (event.getTarget() instanceof TextInputControl)
            return;

        if (!handleEditKey(event)) {
            switch (event.getCode()) {
                case SPACE -> togglePlayback();
                case HOME -> {
                    stopPlayback();
                    grid.setPlayheadStep(0);
                }

                default -> {
                    return;
                }
            }
        }

        event.consume();
    }

    private boolean handleEditKey(KeyEvent event) {
        boolean shortcut = event.isShortcutDown();
        int steps = event.isShiftDown() ? SequencerSong.STEPS_PER_BEAT : 1;
        int semitones = event.isShiftDown() ? 12 : 1;
        return switch (event.getCode()) {
            case A -> shortcut && run(grid::selectAll);
            case C -> shortcut && grid.copySelection() > 0;
            case V -> shortcut && grid.pasteAtPlayhead() > 0;
            case D -> shortcut && grid.duplicateSelection();
            case DELETE, BACK_SPACE -> grid.deleteSelection() > 0;
            case ESCAPE -> !grid.selectedNotes().isEmpty() && run(grid::clearSelection);
            case LEFT -> grid.shiftSelection(-steps, 0);
            case RIGHT -> grid.shiftSelection(steps, 0);
            case UP -> event.isAltDown() ? grid.bendSelection(1) : grid.shiftSelection(0, semitones);
            case DOWN -> event.isAltDown() ? grid.bendSelection(-1) : grid.shiftSelection(0, -semitones);
            default -> false;
        };
    }

    private static boolean run(Runnable action) {
        action.run();
        return true;
    }

    private void togglePlayback() {
        if (player.isPlaying()) {
            stopPlayback();
        } else {
            startPlayback();
        }
    }

    private void startPlayback() {
        player.stop();
        int generation = renderGeneration.incrementAndGet();
        SequencerSong snapshot = copyOfSong();
        int startStep = grid.getPlayheadStep() >= song.lengthInSteps() ? 0 : grid.getPlayheadStep();
        messageLabel.setKey("railroad.music_sequencer.rendering");
        SongRenderer songRenderer = renderer;
        Thread.ofVirtual().name("music-render").start(() -> {
            try {
                float[] samples = songRenderer.render(snapshot);
                int startSample = (int) Math
                    .round(snapshot.playedStep(startStep) * snapshot.secondsPerStep() * SongRenderer.SAMPLE_RATE);
                Platform.runLater(() -> {
                    if (generation != renderGeneration.get() || closed)
                        return;

                    try {
                        playingSong = snapshot;
                        player.play(samples, startSample, () -> Platform.runLater(this::playbackFinished));
                        messageLabel.setKey("");
                        showPlaying(true);
                    } catch (Exception exception) {
                        reportFailure("railroad.music_sequencer.error.audio", exception);
                    }
                });
            } catch (IOException exception) {
                Platform.runLater(() -> reportFailure("railroad.music_sequencer.error.sound", exception));
            }
        });
    }

    private void stopPlayback() {
        renderGeneration.incrementAndGet();
        player.stop();
        showPlaying(false);
    }

    private void playbackFinished() {
        showPlaying(false);
        grid.setPlayheadStep(song.lengthInSteps());
    }

    private void showPlaying(boolean playing) {
        playButton.setIcon(playing ? FontAwesomeSolid.STOP : FontAwesomeSolid.PLAY);
        ((LocalizedTooltip) playButton.getTooltip()).setKey(playing
            ? "railroad.music_sequencer.stop"
            : "railroad.music_sequencer.play");
        if (playing) {
            playheadTimer.start();
        } else {
            playheadTimer.stop();
        }
    }

    private void playDeleteSound() {
        if (!player.isPlaying() && Settings.MUSIC_SEQUENCER_NOTE_DELETE_SOUND.getValue()) {
            player.preview(DELETE_SOUND);
        }
    }

    private void previewNote(int instrument, int pitch) {
        if (player.isPlaying() || instrument >= song.instruments().size())
            return;

        SequencerSong.Instrument settings = song.instruments().get(instrument);
        try {
            float[] samples = renderer.renderNote(settings, pitch, 0.35);
            float gain = settings.volume() / 100f * 0.5f;
            for (int index = 0; index < samples.length; index++) {
                samples[index] *= gain;
            }

            player.preview(samples);
        } catch (IOException exception) {
            reportFailure("railroad.music_sequencer.error.sound", exception);
        }
    }

    private void reportFailure(String key, Exception exception) {
        Railroad.LOGGER.warn("Music sequencer operation failed for {}", file, exception);
        messageLabel.setKey(key, Objects.requireNonNullElse(exception.getMessage(), exception.toString()));
        showPlaying(false);
    }

    private ContextMenu createAddInstrumentMenu() {
        var menu = new ContextMenu();
        for (SampledInstrument sampled : SampledInstrument.values()) {
            var item = new MenuItem(
                L18n.localize("railroad.music_sequencer.instrument.add_sampled", sampled.displayName()));
            item.setOnAction(_ -> {
                int index = song.addInstrument(SequencerSong.Instrument.sampled(sampled));
                refreshInstruments(index);
                edited();
            });

            menu.getItems().add(item);
        }

        menu.getItems().add(new SeparatorMenuItem());
        for (SynthVoice voice : SynthVoice.values()) {
            var item = new MenuItem(
                L18n.localize("railroad.music_sequencer.instrument.add_synth", voice.displayName()));
            item.setOnAction(_ -> {
                int index = song.addInstrument(SequencerSong.Instrument.synth(voice));
                refreshInstruments(index);
                edited();
            });

            menu.getItems().add(item);
        }

        var custom = new LocalizedMenuItem("railroad.music_sequencer.instrument.add_sound");
        custom.setOnAction(_ -> addCustomSound());
        menu.getItems().addAll(new SeparatorMenuItem(), custom);
        return menu;
    }

    private ContextMenu createOutputMenu() {
        var group = new ToggleGroup();
        var systemDefault = new RadioMenuItem(L18n.localize("railroad.music_sequencer.output.default"));
        systemDefault.setToggleGroup(group);
        systemDefault.setSelected(AudioPreviewPlayer.getOutputDeviceName() == null);
        systemDefault.setOnAction(_ -> chooseOutput(null));
        var menu = new ContextMenu(systemDefault, new SeparatorMenuItem());
        for (Mixer.Info device : AudioPreviewPlayer.outputDevices()) {
            var item = new RadioMenuItem(device.getName());
            item.setToggleGroup(group);
            item.setSelected(device.getName().equals(AudioPreviewPlayer.getOutputDeviceName()));
            item.setOnAction(_ -> chooseOutput(device.getName()));
            menu.getItems().add(item);
        }

        return menu;
    }

    private void chooseOutput(String deviceName) {
        AudioPreviewPlayer.setOutputDeviceName(deviceName);
        messageLabel.setKey("railroad.music_sequencer.output.chosen",
            deviceName == null ? L18n.localize("railroad.music_sequencer.output.default") : deviceName);
        if (player.isPlaying()) {
            startPlayback();
        }
    }

    private void addCustomSound() {
        var chooser = new FileChooser();
        chooser.setTitle(L18n.localize(
            "railroad.music_sequencer.instrument.add_sound"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Audio",
            AudioSampleLoader.SUPPORTED_EXTENSIONS.stream().map(extension -> "*." + extension).toList()));
        if (directory != null && Files.isDirectory(directory)) {
            chooser.setInitialDirectory(directory.toFile());
        }

        File chosen = chooser.showOpenDialog(getScene() == null ? null : getScene().getWindow());
        if (chosen == null)
            return;

        String stored = storedSoundPath(chosen.toPath());
        String name = chosen.getName().replaceFirst("\\.[^.]*$", "");
        try {
            renderer.renderNote(SequencerSong.Instrument.sound(name, stored, 60), 60, 0.1);
        } catch (IOException exception) {
            reportFailure("railroad.music_sequencer.error.sound", exception);
            return;
        }

        int index = song.addInstrument(SequencerSong.Instrument.sound(name, stored, 60));
        refreshInstruments(index);
        edited();
    }

    private String storedSoundPath(Path sound) {
        Path absolute = sound.toAbsolutePath().normalize();
        if (file != null && directory != null && absolute.getRoot() != null
            && absolute.getRoot().equals(directory.getRoot()))
            return directory.relativize(absolute).toString().replace(File.separatorChar, '/');

        return absolute.toString();
    }

    private void showInstrumentDialog(int instrument) {
        SequencerSong.Instrument current = song.instruments().get(instrument);
        RRTextField name = textField(current.name());
        var volume = new Slider(0, 100, current.volume());
        volume.setShowTickLabels(true);
        volume.setMajorTickUnit(25);
        var muted = new RRCheckBox("railroad.music_sequencer.instrument.muted");
        muted.setSelected(current.muted());
        var rootPitch = new ComboBox<Integer>();
        rootPitch.getItems().setAll(IntStream.rangeClosed(PianoRollGrid.LOWEST_PITCH, PianoRollGrid.HIGHEST_PITCH)
            .boxed().toList());
        rootPitch.setValue(Math.clamp(current.rootPitch(), PianoRollGrid.LOWEST_PITCH, PianoRollGrid.HIGHEST_PITCH));
        rootPitch.setCellFactory(_ -> new PitchCell());
        rootPitch.setButtonCell(new PitchCell());
        rootPitch.setVisibleRowCount(12);
        SequencerSong.Effects effects = current.effects();
        Slider echo = amountSlider(effects.echo());
        Slider reverb = amountSlider(effects.reverb());
        Slider brightness = amountSlider(effects.brightness());
        Slider drive = amountSlider(effects.drive());
        var remove = new RRCheckBox("railroad.music_sequencer.instrument.remove");
        remove.setDisable(song.instruments().size() <= 1);
        LocalizedLabel source = current.isCustomSound()
            ? new LocalizedLabel("railroad.music_sequencer.instrument.source.sound", current.soundFile())
            : current.isSampled()
                ? new LocalizedLabel("railroad.music_sequencer.instrument.source.sampled",
                    current.sampled().displayName())
                : new LocalizedLabel("railroad.music_sequencer.instrument.source.synth", current.voice().displayName());
        List<FormRow> rows = new ArrayList<>(List.of(
            row("railroad.music_sequencer.instrument.name", name),
            row("railroad.music_sequencer.instrument.source", source),
            row("railroad.music_sequencer.instrument.volume", volume)));
        if (current.isCustomSound()) {
            rows.add(row("railroad.music_sequencer.instrument.root_pitch", rootPitch));
        }

        rows.add(row("railroad.music_sequencer.effects.echo", echo));
        rows.add(row("railroad.music_sequencer.effects.reverb", reverb));
        rows.add(row("railroad.music_sequencer.effects.brightness", brightness));
        rows.add(row("railroad.music_sequencer.effects.drive", drive));
        rows.add(row("", muted));
        rows.add(row("", remove));
        WindowBuilder.createDialog("railroad.music_sequencer.instrument.settings", DialogBuilder.create()
            .title("railroad.music_sequencer.instrument.settings")
            .contentNode(form(rows))
            .onConfirm(() -> {
                if (remove.isSelected() && song.removeInstrument(instrument)) {
                    refreshInstruments(Math.max(0, instrument - 1));
                } else {
                    String newName = name.getText().isBlank() ? current.name() : name.getText().trim();
                    var newEffects = new SequencerSong.Effects((int) Math.round(echo.getValue()),
                        (int) Math.round(reverb.getValue()), (int) Math.round(brightness.getValue()),
                        (int) Math.round(drive.getValue()));
                    song.setInstrument(instrument, current.withSettings(newName, (int) Math.round(volume.getValue()),
                        muted.isSelected(), rootPitch.getValue()).withEffects(newEffects));
                    refreshInstruments(instrument);
                }

                renderer.clearSounds();
                edited();
            }));
    }

    private ContextMenu createExportMenu() {
        var ogg = new LocalizedMenuItem("railroad.music_sequencer.export.ogg");
        ogg.setOnAction(_ -> exportToFile(true));
        var wav = new LocalizedMenuItem("railroad.music_sequencer.export.wav");
        wav.setOnAction(_ -> exportToFile(false));
        var pack = new LocalizedMenuItem("railroad.music_sequencer.export.resource_pack");
        pack.setOnAction(_ -> showResourcePackDialog());
        return new ContextMenu(ogg, wav, pack);
    }

    private void exportToFile(boolean ogg) {
        var chooser = new FileChooser();
        String extension = ogg ? "ogg" : "wav";
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(extension.toUpperCase(Locale.ROOT),
            "*." + extension));
        chooser.setInitialFileName(baseName() + "." + extension);
        if (directory != null && Files.isDirectory(directory)) {
            chooser.setInitialDirectory(directory.toFile());
        }

        File chosen = chooser.showSaveDialog(getScene() == null ? null : getScene().getWindow());
        if (chosen == null)
            return;

        SequencerSong snapshot = copyOfSong();
        runExport(() -> {
            float[] samples = renderer.render(snapshot);
            byte[] data = ogg
                ? VorbisEncoder.encode(samples, SongRenderer.SAMPLE_RATE, VorbisEncoder.DEFAULT_QUALITY)
                : WavWriter.write(samples, SongRenderer.SAMPLE_RATE);
            Files.write(chosen.toPath(), data);
            return chosen.toPath();
        }, null);
    }

    private void showResourcePackDialog() {
        RRTextField namespace = textField("minecraft");
        RRTextField soundPath = textField("music/" + baseName().toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9_.-]+", "_"));
        RRTextField subtitle = textField("");
        var quality = new Spinner<Integer>(VorbisEncoder.MINIMUM_QUALITY, VorbisEncoder.MAXIMUM_QUALITY,
            VorbisEncoder.DEFAULT_QUALITY);
        RRTextField target = textField(Objects.toString(defaultExportRoot(), ""));
        HBox.setHgrow(target, Priority.ALWAYS);
        var browse = new RRButton("railroad.music_sequencer.export.browse");
        browse.setOnAction(_ -> {
            var chooser = new DirectoryChooser();
            var initial = new File(target.getText());
            if (initial.isDirectory()) {
                chooser.setInitialDirectory(initial);
            }

            File chosen = chooser.showDialog(getScene() == null ? null : getScene().getWindow());
            if (chosen != null) {
                target.setText(chosen.getAbsolutePath());
            }
        });

        var hint = new LocalizedLabel("railroad.music_sequencer.export.hint");
        hint.setWrapText(true);
        hint.setMaxWidth(460);
        hint.getStyleClass().add("music-sequencer-hint");
        GridPane form = form(List.of(
            row("railroad.music_sequencer.export.namespace", namespace),
            row("railroad.music_sequencer.export.sound_path", soundPath),
            row("railroad.music_sequencer.export.subtitle", subtitle),
            row("railroad.music_sequencer.export.quality", quality),
            row("railroad.music_sequencer.export.target", new HBox(6, target, browse)),
            row("", hint)));
        Stage dialog = WindowBuilder.createDialog("railroad.music_sequencer.export.resource_pack",
            DialogBuilder.create()
                .title("railroad.music_sequencer.export.resource_pack")
                .contentNode(form)
                .onConfirm(() -> exportToResourcePack(namespace.getText().trim(), soundPath.getText().trim(),
                    subtitle.getText().trim(), quality.getValue(), Path.of(target.getText().trim()))));
        Node confirm = dialog.getScene() == null ? null : dialog.getScene().lookup(".rr-button.success");
        if (confirm != null) {
            Runnable validate = () -> confirm.setDisable(!ResourcePackSoundExporter.NAMESPACE.matcher(namespace
                .getText().trim()).matches() || !ResourcePackSoundExporter.SOUND_PATH.matcher(
                    soundPath.getText()
                        .trim())
                    .matches()
                || target.getText().isBlank());
            namespace.textProperty().addListener((_, _, _) -> validate.run());
            soundPath.textProperty().addListener((_, _, _) -> validate.run());
            target.textProperty().addListener((_, _, _) -> validate.run());
            validate.run();
        }
    }

    private void exportToResourcePack(String namespace, String soundPath, String subtitle, int quality, Path root) {
        String event = namespace + ":" + ResourcePackSoundExporter.eventName(soundPath);
        SequencerSong snapshot = copyOfSong();
        runExport(() -> {
            float[] samples = renderer.render(snapshot);
            byte[] ogg = VorbisEncoder.encode(samples, SongRenderer.SAMPLE_RATE, quality);
            return ResourcePackSoundExporter.export(root, namespace, soundPath, ogg, subtitle);
        }, event);
    }

    private void runExport(ExportTask task, String soundEvent) {
        messageLabel.setKey("railroad.music_sequencer.exporting");
        Thread.ofVirtual().name("music-export").start(() -> {
            try {
                Path written = task.run();
                Platform.runLater(() -> {
                    if (soundEvent == null) {
                        messageLabel.setKey("railroad.music_sequencer.export.done", written.getFileName());
                    } else {
                        messageLabel.setKey("railroad.music_sequencer.export.done_pack", written.getFileName(),
                            soundEvent);
                    }
                });
            } catch (IOException | RuntimeException exception) {
                Platform.runLater(() -> reportFailure("railroad.music_sequencer.error.export", exception));
            }
        });
    }

    private SequencerSong copyOfSong() {
        var copy = new SequencerSong();
        copy.setTitle(song.title());
        copy.setBeatsPerMinute(song.beatsPerMinute());
        copy.setBeatsPerBar(song.beatsPerBar());
        copy.setInstrument(0, song.instruments().getFirst());
        for (int index = 1; index < song.instruments().size(); index++) {
            copy.addInstrument(song.instruments().get(index));
        }

        song.notes().forEach(copy::addNote);
        song.loops().forEach(copy::addLoop);
        return copy;
    }

    private String baseName() {
        if (file == null)
            return UNTITLED_NAME;

        String name = file.getFileName().toString();
        return name.endsWith("." + SequencerSongFormat.EXTENSION)
            ? name.substring(0, name.length() - SequencerSongFormat.EXTENSION.length() - 1)
            : name.replaceFirst("\\.[^.]*$", "");
    }

    private Path defaultExportRoot() {
        for (Path candidate = directory; candidate != null; candidate = candidate.getParent()) {
            Path resources = candidate.resolve("src").resolve("main").resolve("resources");
            if (Files.isDirectory(resources))
                return resources;
        }

        return directory;
    }

    private static Slider amountSlider(int value) {
        var slider = new Slider(0, 100, value);
        slider.setShowTickLabels(true);
        slider.setMajorTickUnit(25);
        return slider;
    }

    private static RRTextField textField(String text) {
        var field = new RRTextField();
        field.setText(text);
        field.setPrefColumnCount(24);
        return field;
    }

    private static FormRow row(String labelKey, Node field) {
        return new FormRow(labelKey, field);
    }

    private static GridPane form(List<FormRow> rows) {
        var grid = new GridPane();
        grid.getStyleClass().add("music-sequencer-form");
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(4, 0, 4, 0));
        for (int index = 0; index < rows.size(); index++) {
            FormRow row = rows.get(index);
            if (!row.labelKey().isEmpty()) {
                var label = new LocalizedLabel(row.labelKey());
                label.setMinWidth(Region.USE_PREF_SIZE);
                grid.add(label, 0, index);
            }

            grid.add(row.field(), 1, index);
            GridPane.setHgrow(row.field(), Priority.ALWAYS);
        }

        return grid;
    }

    private static RRButton toolButton(String key, FontAwesomeSolid icon) {
        var button = new RRButton("", icon);
        button.setVariant(ButtonVariant.GHOST);
        button.getStyleClass().add("toolbar-button");
        var tooltip = new LocalizedTooltip(key);
        button.setTooltip(tooltip);
        button.accessibleTextProperty().bind(tooltip.textProperty());
        return button;
    }

    @FunctionalInterface
    private interface ExportTask {
        Path run() throws IOException;
    }

    private record FormRow(String labelKey, Node field) {
    }

    private final class InstrumentCell extends ListCell<Integer> {
        @Override
        protected void updateItem(Integer instrument, boolean empty) {
            super.updateItem(instrument, empty);
            if (empty || instrument == null || instrument >= song.instruments().size()) {
                setText(null);
                setGraphic(null);
                return;
            }

            var swatch = new Rectangle(12, 12, PianoRollGrid.instrumentColor(instrument));
            swatch.setArcWidth(4);
            swatch.setArcHeight(4);
            setGraphic(swatch);
            SequencerSong.Instrument settings = song.instruments().get(instrument);
            setText(settings.muted()
                ? L18n.localize("railroad.music_sequencer.instrument.muted_name",
                    settings.name())
                : settings.name());
        }
    }

    private static final class LengthCell extends ListCell<Integer> {
        @Override
        protected void updateItem(Integer length, boolean empty) {
            super.updateItem(length, empty);
            setText(empty || length == null
                ? null
                : L18n.localize(
                    "railroad.music_sequencer.length", length));
        }
    }

    private static final class PitchCell extends ListCell<Integer> {
        @Override
        protected void updateItem(Integer pitch, boolean empty) {
            super.updateItem(pitch, empty);
            setText(empty || pitch == null ? null : PianoRollGrid.pitchName(pitch));
        }
    }
}
