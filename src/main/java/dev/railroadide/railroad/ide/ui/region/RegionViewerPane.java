package dev.railroadide.railroad.ide.ui.region;

import dev.railroadide.railroad.minecraft.nbt.tag.NbtTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.CompoundTag;
import dev.railroadide.railroad.minecraft.nbt.tag.impl.ListTag;
import dev.railroadide.railroad.Railroad;
import dev.railroadide.railroad.ide.syntaxhighlighting.SnbtSyntaxHighlighting;
import dev.railroadide.railroad.localization.L18n;
import dev.railroadide.railroad.minecraft.world.BlockVolume;
import dev.railroadide.railroad.minecraft.world.RegionFile;
import dev.railroadide.railroad.ui.RRButton;
import dev.railroadide.railroad.ui.RRCheckBox;
import dev.railroadide.railroad.ui.RRTextField;
import dev.railroadide.railroad.ui.RRToggleButton;
import dev.railroadide.railroad.ui.localized.LocalizedLabel;
import dev.railroadide.railroad.ui.localized.LocalizedTooltip;
import dev.railroadide.railroad.ui.styling.ButtonVariant;
import dev.railroadide.railroad.utility.FileUtils;
import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.scene.control.SplitPane;
import javafx.scene.Node;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.jetbrains.annotations.Nullable;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Collection;
import org.fxmisc.richtext.model.StyleSpans;

/**
 * Read-only browser for Minecraft region files. Lists the chunks, shows the tag tree, SNBT and {@code /data} path
 * of the selected tag, draws the blocks around the selected chunk, and searches keys and values.
 */
public final class RegionViewerPane extends BorderPane {
    private static final int SEARCH_RESULT_LIMIT = 1000;
    private static final int DETAIL_TEXT_LIMIT = 200_000;
    private static final int CODE_TEXT_LIMIT = 2_000_000;
    private static final int EXPAND_ALL_LIMIT = 2000;

    private final Path file;
    private final TreeView<RegionTreeNode> treeView = new TreeView<>();
    private final RRTextField searchField = new RRTextField("railroad.nbt_viewer.search.prompt");
    private final RRCheckBox matchCaseBox = new RRCheckBox("railroad.nbt_viewer.search.match_case");
    private final LocalizedLabel searchResultLabel = new LocalizedLabel("");
    private final TextField pathField = new TextField();
    private final LocalizedLabel typeLabel = new LocalizedLabel("");
    private final CodeArea snbtArea = new CodeArea();
    private final LocalizedLabel statusLabel = new LocalizedLabel("railroad.nbt_viewer.status.loading");
    private final VBox details = new VBox();
    private final CodeArea codeArea = new CodeArea();
    private final ChunkRenderPane renderPane = new ChunkRenderPane();
    private final VirtualizedScrollPane<CodeArea> codeScroll = new VirtualizedScrollPane<>(codeArea);
    private final SplitPane content = new SplitPane(treeView, details);
    private final ToggleGroup viewGroup = new ToggleGroup();
    private final RRToggleButton treeButton = viewButton("railroad.nbt_viewer.tab.tree", FontAwesomeSolid.SITEMAP);
    private final RRToggleButton codeButton = viewButton("railroad.nbt_viewer.tab.code", FontAwesomeSolid.CODE);
    private final RRToggleButton blocksButton = viewButton("railroad.nbt_viewer.tab.blocks", FontAwesomeSolid.CUBES);
    private @Nullable Object codeShownFor;
    private int codeGeneration;
    private List<RegionChunkRoot> roots = List.of();
    private int[] chunkSlots = new int[0];
    private List<SearchHit> searchHits = List.of();
    private int searchHitIndex = -1;
    private String lastSearchQuery = "";
    private boolean lastSearchMatchedCase;
    private int searchGeneration;

