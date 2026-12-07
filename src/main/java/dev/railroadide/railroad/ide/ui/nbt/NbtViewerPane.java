package dev.railroadide.railroad.ide.ui.nbt;

import dev.railroadide.railroad.Railroad;
import dev.railroadide.railroad.localization.L18n;
import dev.railroadide.railroad.minecraft.nbt.NamedTag;
import dev.railroadide.railroad.minecraft.nbt.NbtFile;
import dev.railroadide.railroad.minecraft.nbt.NbtPath;
import dev.railroadide.railroad.minecraft.nbt.NbtSearch;
import dev.railroadide.railroad.minecraft.nbt.NbtTag;
import dev.railroadide.railroad.minecraft.nbt.RegionFile;
import dev.railroadide.railroad.minecraft.nbt.SnbtWriter;
import dev.railroadide.railroad.ui.RRButton;
import dev.railroadide.railroad.ui.RRCheckBox;
import dev.railroadide.railroad.ui.RRTextArea;
import dev.railroadide.railroad.ui.RRTextField;
import dev.railroadide.railroad.ui.localized.LocalizedLabel;
import dev.railroadide.railroad.ui.localized.LocalizedTooltip;
import dev.railroadide.railroad.ui.styling.ButtonVariant;
import dev.railroadide.railroad.utility.FileUtils;
import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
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
import org.jetbrains.annotations.Nullable;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Read-only browser for NBT files: level.dat, player data, structures, schematics, Bedrock files and region files.
 * Shows the tag tree, the SNBT of the selected tag and its {@code /data} path, and searches keys and values.
 */
public class NbtViewerPane extends BorderPane {
    private static final int SEARCH_RESULT_LIMIT = 1000;
    private static final int DETAIL_TEXT_LIMIT = 200_000;
    private static final int EXPAND_ALL_LIMIT = 2000;

    private final Path file;
    private final TreeView<NbtNode> treeView = new TreeView<>();
    private final RRTextField searchField = new RRTextField("railroad.nbt_viewer.search.prompt");
    private final RRCheckBox matchCaseBox = new RRCheckBox("railroad.nbt_viewer.search.match_case");
    private final LocalizedLabel searchResultLabel = new LocalizedLabel("");
    private final TextField pathField = new TextField();
    private final LocalizedLabel typeLabel = new LocalizedLabel("");
    private final RRTextArea snbtArea = new RRTextArea();
    private final LocalizedLabel statusLabel = new LocalizedLabel("railroad.nbt_viewer.status.loading");
    private final SplitPane content = new SplitPane();
    private List<NbtRoot> roots = List.of();
    private boolean region;
    private List<SearchHit> searchHits = List.of();
    private int searchHitIndex = -1;
    private String lastSearchQuery = "";
    private boolean lastSearchMatchedCase;
    private int searchGeneration;

