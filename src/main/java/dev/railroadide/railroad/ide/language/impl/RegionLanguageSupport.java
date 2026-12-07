package dev.railroadide.railroad.ide.language.impl;

import dev.railroadide.railroad.ide.language.BaseBinaryLanguageSupport;
import dev.railroadide.railroad.ide.language.EditorOpenView;
import dev.railroadide.railroad.ide.sst.document.api.DocumentId;
import dev.railroadide.railroad.ide.ui.region.RegionViewerPane;
import dev.railroadide.railroad.plugin.spi.dto.Project;

import java.nio.file.Path;

/**
 * Opens Minecraft region files, which hold the chunks of a world, in the read-only region viewer.
 */
public class RegionLanguageSupport extends BaseBinaryLanguageSupport {
    /**
     * Shared instance of this language support implementation.
     */
    public static final RegionLanguageSupport INSTANCE = new RegionLanguageSupport();

    private RegionLanguageSupport() {
        super("region", "Region", "mca", "mcr", "mcc");
    }

    @Override
    public EditorOpenView open(Project project, DocumentId documentId, Path file) {
        return new EditorOpenView(new RegionViewerPane(file), null, languageId());
    }
}
