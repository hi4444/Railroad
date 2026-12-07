package dev.railroadide.railroad.ide.ui.region;

import dev.railroadide.railroad.Railroad;
import dev.railroadide.railroad.localization.L18n;
import dev.railroadide.railroad.minecraft.world.BlockMeshBuilder;
import dev.railroadide.railroad.minecraft.world.BlockVolume;
import dev.railroadide.railroad.ui.RRButton;
import dev.railroadide.railroad.ui.localized.LocalizedLabel;
import dev.railroadide.railroad.ui.localized.LocalizedTooltip;
import dev.railroadide.railroad.ui.styling.ButtonVariant;
import javafx.application.Platform;
import javafx.scene.AmbientLight;
import javafx.scene.Group;
import javafx.scene.PerspectiveCamera;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SubScene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Slider;
import javafx.scene.layout.Background;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.Box;
import javafx.scene.shape.CullFace;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import javafx.util.StringConverter;
import org.jetbrains.annotations.Nullable;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Draws the blocks of a chunk or structure in 3D. Drag to orbit, scroll to zoom, and lower the slider to cut away the
 * layers above a height.
 */
public final class ChunkRenderPane extends BorderPane {
    private static final double DEFAULT_YAW = -35;
    private static final double DEFAULT_PITCH = 30;
    private static final double MAX_PITCH = 89;
    private static final double DRAG_DEGREES_PER_PIXEL = 0.4;
    private static final double ZOOM_PER_SCROLL_PIXEL = 1.002;
    private static final double MIN_DISTANCE = 2;
    private static final double MAX_DISTANCE = 4000;
    private static final double FIELD_OF_VIEW = 45;
    private static final double FRAME_MARGIN = 1.1;
    private static final double OUTLINE_WIDTH = 0.3;
    private static final List<Integer> AREAS = List.of(1, 3, 5, 7);
    private static final int DEFAULT_AREA = 5;

    private final Group world = new Group();
    private final Group outline = new Group();
    private final Rotate pitch = new Rotate(DEFAULT_PITCH, Rotate.X_AXIS);
    private final Rotate yaw = new Rotate(DEFAULT_YAW, Rotate.Y_AXIS);
    private final Translate centre = new Translate();
    private final PerspectiveCamera camera = new PerspectiveCamera(true);
    private final SubScene subScene;
    private final Pane viewport;
    private final ComboBox<Integer> areaBox = new ComboBox<>();
    private final Slider sliceSlider = new Slider(0, 0, 0);
    private final LocalizedLabel sliceLabel = new LocalizedLabel("");
    private final LocalizedLabel statusLabel = new LocalizedLabel("");
    private @Nullable Object shownSource;
    private @Nullable BlockVolume volume;
    private double dragX;
    private double dragY;
    private int generation;
    private boolean settingSlice;

    /**
     * Reads the blocks to draw, away from the JavaFX thread.
     */
    @FunctionalInterface
    public interface VolumeSource {
        /**
         * Decodes the blocks.
         *
         * @return the blocks to draw
         * @throws IOException if the data cannot be read or holds no blocks this viewer understands
         */
        BlockVolume read() throws IOException;
    }

