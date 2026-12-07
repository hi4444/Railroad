package dev.railroadide.railroad.ui;

import javafx.application.Platform;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers turning hover text off and back on.
 */
public class HoverTextVisibilityTest {
    /**
     * Starts the JavaFX toolkit once for the tests.
     *
     * @throws InterruptedException if interrupted while waiting
     */
    @BeforeAll
    public static void startToolkit() throws InterruptedException {
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(started::countDown);
        }

        assertTrue(started.await(10, TimeUnit.SECONDS));
    }

    /**
     * A hidden tooltip never shows, and showing all brings back its own delay.
     *
     * @throws Exception if the check fails on the JavaFX thread
     */
    @Test
    public void hiddenTooltipsGetTheirDelayBack() throws Exception {
        var task = new FutureTask<Void>(() -> {
            var tooltip = new Tooltip("Save");
            tooltip.setShowDelay(Duration.millis(250));

            HoverTextVisibility.hide(tooltip);
            HoverTextVisibility.hide(tooltip);
            assertEquals(Duration.INDEFINITE, tooltip.getShowDelay());
            assertEquals(0, tooltip.getOpacity());

            HoverTextVisibility.showAll();
            assertEquals(Duration.millis(250), tooltip.getShowDelay());
            assertEquals(1, tooltip.getOpacity());
            return null;
        });

        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }
}
