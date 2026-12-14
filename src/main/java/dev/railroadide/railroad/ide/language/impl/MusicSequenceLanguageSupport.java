package dev.railroadide.railroad.ide.language.impl;

import dev.railroadide.railroad.ide.language.BaseBinaryLanguageSupport;
import dev.railroadide.railroad.ide.language.EditorOpenView;
import dev.railroadide.railroad.ide.sst.document.api.DocumentId;
import dev.railroadide.railroad.ide.ui.codeeditor.TextEditorPane;
import dev.railroadide.railroad.ide.ui.music.MusicSequencerPane;
import dev.railroadide.railroad.minecraft.music.SequencerSongFormat;
import dev.railroadide.railroad.plugin.spi.dto.Project;
import javafx.beans.property.ReadOnlyObjectWrapper;

import java.nio.file.Path;

/**
 * Opens music sequences ({@code .music.json}) in the piano-roll music sequencer.
 */
public class MusicSequenceLanguageSupport extends BaseBinaryLanguageSupport {
    /**
     * Shared instance of this language support implementation.
     */
    public static final MusicSequenceLanguageSupport INSTANCE = new MusicSequenceLanguageSupport();

    private MusicSequenceLanguageSupport() {
        super("music_sequence", "Music Sequence", SequencerSongFormat.EXTENSION);
    }

    @Override
    public EditorOpenView open(Project project, DocumentId documentId, Path file) {
        var sequencer = new MusicSequencerPane(file);
        return new EditorOpenView(
            sequencer,
            new ReadOnlyObjectWrapper<TextEditorPane>().getReadOnlyProperty(),
            null,
            languageId(),
            _ -> {
            },
            sequencer::setFile,
            sequencer::close);
    }
}