    /**
     * Creates the viewer and starts decoding the file in the background.
     *
     * @param file the NBT or region file to show
     */
    public NbtViewerPane(Path file) {
        this.file = file;
        getStyleClass().add("nbt-viewer");

        treeView.getStyleClass().add("nbt-tree");
        treeView.setCellFactory(_ -> new NbtTreeCell());
        treeView.getSelectionModel().selectedItemProperty().addListener((_, _, item) -> showDetails(item));

        pathField.setEditable(false);
        pathField.getStyleClass().add("nbt-path-field");
        typeLabel.getStyleClass().add("nbt-detail-type");
        snbtArea.setEditable(false);
        snbtArea.getStyleClass().add("nbt-snbt-area");
        VBox.setVgrow(snbtArea, Priority.ALWAYS);
        var details = new VBox(typeLabel, pathField, snbtArea);
        details.getStyleClass().add("nbt-details");

        content.setOrientation(Orientation.HORIZONTAL);
        content.getItems().addAll(treeView, details);
        content.setDividerPositions(0.55);

        setTop(createToolbar());
        setCenter(content);
        statusLabel.getStyleClass().add("nbt-status");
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

        searchResultLabel.getStyleClass().add("nbt-search-result");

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
        var toolbar = new HBox(searchField, matchCaseBox, previous, next, searchResultLabel, spacer, expand, collapse,
            copySnbt, copyPath, reload);
        toolbar.getChildren().forEach(child -> {
            if (child instanceof Region region && child != spacer && child != searchField) {
                region.setMinWidth(Region.USE_PREF_SIZE);
            }
        });

        toolbar.getStyleClass().add("nbt-toolbar");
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
        String extension = Objects.requireNonNullElse(FileUtils.getExtension(file.toString()), "")
            .toLowerCase(Locale.ROOT);
        if (extension.equals("mca") || extension.equals("mcr")) {
            RegionFile regionFile = RegionFile.read(file);
            List<NbtRoot> chunkRoots = new ArrayList<>();
            for (RegionFile.RegionChunk chunk : regionFile.chunks()) {
                String label = chunkLabel(regionFile, chunk);
                chunkRoots.add(new NbtRoot(label, () -> regionFile.readChunk(chunk)));
            }

            String status = L18n.localize("railroad.nbt_viewer.status.region", regionFile.chunks().size(),
                FileUtils.humanReadableByteCount(file));
            return new LoadedDocument(chunkRoots, true, status);
        }

        NbtFile nbtFile = NbtFile.read(file);
        String status = L18n.localize("railroad.nbt_viewer.status.file", nbtFile.byteOrder().displayName(),
            nbtFile.compression().displayName(), FileUtils.humanReadableByteCount(file));
        if (nbtFile.bedrockHeader()) {
            status += " · " + L18n.localize("railroad.nbt_viewer.status.bedrock_header");
        }

        NamedTag root = nbtFile.root();
        String label = root.name().isEmpty() ? L18n.localize("railroad.nbt_viewer.root") : root.name();
        return new LoadedDocument(List.of(new NbtRoot(label, () -> root)), false, status);
    }

    private void show(LoadedDocument document) {
        roots = document.roots();
        region = document.region();
        clearSearch();
        statusLabel.setKey("railroad.nbt_viewer.status.text", document.status());
        setCenter(content);
        if (region) {
            var root = new TreeItem<NbtNode>();
            for (int index = 0; index < roots.size(); index++) {
                root.getChildren().add(new NbtTreeItem(NbtNode.chunk(roots.get(index).label(), index), roots));
            }

            treeView.setShowRoot(false);
            treeView.setRoot(root);
            showDetails(null);
            return;
        }

        try {
            NamedTag rootTag = roots.getFirst().load();
            var root = new NbtTreeItem(NbtNode.tag(roots.getFirst().label(), rootTag.tag(), NbtPath.ROOT, 0), roots);
            root.setExpanded(true);
            treeView.setShowRoot(true);
            treeView.setRoot(root);
            treeView.getSelectionModel().select(root);
        } catch (IOException exception) {
            showFailure(exception);
        }
    }

    private void showFailure(Exception exception) {
        roots = List.of();
        treeView.setRoot(null);
        clearSearch();
        var message = new LocalizedLabel("railroad.nbt_viewer.error", Objects.requireNonNullElse(
            exception.getMessage(), exception.toString()));
        message.getStyleClass().add("nbt-load-error");
        message.setWrapText(true);
        setCenter(message);
        statusLabel.setKey("railroad.nbt_viewer.status.failed");
    }

    private void showDetails(@Nullable TreeItem<NbtNode> item) {
        NbtNode node = item == null ? null : item.getValue();
        NbtTag tag = node == null ? null : detailTag(node);
        if (node == null || tag == null) {
            typeLabel.setKey(node == null ? "" : "railroad.nbt_viewer.detail.none");
            pathField.setText("");
            snbtArea.setText(node != null && node.kind() == NbtNode.Kind.ERROR ? node.name() : "");
            return;
        }

        String typeName = tag.type().displayName();
        if (region) {
            typeName = roots.get(node.rootIndex()).label() + " · " + typeName;
        }

        typeLabel.setKey("railroad.nbt_viewer.detail.type", typeName, NbtTreeCell.summary(tag));
        pathField.setText(node.path().toString());
        snbtArea.setText(SnbtWriter.write(tag, true, DETAIL_TEXT_LIMIT));
    }

    private @Nullable NbtTag detailTag(NbtNode node) {
        return switch (node.kind()) {
            case TAG -> node.tag();
            case CHUNK -> {
                try {
                    yield roots.get(node.rootIndex()).load().tag();
                } catch (IOException exception) {
                    yield null;
                }
            }

            case RANGE, ERROR -> null;
        };
    }