    /**
     * Creates the viewer and starts decoding the file in the background.
     *
     * @param file the region file to show
     */
    public RegionViewerPane(Path file) {
        this.file = file;
        getStyleClass().add("region-viewer");

        treeView.getStyleClass().add("region-tree");
        treeView.setCellFactory(_ -> new RegionTreeCell());
        treeView.getSelectionModel().selectedItemProperty().addListener((_, _, item) -> {
            showDetails(item);
            showSelectedView();
        });

        pathField.setEditable(false);
        pathField.getStyleClass().add("region-path-field");
        typeLabel.getStyleClass().add("region-detail-type");
        snbtArea.setEditable(false);
        snbtArea.getStyleClass().add("region-snbt-area");
        snbtArea.setWrapText(true);
        var snbtScroll = new VirtualizedScrollPane<>(snbtArea);
        VBox.setVgrow(snbtScroll, Priority.ALWAYS);
        details.getChildren().setAll(typeLabel, pathField, snbtScroll);
        details.getStyleClass().add("region-details");
        codeArea.setEditable(false);
        codeArea.getStyleClass().add("region-code-area");
        content.setOrientation(Orientation.HORIZONTAL);
        content.setDividerPositions(0.4);
        for (RRToggleButton button : List.of(treeButton, codeButton, blocksButton)) {
            button.setToggleGroup(viewGroup);
        }

        treeButton.setSelected(true);
        viewGroup.selectedToggleProperty().addListener((_, previous, selected) -> {
            if (selected == null) {
                viewGroup.selectToggle(previous);
                return;
            }

            showSelectedView();
        });

        renderPane.setOnAreaChanged(this::renderSelectedChunk);

        setTop(createToolbar());
        setCenter(content);
        statusLabel.getStyleClass().add("region-status");
        setBottom(statusLabel);
        load();
    }

    /**
     * Returns the file shown by this viewer.
     *
     * @return the viewed file
     */
    public Path getFile() {
        return file;
    }

    /**
     * Decodes the file again, discarding the current tree.
     */
    public void reload() {
        load();
    }

