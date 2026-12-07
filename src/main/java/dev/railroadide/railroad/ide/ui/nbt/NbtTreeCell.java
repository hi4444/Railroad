package dev.railroadide.railroad.ide.ui.nbt;

import dev.railroadide.railroad.localization.L18n;
import dev.railroadide.railroad.minecraft.nbt.NbtTag;
import dev.railroadide.railroad.minecraft.nbt.NbtTagType;
import dev.railroadide.railroad.minecraft.nbt.SnbtWriter;
import javafx.scene.control.Label;
import javafx.scene.control.TreeCell;
import javafx.scene.layout.HBox;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.Locale;

/**
 * Shows a tag row as a type badge, its key or index, and a short value.
 */
public final class NbtTreeCell extends TreeCell<NbtNode> {
    private static final int VALUE_PREVIEW_LENGTH = 200;

    private final Label badge = new Label();
    private final Label name = new Label();
    private final Label value = new Label();
    private final HBox content = new HBox(badge, name, value);

    /**
     * Creates an empty cell.
     */
    public NbtTreeCell() {
        getStyleClass().add("nbt-tree-cell");
        content.getStyleClass().add("nbt-tree-cell-content");
        badge.getStyleClass().add("nbt-type-badge");
        name.getStyleClass().add("nbt-key");
        value.getStyleClass().add("nbt-value");
    }

    /**
     * Describes the size of a container, such as {@code 3 entries}.
     *
     * @param tag the tag to describe
     * @return the localized description, or the SNBT value of a scalar tag
     */
    public static String summary(NbtTag tag) {
        return switch (tag) {
            case NbtTag.CompoundTag compound -> L18n.localize("railroad.nbt_viewer.summary.entries", compound.size());
            case NbtTag.ListTag list -> list.elementType() == NbtTagType.END
                ? L18n.localize("railroad.nbt_viewer.summary.empty_list")
                : L18n.localize("railroad.nbt_viewer.summary.list", list.size(), list.elementType().displayName());
            case NbtTag.ByteArrayTag array -> L18n.localize("railroad.nbt_viewer.summary.bytes", array.size());
            case NbtTag.IntArrayTag array -> L18n.localize("railroad.nbt_viewer.summary.ints", array.size());
            case NbtTag.LongArrayTag array -> L18n.localize("railroad.nbt_viewer.summary.longs", array.size());
            default -> SnbtWriter.write(tag, false, VALUE_PREVIEW_LENGTH);
        };
    }

    @Override
    protected void updateItem(NbtNode node, boolean empty) {
        super.updateItem(node, empty);
        setText(null);
        if (empty || node == null) {
            setGraphic(null);
            return;
        }

        badge.getStyleClass().removeIf(style -> style.startsWith("nbt-type-") && !style.equals("nbt-type-badge"));
        name.getStyleClass().remove("nbt-error");
        badge.setGraphic(null);
        badge.setText("");
        value.setText("");
        name.setText(node.name());
        switch (node.kind()) {
            case TAG -> {
                NbtTagType type = node.tag().type();
                badge.setText(badgeText(type));
                badge.getStyleClass().add("nbt-type-" + type.name().toLowerCase(Locale.ROOT).replace('_', '-'));
                value.setText(summary(node.tag()));
            }

            case RANGE -> badge.setText("…");
            case CHUNK -> {
                badge.setGraphic(new FontIcon(FontAwesomeSolid.CUBE));
                badge.getStyleClass().add("nbt-type-chunk");
            }

            case ERROR -> {
                badge.setGraphic(new FontIcon(FontAwesomeSolid.EXCLAMATION_TRIANGLE));
                name.getStyleClass().add("nbt-error");
            }
        }

        setGraphic(content);
    }

    private static String badgeText(NbtTagType type) {
        return switch (type) {
            case END -> "";
            case BYTE -> "B";
            case SHORT -> "S";
            case INT -> "I";
            case LONG -> "L";
            case FLOAT -> "F";
            case DOUBLE -> "D";
            case STRING -> "\"\"";
            case BYTE_ARRAY -> "[B]";
            case INT_ARRAY -> "[I]";
            case LONG_ARRAY -> "[L]";
            case LIST -> "[ ]";
            case COMPOUND -> "{ }";
        };
    }
}
