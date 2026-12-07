package dev.railroadide.railroad.ide.ui.nbt;

import dev.railroadide.railroad.minecraft.nbt.NamedTag;
import dev.railroadide.railroad.minecraft.nbt.NbtPath;
import dev.railroadide.railroad.minecraft.nbt.NbtTag;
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
public final class NbtTreeItem extends TreeItem<NbtNode> {
    /**
     * Most children shown directly under one row before they are grouped into ranges.
     */
    public static final int PAGE_SIZE = 500;

    private final List<NbtRoot> roots;
    private boolean childrenBuilt;

    /**
     * Creates a row.
     *
     * @param node the row value
     * @param roots the documents the row can refer to
     */
    public NbtTreeItem(NbtNode node, List<NbtRoot> roots) {
        super(node);
        this.roots = roots;
    }

    @Override
    public boolean isLeaf() {
        NbtNode node = getValue();
        return switch (node.kind()) {
            case TAG -> node.tag() == null || node.tag().size() == 0;
            case RANGE, CHUNK -> false;
            case ERROR -> true;
        };
    }

    @Override
    public ObservableList<TreeItem<NbtNode>> getChildren() {
        if (!childrenBuilt) {
            childrenBuilt = true;
            super.getChildren().setAll(buildChildren());
        }

        return super.getChildren();
    }

    private List<NbtTreeItem> buildChildren() {
        NbtNode node = getValue();
        return switch (node.kind()) {
            case TAG -> childrenOf(node.tag(), node.path(), node.rootIndex());
            case RANGE -> elements(node.tag(), node.path(), node.rootIndex(), node.start(), node.end());
            case CHUNK -> {
                try {
                    NamedTag root = roots.get(node.rootIndex()).load();
                    yield childrenOf(root.tag(), NbtPath.ROOT, node.rootIndex());
                } catch (IOException exception) {
                    String message = Objects.requireNonNullElse(exception.getMessage(), exception.toString());
                    yield List.of(new NbtTreeItem(NbtNode.error(message, node.rootIndex()), roots));
                }
            }

            case ERROR -> List.of();
        };
    }

    private List<NbtTreeItem> childrenOf(NbtTag container, NbtPath path, int rootIndex) {
        int size = container.size();
        if (size <= PAGE_SIZE)
            return elements(container, path, rootIndex, 0, size);

        List<NbtTreeItem> ranges = new ArrayList<>();
        for (int start = 0; start < size; start += PAGE_SIZE) {
            int end = Math.min(start + PAGE_SIZE, size);
            ranges.add(new NbtTreeItem(NbtNode.range(container, path, rootIndex, start, end), roots));
        }

        return ranges;
    }

    private List<NbtTreeItem> elements(NbtTag container, NbtPath path, int rootIndex, int start, int end) {
        List<NbtTreeItem> items = new ArrayList<>(end - start);
        switch (container) {
            case NbtTag.CompoundTag compound -> {
                int position = 0;
                for (Map.Entry<String, NbtTag> entry : compound.entries().entrySet()) {
                    if (position >= start && position < end) {
                        items.add(item(entry.getKey(), entry.getValue(), path.child(entry.getKey()), rootIndex));
                    }

                    position++;
                }
            }

            case NbtTag.ListTag list -> {
                for (int index = start; index < end; index++) {
                    items.add(item("[" + index + "]", list.elements().get(index), path.child(index), rootIndex));
                }
            }

            case NbtTag.ByteArrayTag array -> {
                byte[] values = array.values();
                for (int index = start; index < end; index++) {
                    items.add(item("[" + index + "]", new NbtTag.ByteTag(values[index]), path.child(index), rootIndex));
                }
            }

            case NbtTag.IntArrayTag array -> {
                int[] values = array.values();
                for (int index = start; index < end; index++) {
                    items.add(item("[" + index + "]", new NbtTag.IntTag(values[index]), path.child(index), rootIndex));
                }
            }

            case NbtTag.LongArrayTag array -> {
                long[] values = array.values();
                for (int index = start; index < end; index++) {
                    items.add(item("[" + index + "]", new NbtTag.LongTag(values[index]), path.child(index), rootIndex));
                }
            }

            default -> {
            }
        }

        return items;
    }

    private NbtTreeItem item(String name, NbtTag tag, NbtPath path, int rootIndex) {
        return new NbtTreeItem(NbtNode.tag(name, tag, path, rootIndex), roots);
    }
}