    private HBox createToolbar() {
        HBox.setHgrow(searchField, Priority.ALWAYS);
        searchField.setMaxWidth(360);
        searchField.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER) {
                if (event.isShiftDown()) {
                    stepSearch(-1);
                } else {
                    search();
                }

                event.consume();
            }
        });

        searchResultLabel.getStyleClass().add("region-search-result");

        RRButton previous = toolButton("railroad.nbt_viewer.search.previous", FontAwesomeSolid.CHEVRON_UP);
        previous.setOnAction(_ -> stepSearch(-1));
        RRButton next = toolButton("railroad.nbt_viewer.search.next", FontAwesomeSolid.CHEVRON_DOWN);
        next.setOnAction(_ -> search());
        RRButton expand = toolButton("railroad.nbt_viewer.expand_selected", FontAwesomeSolid.EXPAND_ALT);
        expand.setOnAction(_ -> expandSelected());
        RRButton collapse = toolButton("railroad.nbt_viewer.collapse_all", FontAwesomeSolid.COMPRESS_ALT);
        collapse.setOnAction(_ -> collapseAll());
        RRButton copySnbt = toolButton("railroad.nbt_viewer.copy_snbt", FontAwesomeSolid.COPY);
        copySnbt.setOnAction(_ -> copySelectedSnbt());
        RRButton copyPath = toolButton("railroad.nbt_viewer.copy_path", FontAwesomeSolid.ROUTE);
        copyPath.setOnAction(_ -> copyToClipboard(pathField.getText()));
        RRButton reload = toolButton("railroad.nbt_viewer.reload", FontAwesomeSolid.SYNC_ALT);
        reload.setOnAction(_ -> reload());

        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.SOMETIMES);
        var viewSwitch = new HBox(treeButton, codeButton, blocksButton);
        viewSwitch.getStyleClass().add("region-view-switch");
        var toolbar = new HBox(viewSwitch, searchField, matchCaseBox, previous, next, searchResultLabel, spacer, expand,
            collapse,
            copySnbt, copyPath, reload);
        toolbar.getChildren().forEach(child -> {
            if (child instanceof Region region && child != spacer && child != searchField
                && child != viewSwitch) {
                region.setMinWidth(Region.USE_PREF_SIZE);
            }
        });

        toolbar.getStyleClass().add("region-toolbar");
        return toolbar;
    }

    private void load() {
        int generation = ++searchGeneration;
        statusLabel.setKey("railroad.nbt_viewer.status.loading");
        Thread.ofVirtual().name("nbt-viewer-load").start(() -> {
            try {
                LoadedDocument document = readDocument();
                Platform.runLater(() -> {
                    if (generation == searchGeneration) {
                        show(document);
                    }
                });
            } catch (IOException | RuntimeException exception) {
                Railroad.LOGGER.warn("Failed to read NBT file {}", file, exception);
                Platform.runLater(() -> showFailure(exception));
            }
        });
    }

    private LoadedDocument readDocument() throws IOException {
        RegionFile regionFile = RegionFile.read(file);
        List<RegionChunkRoot> chunkRoots = new ArrayList<>();
        int[] slots = new int[regionFile.chunks().size()];
        for (RegionFile.RegionChunk chunk : regionFile.chunks()) {
            slots[chunkRoots.size()] = chunk.localX() + chunk.localZ() * RegionFile.REGION_SIZE;
            chunkRoots.add(new RegionChunkRoot(chunkLabel(regionFile, chunk), () -> regionFile.readChunk(chunk)));
        }

        String status = L18n.localize("railroad.nbt_viewer.status.region", regionFile.chunks().size(),
            FileUtils.humanReadableByteCount(file));
        return new LoadedDocument(chunkRoots, slots, status);
    }

    private void show(LoadedDocument document) {
        roots = document.roots();
        chunkSlots = document.chunkSlots();
        clearSearch();
        statusLabel.setKey("railroad.nbt_viewer.status.text", document.status());
        setCenter(content);
        renderPane.clear();
        codeShownFor = null;
        renderPane.setAreaChoiceShown(true);
        var root = new TreeItem<RegionTreeNode>();
        for (int index = 0; index < roots.size(); index++) {
            root.getChildren().add(new RegionTreeItem(RegionTreeNode.chunk(roots.get(index).label(), index), roots));
        }

        treeView.setShowRoot(false);
        treeView.setRoot(root);
        showDetails(null);
        showSelectedView();
    }

    private void showFailure(Exception exception) {
        roots = List.of();
        treeView.setRoot(null);
        clearSearch();
        renderPane.clear();
        codeShownFor = null;
        var message = new LocalizedLabel("railroad.nbt_viewer.error", Objects.requireNonNullElse(
            exception.getMessage(), exception.toString()));
        message.getStyleClass().add("region-load-error");
        message.setWrapText(true);
        setCenter(message);
        statusLabel.setKey("railroad.nbt_viewer.status.failed");
    }

    private void showDetails(@Nullable TreeItem<RegionTreeNode> item) {
        RegionTreeNode node = item == null ? null : item.getValue();
        NbtTag tag = node == null ? null : detailTag(node);
        if (node == null || tag == null) {
            typeLabel.setKey(node == null ? "" : "railroad.nbt_viewer.detail.none");
            typeLabel.setGraphic(null);
            pathField.setText("");
            snbtArea.replaceText(node != null && node.kind() == RegionTreeNode.Kind.ERROR ? node.name() : "");
            return;
        }

        String typeName = roots.get(node.rootIndex()).label() + " · " + NbtTags.displayName(tag);
        typeLabel.setKey("railroad.nbt_viewer.detail.type", typeName, RegionTreeCell.summary(tag));
        typeLabel.setGraphic(RegionTreeCell.typeIcon(NbtTags.type(tag)));
        pathField.setText(node.path().toString());
        String snbt = NbtTags.snbt(tag, true, DETAIL_TEXT_LIMIT);
        snbtArea.replaceText(snbt);
        snbtArea.setStyleSpans(0, SnbtSyntaxHighlighting.computeHighlighting(snbt));
    }

    private void showSelectedView() {
        Node side = codeButton.isSelected() ? codeScroll : blocksButton.isSelected() ? renderPane : details;
        if (content.getItems().size() > 1 && content.getItems().get(1) != side) {
            double[] dividers = content.getDividerPositions();
            content.getItems().set(1, side);
            content.setDividerPositions(dividers);
        }

        if (codeButton.isSelected()) {
            showCode();
        } else if (blocksButton.isSelected()) {
            renderSelectedChunk();
        }
    }

    private void showCode() {
        List<RegionChunkRoot> shownRoots = roots;
        if (shownRoots.isEmpty())
            return;

        TreeItem<RegionTreeNode> item = treeView.getSelectionModel().getSelectedItem();
        if (item == null || item.getValue() == null) {
            codeShownFor = null;
            codeArea.replaceText(L18n.localize("railroad.nbt_viewer.code.none"));
            return;
        }

        int index = item.getValue().rootIndex();

        var key = new ChunkKey(shownRoots, index, 0);
        if (key.equals(codeShownFor))
            return;

        codeShownFor = key;
        codeArea.replaceText(L18n.localize("railroad.nbt_viewer.status.loading"));
        int generation = ++codeGeneration;
        RegionChunkRoot root = shownRoots.get(index);
        Thread.ofVirtual().name("nbt-viewer-code").start(() -> {
            String text;
            try {
                text = NbtTags.snbt(root.load(), true, CODE_TEXT_LIMIT);
            } catch (IOException | RuntimeException exception) {
                text = Objects.requireNonNullElse(exception.getMessage(), exception.toString());
            }

            String snbt = text;
            StyleSpans<Collection<String>> highlighting = SnbtSyntaxHighlighting.computeHighlighting(snbt);
            Platform.runLater(() -> {
                if (generation != codeGeneration)
                    return;

                codeArea.replaceText(snbt);
                codeArea.setStyleSpans(0, highlighting);
                codeArea.moveTo(0);
                codeArea.requestFollowCaret();
            });
        });
    }

    private void renderSelectedChunk() {
        if (!blocksButton.isSelected())
            return;

        TreeItem<RegionTreeNode> item = treeView.getSelectionModel().getSelectedItem();
        if (item == null || item.getValue() == null) {
            renderPane.clear();
            return;
        }

        List<RegionChunkRoot> chunkRoots = roots;
        int[] slots = chunkSlots;
        int index = item.getValue().rootIndex();
        int area = renderPane.area();
        renderPane.show(new ChunkKey(chunkRoots, index, area), () -> readArea(chunkRoots, slots, index, area));
    }

    /**
     * Reads a square of chunks centred on one chunk of a region file and joins them, leaving out chunks that are
     * missing or cannot be drawn.
     *
     * @param chunkRoots the region's chunks
     * @param slots the slot of each chunk in the region, {@code localX + localZ * 32}
     * @param centre the index of the middle chunk in {@code chunkRoots}
     * @param area the width of the square in chunks
     * @return the joined blocks
     * @throws IOException if none of the chunks can be drawn; the middle chunk's error is reported if it has one
     */
    public static BlockVolume readArea(List<RegionChunkRoot> chunkRoots, int[] slots, int centre, int area)
        throws IOException {
        int[] rootBySlot = new int[RegionFile.REGION_SIZE * RegionFile.REGION_SIZE];
        Arrays.fill(rootBySlot, -1);
        for (int index = 0; index < slots.length; index++) {
            rootBySlot[slots[index]] = index;
        }

        int centreX = slots[centre] % RegionFile.REGION_SIZE;
        int centreZ = slots[centre] / RegionFile.REGION_SIZE;
        int radius = area / 2;
        IOException centreFailure = null;
        List<BlockVolume> chunks = new ArrayList<>(area * area);
        for (int z = centreZ - radius; z <= centreZ + radius; z++) {
            for (int x = centreX - radius; x <= centreX + radius; x++) {
                int index = x < 0 || z < 0 || x >= RegionFile.REGION_SIZE || z >= RegionFile.REGION_SIZE
                    ? -1
                    : rootBySlot[x + z * RegionFile.REGION_SIZE];
                BlockVolume chunk = null;
                if (index >= 0) {
                    try {
                        chunk = BlockVolume.readChunk(chunkRoots.get(index).load());
                    } catch (IOException exception) {
                        if (index == centre) {
                            centreFailure = exception;
                        }
                    }
                }

                chunks.add(chunk);
            }
        }

        if (centreFailure != null && chunks.stream().allMatch(Objects::isNull))
            throw centreFailure;

        return BlockVolume.join(area, chunks);
    }

    private @Nullable NbtTag detailTag(RegionTreeNode node) {
        return switch (node.kind()) {
            case TAG -> node.tag();
            case CHUNK -> {
                try {
                    yield roots.get(node.rootIndex()).load();
                } catch (IOException exception) {
                    yield null;
                }
            }

            case RANGE, ERROR -> null;
        };
    }

    private void copySelectedSnbt() {
        TreeItem<RegionTreeNode> item = treeView.getSelectionModel().getSelectedItem();
        NbtTag tag = item == null ? null : detailTag(item.getValue());
        if (tag != null) {
            copyToClipboard(NbtTags.snbt(tag, false, Integer.MAX_VALUE));
        }
    }

    private void search() {
        String query = searchField.getText() == null ? "" : searchField.getText().trim();
        boolean matchCase = matchCaseBox.isSelected();
        if (query.equals(lastSearchQuery) && matchCase == lastSearchMatchedCase && !searchHits.isEmpty()) {
            stepSearch(1);
            return;
        }

        clearSearch();
        lastSearchQuery = query;
        lastSearchMatchedCase = matchCase;
        if (query.isEmpty())
            return;

        int generation = ++searchGeneration;
        List<RegionChunkRoot> searchedRoots = roots;
        searchResultLabel.setKey("railroad.nbt_viewer.search.searching");
        Thread.ofVirtual().name("nbt-viewer-search").start(() -> {
            List<SearchHit> hits = new ArrayList<>();
            for (int index = 0; index < searchedRoots.size() && hits.size() < SEARCH_RESULT_LIMIT; index++) {
                try {
                    NbtTag tag = searchedRoots.get(index).load();
                    for (NbtDataPath path : NbtSearch.find(tag, query, matchCase, SEARCH_RESULT_LIMIT - hits.size())) {
                        hits.add(new SearchHit(index, path));
                    }
                } catch (IOException _) {
                    // Damaged chunks are reported when expanded; the search skips them.
                }
            }

            Platform.runLater(() -> {
                if (generation != searchGeneration)
                    return;

                searchHits = List.copyOf(hits);
                searchHitIndex = -1;
                if (searchHits.isEmpty()) {
                    searchResultLabel.setKey("railroad.nbt_viewer.search.no_results");
                } else {
                    stepSearch(1);
                }
            });
        });
    }

    private void stepSearch(int direction) {
        if (searchHits.isEmpty())
            return;

        searchHitIndex = Math.floorMod(searchHitIndex + direction, searchHits.size());
        boolean limited = searchHits.size() >= SEARCH_RESULT_LIMIT;
        searchResultLabel.setKey(limited
            ? "railroad.nbt_viewer.search.result_limited"
            : "railroad.nbt_viewer.search.result", searchHitIndex + 1, searchHits.size());
        reveal(searchHits.get(searchHitIndex));
    }

    private void clearSearch() {
        searchGeneration++;
        searchHits = List.of();
        searchHitIndex = -1;
        lastSearchQuery = "";
        searchResultLabel.setKey("");
    }

    private void reveal(SearchHit hit) {
        TreeItem<RegionTreeNode> item = treeView.getRoot();
        if (item == null)
            return;

        item = item.getChildren().stream()
            .filter(child -> child.getValue().rootIndex() == hit.rootIndex())
            .findFirst()
            .orElse(null);

        for (NbtDataPath.Segment segment : hit.path().segments()) {
            if (item == null)
                return;

            item.setExpanded(true);
            item = findChild(item, segment);
        }

        if (item == null)
            return;

        for (TreeItem<RegionTreeNode> parent = item.getParent(); parent != null; parent = parent.getParent()) {
            parent.setExpanded(true);
        }

        treeView.getSelectionModel().select(item);
        int row = treeView.getRow(item);
        if (row >= 0) {
            treeView.scrollTo(Math.max(0, row - 3));
        }
    }

    private @Nullable TreeItem<RegionTreeNode> findChild(TreeItem<RegionTreeNode> parent, NbtDataPath.Segment segment) {
        for (TreeItem<RegionTreeNode> child : parent.getChildren()) {
            RegionTreeNode node = child.getValue();
            if (node.kind() == RegionTreeNode.Kind.RANGE) {
                int position = position(node.tag(), segment);
                if (position >= node.start() && position < node.end()) {
                    child.setExpanded(true);
                    return findChild(child, segment);
                }
            } else if (node.kind() == RegionTreeNode.Kind.TAG && !node.path().segments().isEmpty()
                && node.path().segments().getLast().equals(segment))
                return child;

        }

        return null;
    }

    private void expandSelected() {
        TreeItem<RegionTreeNode> selected = treeView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            selected = treeView.getRoot();
        }

        if (selected == null)
            return;

        Deque<TreeItem<RegionTreeNode>> pending = new ArrayDeque<>();
        pending.add(selected);
        int expanded = 0;
        while (!pending.isEmpty() && expanded < EXPAND_ALL_LIMIT) {
            TreeItem<RegionTreeNode> item = pending.poll();
            if (item.isLeaf())
                continue;

            item.setExpanded(true);
            expanded += item.getChildren().size();
            pending.addAll(item.getChildren());
        }
    }

    private void collapseAll() {
        TreeItem<RegionTreeNode> root = treeView.getRoot();
        if (root == null)
            return;

        Deque<TreeItem<RegionTreeNode>> pending = new ArrayDeque<>(root.getChildren());
        while (!pending.isEmpty()) {
            TreeItem<RegionTreeNode> item = pending.poll();
            if (!item.isExpanded())
                continue;

            item.setExpanded(false);
            pending.addAll(item.getChildren());
        }
    }

    private static int position(NbtTag container, NbtDataPath.Segment segment) {
        return switch (segment) {
            case NbtDataPath.Segment.Index index -> index.index();
            case NbtDataPath.Segment.Key key -> {
                if (!(container instanceof CompoundTag compound))
                    yield -1;

                int position = 0;
                for (Map.Entry<String, NbtTag> entry : compound.entries().entrySet()) {
                    if (entry.getKey().equals(key.name()))
                        yield position;

                    position++;
                }

                yield -1;
            }
        };
    }

    private static String chunkLabel(RegionFile regionFile, RegionFile.RegionChunk chunk) {
        if (regionFile.regionX().isEmpty() || regionFile.regionZ().isEmpty())
            return L18n.localize("railroad.nbt_viewer.chunk_local", chunk.localX(), chunk.localZ());

        int chunkX = regionFile.regionX().getAsInt() * RegionFile.REGION_SIZE + chunk.localX();
        int chunkZ = regionFile.regionZ().getAsInt() * RegionFile.REGION_SIZE + chunk.localZ();
        return L18n.localize("railroad.nbt_viewer.chunk", chunkX, chunkZ);
    }

    private static void copyToClipboard(String text) {
        if (text == null || text.isEmpty())
            return;

        ClipboardContent clipboardContent = new ClipboardContent();
        clipboardContent.putString(text);
        Clipboard.getSystemClipboard().setContent(clipboardContent);
    }

    private static RRToggleButton viewButton(String key, FontAwesomeSolid icon) {
        var button = new RRToggleButton(key, icon);
        button.getStyleClass().add("region-view-button");
        button.setFocusTraversable(false);
        button.setMinWidth(Region.USE_PREF_SIZE);
        return button;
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

    private record LoadedDocument(List<RegionChunkRoot> roots, int[] chunkSlots, String status) {
    }

    private record SearchHit(int rootIndex, NbtDataPath path) {
    }

    private record ChunkKey(List<RegionChunkRoot> roots, int index, int area) {
    }
}