    private void copySelectedSnbt() {
        TreeItem<NbtNode> item = treeView.getSelectionModel().getSelectedItem();
        NbtTag tag = item == null ? null : detailTag(item.getValue());
        if (tag != null) {
            copyToClipboard(SnbtWriter.write(tag, false));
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
        List<NbtRoot> searchedRoots = roots;
        searchResultLabel.setKey("railroad.nbt_viewer.search.searching");
        Thread.ofVirtual().name("nbt-viewer-search").start(() -> {
            List<SearchHit> hits = new ArrayList<>();
            for (int index = 0; index < searchedRoots.size() && hits.size() < SEARCH_RESULT_LIMIT; index++) {
                try {
                    NbtTag tag = searchedRoots.get(index).load().tag();
                    for (NbtPath path : NbtSearch.find(tag, query, matchCase, SEARCH_RESULT_LIMIT - hits.size())) {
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
        TreeItem<NbtNode> item = treeView.getRoot();
        if (item == null)
            return;

        if (region) {
            item = item.getChildren().stream()
                .filter(child -> child.getValue().rootIndex() == hit.rootIndex())
                .findFirst()
                .orElse(null);
        }

        for (NbtPath.Segment segment : hit.path().segments()) {
            if (item == null)
                return;

            item.setExpanded(true);
            item = findChild(item, segment);
        }

        if (item == null)
            return;

        for (TreeItem<NbtNode> parent = item.getParent(); parent != null; parent = parent.getParent()) {
            parent.setExpanded(true);
        }

        treeView.getSelectionModel().select(item);
        int row = treeView.getRow(item);
        if (row >= 0) {
            treeView.scrollTo(Math.max(0, row - 3));
        }
    }

    private @Nullable TreeItem<NbtNode> findChild(TreeItem<NbtNode> parent, NbtPath.Segment segment) {
        for (TreeItem<NbtNode> child : parent.getChildren()) {
            NbtNode node = child.getValue();
            if (node.kind() == NbtNode.Kind.RANGE) {
                int position = position(node.tag(), segment);
                if (position >= node.start() && position < node.end()) {
                    child.setExpanded(true);
                    return findChild(child, segment);
                }
            } else if (node.kind() == NbtNode.Kind.TAG && !node.path().segments().isEmpty()
                && node.path().segments().getLast().equals(segment))
                return child;

        }

        return null;
    }

    private void expandSelected() {
        TreeItem<NbtNode> selected = treeView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            selected = treeView.getRoot();
        }

        if (selected == null)
            return;

        Deque<TreeItem<NbtNode>> pending = new ArrayDeque<>();
        pending.add(selected);
        int expanded = 0;
        while (!pending.isEmpty() && expanded < EXPAND_ALL_LIMIT) {
            TreeItem<NbtNode> item = pending.poll();
            if (item.isLeaf())
                continue;

            item.setExpanded(true);
            expanded += item.getChildren().size();
            pending.addAll(item.getChildren());
        }
    }

    private void collapseAll() {
        TreeItem<NbtNode> root = treeView.getRoot();
        if (root == null)
            return;

        Deque<TreeItem<NbtNode>> pending = new ArrayDeque<>(root.getChildren());
        while (!pending.isEmpty()) {
            TreeItem<NbtNode> item = pending.poll();
            if (!item.isExpanded())
                continue;

            item.setExpanded(false);
            pending.addAll(item.getChildren());
        }

        if (treeView.isShowRoot()) {
            root.setExpanded(true);
        }
    }

    private static int position(NbtTag container, NbtPath.Segment segment) {
        return switch (segment) {
            case NbtPath.Segment.Index index -> index.index();
            case NbtPath.Segment.Key key -> {
                if (!(container instanceof NbtTag.CompoundTag compound))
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

    private static RRButton toolButton(String key, FontAwesomeSolid icon) {
        var button = new RRButton("", icon);
        button.setVariant(ButtonVariant.GHOST);
        button.getStyleClass().add("toolbar-button");
        var tooltip = new LocalizedTooltip(key);
        button.setTooltip(tooltip);
        button.accessibleTextProperty().bind(tooltip.textProperty());
        return button;
    }

    private record LoadedDocument(List<NbtRoot> roots, boolean region, String status) {
    }

    private record SearchHit(int rootIndex, NbtPath path) {
    }
}
