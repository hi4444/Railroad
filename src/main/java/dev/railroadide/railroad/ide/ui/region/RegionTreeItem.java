package dev.railroadide.railroad.ide.ui.region;

import dev.railroadide.railroad.minecraft.nbt.tag.NbtTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ByteArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ByteTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.CompoundTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.IntArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.IntTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ListTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.LongArrayTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.LongTag;
import javafx.collections.ObservableList;
import javafx.scene.control.TreeItem;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Tree row that creates its children on first access, so large files and regions open instantly. Containers with
 * more than {@link #PAGE_SIZE} children are split into range rows.
 */
public final class RegionTreeItem extends TreeItem<RegionTreeNode> {
    /**
     * Most children shown directly under one row before they are grouped into ranges.
     */
    public static final int PAGE_SIZE = 500;

    private final List<RegionChunkRoot> roots;
    private boolean childrenBuilt;

    /**
     * Creates a row.
     *
     * @param node the row value
     * @param roots the documents the row can refer to
     */
    public RegionTreeItem(RegionTreeNode node, List<RegionChunkRoot> roots) {
        super(node);
        this.roots = roots;
    }

    @Override
    public boolean isLeaf() {
        RegionTreeNode node = getValue();
        return switch (node.kind()) {
            case TAG -> node.tag() == null || NbtTags.size(node.tag()) == 0;
            case RANGE, CHUNK -> false;
            case ERROR -> true;
        };
    }

    @Override
    public ObservableList<TreeItem<RegionTreeNode>> getChildren() {
        if (!childrenBuilt) {
            childrenBuilt = true;
            super.getChildren().setAll(buildChildren());
        }

        return super.getChildren();
    }

    private List<RegionTreeItem> buildChildren() {
        RegionTreeNode node = getValue();
        return switch (node.kind()) {
            case TAG -> childrenOf(node.tag(), node.path(), node.rootIndex());
            case RANGE -> elements(node.tag(), node.path(), node.rootIndex(), node.start(), node.end());
            case CHUNK -> {
                try {
                    NbtTag root = roots.get(node.rootIndex()).load();
                    yield childrenOf(root, NbtDataPath.ROOT, node.rootIndex());
                } catch (IOException exception) {
                    String message = Objects.requireNonNullElse(exception.getMessage(), exception.toString());
                    yield List.of(new RegionTreeItem(RegionTreeNode.error(message, node.rootIndex()), roots));
                }
            }

            case ERROR -> List.of();
        };
    }

    private List<RegionTreeItem> childrenOf(NbtTag container, NbtDataPath path, int rootIndex) {
        int size = NbtTags.size(container);
        if (size <= PAGE_SIZE)
            return elements(container, path, rootIndex, 0, size);

        List<RegionTreeItem> ranges = new ArrayList<>();
        for (int start = 0; start < size; start += PAGE_SIZE) {
            int end = Math.min(start + PAGE_SIZE, size);
            ranges.add(new RegionTreeItem(RegionTreeNode.range(container, path, rootIndex, start, end), roots));
        }

        return ranges;
    }

    private List<RegionTreeItem> elements(NbtTag container, NbtDataPath path, int rootIndex, int start, int end) {
        List<RegionTreeItem> items = new ArrayList<>(end - start);
        switch (container) {
            case CompoundTag compound -> {
                int position = 0;
                for (Map.Entry<String, NbtTag> entry : compound.entries().entrySet()) {
                    if (position >= start && position < end) {
                        items.add(item(entry.getKey(), entry.getValue(), path.child(entry.getKey()), rootIndex));
                    }

                    position++;
                }
            }

            case ListTag list -> {
                for (int index = start; index < end; index++) {
                    items.add(item("[" + index + "]", list.entries().get(index), path.child(index), rootIndex));
                }
            }

            case ByteArrayTag array -> {
                byte[] values = array.value();
                for (int index = start; index < end; index++) {
                    items.add(item("[" + index + "]", new ByteTag(values[index]), path.child(index), rootIndex));
                }
            }

            case IntArrayTag array -> {
                int[] values = array.value();
                for (int index = start; index < end; index++) {
                    items.add(item("[" + index + "]", new IntTag(values[index]), path.child(index), rootIndex));
                }
            }

            case LongArrayTag array -> {
                long[] values = array.value();
                for (int index = start; index < end; index++) {
                    items.add(item("[" + index + "]", new LongTag(values[index]), path.child(index), rootIndex));
                }
            }

            default -> {
            }
        }

        return items;
    }

    private RegionTreeItem item(String name, NbtTag tag, NbtDataPath path, int rootIndex) {
        return new RegionTreeItem(RegionTreeNode.tag(name, tag, path, rootIndex), roots);
    }
}
