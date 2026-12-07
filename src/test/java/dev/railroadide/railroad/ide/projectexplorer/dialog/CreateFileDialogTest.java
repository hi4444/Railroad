package dev.railroadide.railroad.ide.projectexplorer.dialog;

import dev.railroadide.railroad.ide.projectexplorer.FileCreateType;
import dev.railroadide.railroad.ide.projectexplorer.FileTemplate;
import dev.railroadide.railroad.ui.RRButton;
import dev.railroadide.railroad.ui.RRListView;
import dev.railroadide.railroad.ui.RRTextField;
import dev.railroadide.railroad.ui.localized.LocalizedLabel;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;

import static dev.railroadide.railroad.ide.ui.codeeditor.CodeEditorRequestTestSupport.onFx;
import static dev.railroadide.railroad.ide.ui.codeeditor.CodeEditorRequestTestSupport.startFx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CreateFileDialogTest {
    @BeforeAll
    public static void initializeFx() throws Exception {
        startFx();
        onFx(() -> {
            Platform.setImplicitExit(false);
            return null;
        });
    }

    @Test
    public void changingTheTemplateKeepsTheNameAndUpdatesTheSourcePreview(@TempDir Path folder) throws Exception {
        onFx(() -> {
            CreateFileDialog dialog = dialog(folder);
            RRTextField name = field(dialog, "nameField");
            RRListView<FileTemplate> templates = field(dialog, "templateList");
            Label source = field(dialog, "sourcePreview");
            VBox sourceBox = field(dialog, "sourceBox");

            name.setText("Reader");
            assertTrue(sourceBox.isVisible());
            assertEquals("public class Reader {\n\n}", source.getText());

            templates.getSelectionModel().select(FileTemplate.JAVA_INTERFACE);
            assertEquals("Reader", name.getText());
            assertEquals("public interface Reader {\n\n}", source.getText());

            name.setText("");
            assertFalse(sourceBox.isVisible());
            return null;
        });
    }

    @Test
    public void duplicateNamesAreRefusedAndKeepTheExistingSource(@TempDir Path folder) throws Exception {
        Path existing = Files.writeString(folder.resolve("Reader.java"), "class Reader {}\n");
        onFx(() -> {
            CreateFileDialog dialog = dialog(folder);
            RRTextField name = field(dialog, "nameField");
            RRButton create = field(dialog, "createButton");
            LocalizedLabel status = field(dialog, "statusLabel");

            name.setText("Reader");
            assertTrue(create.isDisabled());
            assertEquals("railroad.dialog.create_file.error.exists", status.getKey());
            create.fire();

            name.setText("Writer");
            assertFalse(create.isDisabled());
            return null;
        });

        assertEquals("class Reader {}\n", Files.readString(existing));
    }

    private static CreateFileDialog dialog(Path folder) throws ReflectiveOperationException {
        Constructor<CreateFileDialog> constructor = CreateFileDialog.class.getDeclaredConstructor(Path.class,
            FileCreateType.class);
        constructor.setAccessible(true);
        return constructor.newInstance(folder, FileCreateType.JAVA_CLASS);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(CreateFileDialog dialog, String name) throws ReflectiveOperationException {
        Field field = CreateFileDialog.class.getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(dialog);
    }
}
