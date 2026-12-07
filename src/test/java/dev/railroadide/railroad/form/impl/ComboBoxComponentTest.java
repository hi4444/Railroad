package dev.railroadide.railroad.form.impl;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.control.ComboBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers combo boxes whose items arrive after they are shown, such as the version lists in project creation.
 */
public class ComboBoxComponentTest {
    /**
     * Starts the JavaFX toolkit once for these tests.
     *
     * @throws InterruptedException if waiting for the toolkit is interrupted
     */
    @BeforeAll
    public static void startJavaFx() throws InterruptedException {
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(started::countDown);
        }

        assertTrue(started.await(10, TimeUnit.SECONDS));
    }

    /**
     * Items that arrive late select the default, a choice the user made is kept while it is still offered, and a
     * choice that is no longer offered falls back to the default.
     *
     * @throws Exception if the JavaFX work fails
     */
    @Test
    public void lateItemsSelectTheDefaultAndKeepAStillOfferedChoice() throws Exception {
        onFxThread(() -> {
            ObservableList<String> versions = FXCollections.observableArrayList();
            var comboBox = new ComboBox<>(versions);
            versions.addListener((ListChangeListener<String>) _ -> ComboBoxComponent
                .selectDefaultIfMissing(comboBox, () -> versions.isEmpty() ? null : versions.getFirst()));
            assertNull(comboBox.getValue());

            versions.setAll(List.of("1.21.4", "1.21.3"));
            assertEquals("1.21.4", comboBox.getValue());

            comboBox.setValue("1.21.3");
            versions.setAll(List.of("1.21.5", "1.21.4", "1.21.3"));
            assertEquals("1.21.3", comboBox.getValue());

            versions.setAll(List.of("1.20.1"));
            assertEquals("1.20.1", comboBox.getValue());
            return null;
        });
    }

    /**
     * Without a usable default, a choice that is no longer offered is cleared instead of left behind.
     *
     * @throws Exception if the JavaFX work fails
     */
    @Test
    public void aChoiceThatIsNoLongerOfferedIsClearedWithoutADefault() throws Exception {
        onFxThread(() -> {
            var comboBox = new ComboBox<>(FXCollections.observableArrayList("a", "b"));
            comboBox.setValue("b");
            comboBox.getItems().setAll("c");
            ComboBoxComponent.selectDefaultIfMissing(comboBox, null);
            assertNull(comboBox.getValue());
            return null;
        });
    }

    private static <T> T onFxThread(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }
}
