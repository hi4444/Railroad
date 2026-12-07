package dev.railroadide.railroad.ide.language.impl;

import dev.railroadide.railroad.ide.language.BaseBinaryLanguageSupport;
import dev.railroadide.railroad.ide.language.EditorOpenView;
import dev.railroadide.railroad.ide.sst.document.api.DocumentId;
import dev.railroadide.railroad.ide.ui.nbt.NbtViewerPane;
import dev.railroadide.railroad.plugin.spi.dto.Project;

import java.nio.file.Path;

/**
 * Opens Minecraft NBT files, including structures, schematics, Bedrock files and region files, in the NBT viewer.
 */
public class NbtLanguageSupport extends BaseBinaryLanguageSupport {
    /**
     * Shared instance of this language support implementation.
     */
    public static final NbtLanguageSupport INSTANCE = new NbtLanguageSupport();

    private NbtLanguageSupport() {
        super("nbt", "NBT", "nbt", "dat", "dat_old", "schem", "schematic", "litematic", "mcstructure", "mca", "mcr",
            "mcc");
    }

    @Override
    public EditorOpenView open(Project project, DocumentId documentId, Path file) {
        return new EditorOpenView(new NbtViewerPane(file), null, languageId());
    }
}
