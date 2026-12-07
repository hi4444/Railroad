package dev.railroadide.railroad.ide.projectexplorer.dialog;

import dev.railroadide.railroad.Services;
import dev.railroadide.railroad.ide.projectexplorer.FileCreateType;
import dev.railroadide.railroad.ide.projectexplorer.FileCreation;
import dev.railroadide.railroad.ide.projectexplorer.FileTemplate;
import dev.railroadide.railroad.localization.L18n;
import dev.railroadide.railroad.ui.RRButton;
import dev.railroadide.railroad.ui.RRListView;
import dev.railroadide.railroad.ui.RRTextField;
import dev.railroadide.railroad.ui.localized.LocalizedLabel;
import dev.railroadide.railroad.ui.styling.ButtonVariant;
import dev.railroadide.railroad.utility.FileIcons;
import dev.railroadide.railroad.window.DialogBuilder;
import dev.railroadide.railroad.window.WindowBuilder;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Asks for a name and a template, then creates a file, folder or Java package in a project folder.
 */
public final class CreateFileDialog {
    private static final double ROW_HEIGHT = 32;
    private static final int VISIBLE_ROWS = 7;
    private static final double TEXT_WIDTH = 420;
    private static final int VISIBLE_PATH_SEGMENTS = 4;
    private static final int PREVIEW_LINES = 12;

    private final Path directory;
    private final RRTextField nameField = new RRTextField("railroad.dialog.create_file.name.prompt");
    private final RRListView<FileTemplate> templateList = new RRListView<>();
    private final LocalizedLabel statusLabel = new LocalizedLabel("");
    private final LocalizedLabel sourceLabel = new LocalizedLabel("railroad.dialog.create_file.source_preview");
    private final Label sourcePreview = new Label();
    private final VBox sourceBox = new VBox(sourceLabel, sourcePreview);
    private final RRButton createButton = new RRButton("railroad.dialog.create_file.create");
    private Stage stage;
    private String suggestedName = "";

    private CreateFileDialog(Path directory, FileCreateType type) {
        this.directory = directory;
        List<FileTemplate> templates = FileCreation.templatesFor(type);
        templateList.getItems().setAll(templates);
        templateList.setCellFactory(_ -> new TemplateCell());
        templateList.setPrefHeight(Math.min(templates.size(), VISIBLE_ROWS) * ROW_HEIGHT + 4);
        templateList.getSelectionModel().selectedItemProperty()
            .addListener((_, _, template) -> templateChanged(template));
        nameField.textProperty().addListener((_, _, _) -> refresh());
        nameField.setOnAction(_ -> create());
        nameField.addEventFilter(KeyEvent.KEY_PRESSED, this::moveTemplateSelection);
        createButton.setVariant(ButtonVariant.SUCCESS);
        createButton.setOnAction(_ -> create());
        statusLabel.getStyleClass().add("create-file-dialog-status");
        nameField.getStyleClass().add("create-file-name");
        createButton.getStyleClass().add("create-file-submit");
        sourceLabel.getStyleClass().add("create-file-dialog-section");
        sourcePreview.getStyleClass().add("create-file-dialog-source");
        sourcePreview.setMaxWidth(TEXT_WIDTH);
        sourceBox.managedProperty().bind(sourceBox.visibleProperty());
        sourceBox.setVisible(false);
        templateList.getSelectionModel().selectFirst();
    }

    /**
     * Shows the creation dialog owned by the supplied window.
     *
     * @param owner window owning the creation dialog
     * @param directory folder the new entry is created in
     * @param type kind of file or directory to create
     * @return the shown dialog
     */
    public static Stage open(Window owner, Path directory, FileCreateType type) {
        var dialog = new CreateFileDialog(directory, type);
        dialog.show(owner, type);
        return dialog.stage;
    }

