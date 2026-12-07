package dev.railroadide.railroad.ide.ui.region;

import dev.railroadide.railroad.minecraft.nbt.tag.NbtTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ByteArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.CompoundTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.IntArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ListTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.LongArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.type.NbtTagType;
import dev.railroadide.railroad.localization.L18n;
import javafx.scene.control.Label;
import javafx.scene.control.TreeCell;
import javafx.scene.layout.HBox;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.Locale;

/**
 * Shows a tag row as a type badge, its key or index, and a short value.
 */
public final class RegionTreeCell extends TreeCell<RegionTreeNode> {
    private static final int VALUE_PREVIEW_LENGTH = 200;

    private final Label badge = new Label();
    private final Label name = new Label();
    private final Label value = new Label();
    private final HBox content = new HBox(badge, name, value);

    /**
     * Creates an empty cell.
     */
    public RegionTreeCell() {
        getStyleClass().add("region-tree-cell");
        content.getStyleClass().add("region-tree-cell-content");
        badge.getStyleClass().add("region-type-badge");
        name.getStyleClass().add("region-key");
        value.getStyleClass().add("region-value");
    }

    /**
     * Describes the size of a container, such as {@code 3 entries}.
     *
     * @param tag the tag to describe
     * @return the localized description, or the SNBT value of a scalar tag
     */
    public static String summary(NbtTag tag) {
        return switch (tag) {
            case CompoundTag compound -> L18n.localize("railroad.nbt_viewer.summary.entries", compound.size());
            case ListTag list -> NbtTags.elementType(list) == NbtTagType.END
                ? L18n.localize("railroad.nbt_viewer.summary.empty_list")
                : L18n.localize("railroad.nbt_viewer.summary.list", list.size(),
                    NbtTags.displayName(NbtTags.elementType(list)));
            case ByteArrayTag array -> L18n.localize("railroad.nbt_viewer.summary.bytes", array.size());
            case IntArrayTag array -> L18n.localize("railroad.nbt_viewer.summary.ints", array.size());
            case LongArrayTag array -> L18n.localize("railroad.nbt_viewer.summary.longs", array.size());
            default -> NbtTags.snbt(tag, false, VALUE_PREVIEW_LENGTH);
        };
    }

    @Override
    protected void updateItem(RegionTreeNode node, boolean empty) {
        super.updateItem(node, empty);
        setText(null);
        if (empty || node == null) {
            setGraphic(null);
            return;
        }

        badge.getStyleClass().removeIf(style -> style.startsWith("region-type-") && !style.equals("region-type-badge"));
        name.getStyleClass().remove("region-error");
        badge.setGraphic(null);
        badge.setText("");
        value.setText("");
        name.setText(node.name());
        switch (node.kind()) {
            case TAG -> {
                NbtTagType type = NbtTags.type(node.tag());
                badge.setText(badgeText(type));
                badge.getStyleClass().add(styleClass(type));
                value.setText(summary(node.tag()));
            }

            case RANGE -> badge.setText("…");
            case CHUNK -> {
                badge.setGraphic(new FontIcon(FontAwesomeSolid.CUBE));
                badge.getStyleClass().add("region-type-chunk");
            }

            case ERROR -> {
                badge.setGraphic(new FontIcon(FontAwesomeSolid.EXCLAMATION_TRIANGLE));
                name.getStyleClass().add("region-error");
            }
        }

        setGraphic(content);
    }

    /**
     * Creates the coloured badge that marks a tag type, such as {@code B} for a byte.
     *
     * @param type the tag type
     * @return a new badge for the type
     */
    public static Label typeIcon(NbtTagType type) {
        var icon = new Label(badgeText(type));
        icon.getStyleClass().addAll("region-type-badge", styleClass(type));
        return icon;
    }

    private static String styleClass(NbtTagType type) {
        return "region-type-" + type.name().toLowerCase(Locale.ROOT).replace('_', '-');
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