    /**
     * Creates an empty view.
     */
    public ChunkRenderPane() {
        getStyleClass().add("chunk-render-pane");

        world.getTransforms().addAll(pitch, yaw, new Scale(1, -1, 1), centre);
        outline.getTransforms().addAll(pitch, yaw, new Scale(1, -1, 1), centre);
        var root = new Group(world, outline, new AmbientLight(Color.WHITE));
        camera.setNearClip(0.1);
        camera.setFarClip(20_000);
        camera.setFieldOfView(FIELD_OF_VIEW);

        subScene = new SubScene(root, 1, 1, true, SceneAntialiasing.BALANCED);
        subScene.setCamera(camera);
        subScene.setManaged(false);
        viewport = new Pane(subScene);
        viewport.getStyleClass().add("chunk-render-viewport");
        viewport.setMinSize(0, 0);
        subScene.widthProperty().bind(viewport.widthProperty());
        subScene.heightProperty().bind(viewport.heightProperty());
        subScene.setFill(Color.TRANSPARENT);
        viewport.backgroundProperty().addListener((_, _, background) -> subScene.setFill(fillOf(background)));
        installControls(viewport);

        sliceSlider.setBlockIncrement(1);
        sliceSlider.setMajorTickUnit(16);
        sliceSlider.setMinorTickCount(0);
        sliceSlider.setSnapToTicks(false);
        sliceSlider.valueProperty().addListener((_, _, value) -> {
            if (settingSlice)
                return;

            int layer = (int) Math.round(value.doubleValue());
            if (sliceSlider.getValue() != layer) {
                sliceSlider.setValue(layer);
                return;
            }

            rebuildMesh(layer);
        });

        HBox.setHgrow(sliceSlider, Priority.ALWAYS);

        var resetView = new RRButton("", FontAwesomeSolid.CROSSHAIRS);
        resetView.setVariant(ButtonVariant.GHOST);
        resetView.getStyleClass().add("toolbar-button");
        var tooltip = new LocalizedTooltip("railroad.nbt_viewer.render.reset_view");
        resetView.setTooltip(tooltip);
        resetView.accessibleTextProperty().bind(tooltip.textProperty());
        resetView.setOnAction(_ -> resetView());

        areaBox.getItems().setAll(AREAS);
        areaBox.setValue(DEFAULT_AREA);
        areaBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer area) {
                return area == null ? "" : L18n.localize("railroad.nbt_viewer.render.area", area, area);
            }