    private void show(Window owner, FileCreateType type) {
        var cancelButton = new RRButton("railroad.generic.cancel");
        cancelButton.setVariant(ButtonVariant.SECONDARY);
        cancelButton.setOnAction(_ -> stage.close());
        var nameLabel = new LocalizedLabel("railroad.dialog.create_file.name");
        nameLabel.setLabelFor(nameField);
        nameLabel.getStyleClass().add("create-file-dialog-section");
        Path absolute = directory.toAbsolutePath().normalize();
        var locationLabel = new LocalizedLabel("railroad.dialog.create_file.location", shortPath(absolute));
        locationLabel.setTooltip(new Tooltip(absolute.toString()));
        locationLabel.setGraphic(FileIcons.icon(absolute));
        locationLabel.getStyleClass().add("create-file-dialog-location");
        var content = new VBox(locationLabel, nameLabel, nameField);
        if (templateList.getItems().size() > 1) {
            var templateLabel = new LocalizedLabel("railroad.dialog.create_file.template");
            templateLabel.setLabelFor(templateList);
            templateLabel.getStyleClass().add("create-file-dialog-section");
            content.getChildren().addAll(templateLabel, templateList);
        }

        content.getChildren().addAll(sourceBox, statusLabel);
        content.getStyleClass().add("create-file-dialog");
        content.getChildren().stream().filter(LocalizedLabel.class::isInstance).map(LocalizedLabel.class::cast)
            .forEach(label -> {
                label.setWrapText(true);
                label.setMaxWidth(TEXT_WIDTH);
                label.setMinHeight(Region.USE_PREF_SIZE);
            });

        String title = titleKey(type);
        DialogBuilder builder = DialogBuilder.create().title(title).contentNode(content).buttons(createButton,
            cancelButton);
        stage = WindowBuilder.create().title(title, true).owner(owner).resizable(false).shouldBlockOwnerWindow(true)
            .stageStyle(StageStyle.UTILITY).scene(builder.buildScene()).build();
        stage.getScene().addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                event.consume();
                stage.close();
            }
        });

        Platform.runLater(() -> {
            nameField.requestFocus();
            nameField.selectAll();
        });
    }

    private void moveTemplateSelection(KeyEvent event) {
        if (event.getCode() != KeyCode.UP && event.getCode() != KeyCode.DOWN || templateList.getItems().size() < 2)
            return;

        if (event.getCode() == KeyCode.UP) {
            templateList.getSelectionModel().selectPrevious();
        } else {
            templateList.getSelectionModel().selectNext();
        }

        templateList.scrollTo(templateList.getSelectionModel().getSelectedIndex());
        event.consume();
    }

    private void templateChanged(FileTemplate template) {
        if (template == null)
            return;

        String current = nameField.getText();
        if (current.isEmpty() || current.equals(suggestedName)) {
            nameField.setText(template.suggestedName());
        }

        suggestedName = template.suggestedName();
        refresh();
    }

    private void refresh() {
        FileTemplate template = templateList.getSelectionModel().getSelectedItem();
        String name = Objects.requireNonNullElse(nameField.getText(), "");
        if (template == null || name.isBlank()) {
            showStatus("", null, false);
            sourceBox.setVisible(false);
            createButton.setDisable(true);
            return;
        }

        Optional<String> problem = FileCreation.validate(directory, name, template);
        if (problem.isPresent()) {
            showStatus(problem.get(), null, true);
        } else {
            Path target = FileCreation.target(directory, name, template);
            showStatus("railroad.dialog.create_file.preview", target, false,
                directory.relativize(target).toString().replace('\\', '/'));
        }

        showSource(template, problem.isPresent() ? null : FileCreation.target(directory, name, template));
        createButton.setDisable(problem.isPresent());
        if (stage != null) {
            stage.sizeToScene();
        }
    }

    private void create() {
        refresh();
        FileTemplate template = templateList.getSelectionModel().getSelectedItem();
        if (createButton.isDisabled() || template == null)
            return;

        try {
            Path created = FileCreation.create(directory, nameField.getText(), template);
            stage.close();
            if (Files.isRegularFile(created)) {
                Services.EDITOR_TAB_MANAGER.openAndFocus(created);
            }
        } catch (IOException exception) {
            showStatus("railroad.dialog.create_file.error.io", null, true,
                Objects.requireNonNullElse(exception.getMessage(), exception.toString()));
        }
    }

    private void showSource(FileTemplate template, Path target) {
        boolean shown = target != null && template.kind() != FileTemplate.Kind.FOLDER
            && template.kind() != FileTemplate.Kind.PACKAGE;
        sourceBox.setVisible(shown);
        if (!shown)
            return;

        List<String> lines = FileCreation.content(target, template).strip().lines().toList();
        String text = String.join("\n", lines.subList(0, Math.min(lines.size(), PREVIEW_LINES)));
        sourcePreview.setText(lines.size() > PREVIEW_LINES ? text + "\n…" : text);
    }

    private void showStatus(String key, Path target, boolean error, Object... arguments) {
        statusLabel.setKey(key, arguments);
        statusLabel.getStyleClass().removeAll("create-file-dialog-error", "create-file-dialog-preview");
        if (key.isEmpty()) {
            statusLabel.setGraphic(null);
            return;
        }

        statusLabel.getStyleClass().add(error ? "create-file-dialog-error" : "create-file-dialog-preview");
        statusLabel.setGraphic(error ? new FontIcon(FontAwesomeSolid.EXCLAMATION_CIRCLE) : FileIcons.icon(target));
    }

    private static String shortPath(Path path) {
        int count = path.getNameCount();
        if (count <= VISIBLE_PATH_SEGMENTS)
            return path.toString();

        return "..." + path.getFileSystem().getSeparator() + path.subpath(count - VISIBLE_PATH_SEGMENTS, count);
    }

    private static String titleKey(FileCreateType type) {
        return switch (type) {
            case FILE -> "railroad.dialog.create_file.title.file";
            case FOLDER -> "railroad.dialog.create_file.title.folder";
            case PACKAGE -> "railroad.dialog.create_file.title.package";
            case JAVA_CLASS -> "railroad.dialog.create_file.title.java_class";
            case JSON -> "railroad.dialog.create_file.title.json";
            case TXT -> "railroad.dialog.create_file.title.txt";
            case MINECRAFT_RESOURCE -> "railroad.dialog.create_file.title.minecraft_resource";
        };
    }

    /**
     * Shows a template with its coloured icon, translated name and file extension.
     */
    public static class TemplateCell extends ListCell<FileTemplate> {
        private final FontIcon icon = new FontIcon();
        private final Label name = new Label();
        private final Label extension = new Label();
        private final HBox content;

        /**
         * Creates an empty cell.
         */
        public TemplateCell() {
            var spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            content = new HBox(8, icon, name, spacer, extension);
            content.setAlignment(Pos.CENTER_LEFT);
            icon.getStyleClass().add("file-icon");
            extension.getStyleClass().add("create-file-dialog-extension");
            getStyleClass().add("create-file-dialog-template");
        }

        @Override
        protected void updateItem(FileTemplate item, boolean empty) {
            super.updateItem(item, empty);
            setText(null);
            if (empty || item == null) {
                setGraphic(null);
                return;
            }

            icon.setIconCode(item.icon());
            icon.getStyleClass().removeIf(style -> style.startsWith("file-icon-"));
            icon.getStyleClass().add(iconKind(item).styleClass());
            name.setText(L18n.localize(item.labelKey()));
            extension.setText(item.extension().isEmpty() ? "" : "." + item.extension());
            setGraphic(content);
        }

        private static FileIcons.Kind iconKind(FileTemplate template) {
            return switch (template.kind()) {
                case FOLDER, PACKAGE -> FileIcons.Kind.FOLDER;
                default -> FileIcons.kind("file." + template.extension());
            };
        }
    }
}