            @Override
            public Integer fromString(String text) {
                return DEFAULT_AREA;
            }
        });

        areaBox.getStyleClass().add("chunk-render-area");
        setAreaChoiceShown(false);

        sliceLabel.getStyleClass().add("chunk-render-slice");
        var controls = new HBox(areaBox, sliceLabel, sliceSlider, resetView);
        controls.getStyleClass().add("chunk-render-controls");
        statusLabel.getStyleClass().add("chunk-render-status");
        statusLabel.setWrapText(true);

        setTop(controls);
        setCenter(viewport);
        setBottom(statusLabel);
        clear();
    }

    /**
     * Shows the blocks from a source, unless that source is already shown.
     *
     * @param identity identifies the source, so selecting the same chunk again does not decode it twice
     * @param source reads the blocks
     */
    public void show(Object identity, VolumeSource source) {
        if (identity.equals(shownSource))
            return;

        shownSource = identity;
        volume = null;
        world.getChildren().clear();
        outline.getChildren().clear();
        sliceSlider.setDisable(true);
        statusLabel.setKey("railroad.nbt_viewer.render.loading");
        int current = ++generation;
        Thread.ofVirtual().name("chunk-render-read").start(() -> {
            try {
                BlockVolume read = source.read();
                int top = read.highestFilledLayer();
                List<BlockMeshBuilder.MeshPart> parts = BlockMeshBuilder.build(read, top);
                int filled = read.filledCount();
                Platform.runLater(() -> {
                    if (current == generation) {
                        showVolume(read, top, parts, filled);
                    }
                });
            } catch (IOException | RuntimeException exception) {
                Railroad.LOGGER.debug("Could not draw the blocks of {}", identity, exception);
                Platform.runLater(() -> {
                    if (current == generation) {
                        statusLabel.setKey("railroad.nbt_viewer.render.failed",
                            Objects.requireNonNullElse(exception.getMessage(), exception.toString()));
                    }
                });
            }
        });
    }

    /**
     * Removes whatever is drawn and shows a hint to pick a chunk.
     */
    public void clear() {
        generation++;
        shownSource = null;
        volume = null;
        world.getChildren().clear();
        outline.getChildren().clear();
        sliceSlider.setDisable(true);
        sliceLabel.setKey("");
        statusLabel.setKey("railroad.nbt_viewer.render.none");
    }

    /**
     * Shows or hides the choice of how many chunks around the selected one are drawn.
     *
     * @param shown true to show the choice
     */
    public void setAreaChoiceShown(boolean shown) {
        areaBox.setVisible(shown);
        areaBox.setManaged(shown);
    }

    /**
     * Returns the chosen width of the drawn area in chunks, an odd number so the selected chunk sits in the middle.
     *
     * @return the area width in chunks
     */
    public int area() {
        Integer area = areaBox.getValue();
        return area == null ? DEFAULT_AREA : area;
    }

    /**
     * Sets what runs when a different area width is chosen.
     *
     * @param action the action to run
     */
    public void setOnAreaChanged(Runnable action) {
        areaBox.valueProperty().addListener((_, _, _) -> action.run());
    }

    /**
     * Returns the number of meshes currently drawn, one per block colour.
     *
     * @return the mesh count
     */
    public int meshCount() {
        return world.getChildren().size();
    }

    private void showVolume(BlockVolume shown, int top, List<BlockMeshBuilder.MeshPart> parts, int filled) {
        volume = shown;
        if (top < 0) {
            statusLabel.setKey("railroad.nbt_viewer.render.empty");
            return;
        }

        centre.setX(-shown.sizeX() / 2.0);
        int highest = shown.sizeY() - 1;
        centre.setY(-shown.sizeY() / 2.0);
        centre.setZ(-shown.sizeZ() / 2.0);
        settingSlice = true;
        sliceSlider.setMax(highest);
        sliceSlider.setValue(highest);
        settingSlice = false;
        resetView();
        outline.getChildren().setAll(outlineEdges(shown.sizeX(), shown.sizeY(), shown.sizeZ()));
        sliceSlider.setDisable(highest == 0);
        updateSliceLabel(highest);
        showParts(parts);
        statusLabel.setKey("railroad.nbt_viewer.render.blocks", filled, shown.sizeX(), shown.sizeY(), shown.sizeZ(),
            shown.minY(), shown.minY() + highest);
    }

    private void rebuildMesh(int layer) {
        BlockVolume shown = volume;
        if (shown == null)
            return;

        updateSliceLabel(layer);
        int current = ++generation;
        Thread.ofVirtual().name("chunk-render-slice").start(() -> {
            List<BlockMeshBuilder.MeshPart> parts = BlockMeshBuilder.build(shown, layer);
            Platform.runLater(() -> {
                if (current == generation) {
                    showParts(parts);
                }
            });
        });
    }

    private void updateSliceLabel(int layer) {
        BlockVolume shown = volume;
        sliceLabel.setKey("railroad.nbt_viewer.render.slice", shown == null ? layer : shown.minY() + layer);
    }

    private void showParts(List<BlockMeshBuilder.MeshPart> parts) {
        List<MeshView> views = new ArrayList<>(parts.size());
        parts.stream()
            .sorted(Comparator.comparingInt((BlockMeshBuilder.MeshPart part) -> part.argb() >>> 24).reversed())
            .forEach(part -> views.add(meshView(part)));
        world.getChildren().setAll(views);
    }

    private void resetView() {
        BlockVolume shown = volume;
        yaw.setAngle(DEFAULT_YAW);
        pitch.setAngle(DEFAULT_PITCH);
        if (shown != null) {
            camera.setTranslateZ(-fittingDistance(shown.sizeX(), sliceSlider.getMax() + 1, shown.sizeZ(),
                viewport.getWidth(), viewport.getHeight()));
        }
    }

    private void installControls(Pane viewport) {
        viewport.setOnMousePressed(event -> {
            dragX = event.getSceneX();
            dragY = event.getSceneY();
            viewport.requestFocus();
        });

        viewport.setOnMouseDragged(event -> {
            yaw.setAngle(yaw.getAngle() - (event.getSceneX() - dragX) * DRAG_DEGREES_PER_PIXEL);
            pitch.setAngle(Math.clamp(pitch.getAngle() + (event.getSceneY() - dragY) * DRAG_DEGREES_PER_PIXEL,
                -MAX_PITCH, MAX_PITCH));
            dragX = event.getSceneX();
            dragY = event.getSceneY();
        });

        viewport.setOnScroll(event -> {
            double distance = -camera.getTranslateZ() * Math.pow(ZOOM_PER_SCROLL_PIXEL, -event.getDeltaY());
            camera.setTranslateZ(-Math.clamp(distance, MIN_DISTANCE, MAX_DISTANCE));
            event.consume();
        });
    }

    /**
     * Works out how far the camera must stand for a box to fill the view without being cut off from any angle.
     *
     * @param sizeX the box width
     * @param sizeY the box height
     * @param sizeZ the box depth
     * @param viewWidth the view width in pixels, or zero if not yet known
     * @param viewHeight the view height in pixels, or zero if not yet known
     * @return the camera distance
     */
    public static double fittingDistance(
        double sizeX,
        double sizeY,
        double sizeZ,
        double viewWidth,
        double viewHeight
    ) {
        double radius = Math.sqrt(sizeX * sizeX + sizeY * sizeY + sizeZ * sizeZ) / 2;
        double aspect = viewWidth > 0 && viewHeight > 0 ? Math.min(1, viewWidth / viewHeight) : 1;
        double halfAngle = Math.atan(Math.tan(Math.toRadians(FIELD_OF_VIEW / 2)) * aspect);
        return Math.clamp(radius / Math.sin(halfAngle) * FRAME_MARGIN, MIN_DISTANCE, MAX_DISTANCE);
    }

    private static List<Box> outlineEdges(double sizeX, double sizeY, double sizeZ) {
        var material = new PhongMaterial(Color.rgb(128, 128, 128, 0.6));
        List<Box> edges = new ArrayList<>(12);
        for (double y : new double[]{0, sizeY}) {
            for (double z : new double[]{0, sizeZ}) {
                edges.add(edge(sizeX, OUTLINE_WIDTH, OUTLINE_WIDTH, sizeX / 2, y, z, material));
            }

            for (double x : new double[]{0, sizeX}) {
                edges.add(edge(OUTLINE_WIDTH, OUTLINE_WIDTH, sizeZ, x, y, sizeZ / 2, material));
            }
        }

        for (double x : new double[]{0, sizeX}) {
            for (double z : new double[]{0, sizeZ}) {
                edges.add(edge(OUTLINE_WIDTH, sizeY, OUTLINE_WIDTH, x, sizeY / 2, z, material));
            }
        }

        return edges;
    }

    private static Box edge(
        double width,
        double height,
        double depth,
        double x,
        double y,
        double z,
        PhongMaterial material
    ) {
        var box = new Box(width, height, depth);
        box.setTranslateX(x);
        box.setTranslateY(y);
        box.setTranslateZ(z);
        box.setMaterial(material);
        return box;
    }

    /**
     * Turns one coloured group of quads into a drawable mesh.
     *
     * @param part the quads to draw
     * @return the mesh, drawn from both sides in the part's colour
     */
    public static MeshView meshView(BlockMeshBuilder.MeshPart part) {
        var mesh = new TriangleMesh();
        mesh.getPoints().setAll(part.points());
        mesh.getTexCoords().setAll(0, 0);
        int[] triangles = part.triangles();
        int[] faces = new int[triangles.length * 2];
        for (int index = 0; index < triangles.length; index++) {
            faces[index * 2] = triangles[index];
        }

        mesh.getFaces().setAll(faces);
        int argb = part.argb();
        var material = new PhongMaterial(Color.rgb((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF,
            ((argb >>> 24) & 0xFF) / 255.0));
        var view = new MeshView(mesh);
        view.setMaterial(material);
        view.setCullFace(CullFace.NONE);
        return view;
    }

    private static Color fillOf(@Nullable Background background) {
        if (background != null && !background.getFills().isEmpty()
            && background.getFills().getFirst().getFill() instanceof Color color)
            return color;

        return Color.TRANSPARENT;
    }
}
