package dev.railroadide.railroad.ui;

import dev.railroadide.railroad.settings.Settings;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.control.Tooltip;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Applies the {@link Settings#SHOW_HOVER_TEXT} setting to every tooltip in the application.
 * <p>
 * Tooltips are created in many places, so instead of checking the setting at each one, this watches for tooltip
 * windows opening. While hover text is off, a tooltip that opens is hidden and never shown again until the setting
 * is turned back on.
 */
public final class HoverTextVisibility {
    private static final Map<Tooltip, Duration> HIDDEN_TOOLTIPS = new WeakHashMap<>();
    private static boolean installed;

    private HoverTextVisibility() {
    }

    /**
     * Starts applying the setting. Must be called on the JavaFX application thread; later calls do nothing.
     */
    public static void install() {
        if (installed)
            return;

        installed = true;
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                for (Window window : change.getAddedSubList()) {
                    if (window instanceof Tooltip tooltip && !isEnabled()) {
                        hide(tooltip);
                        Platform.runLater(tooltip::hide);
                    }
                }
            }
        });

        Settings.SHOW_HOVER_TEXT.addListener((_, enabled) -> {
            if (Boolean.FALSE.equals(enabled))
                return;

            if (Platform.isFxApplicationThread()) {
                showAll();
            } else {
                Platform.runLater(HoverTextVisibility::showAll);
            }
        });
    }

    /**
     * Reports whether hover text is turned on.
     *
     * @return {@code true} unless the user turned hover text off
     */
    public static boolean isEnabled() {
        return !Boolean.FALSE.equals(Settings.SHOW_HOVER_TEXT.getOrDefaultValue());
    }

    /**
     * Stops a tooltip from showing until {@link #showAll()} runs, remembering its original show delay.
     *
     * @param tooltip the tooltip to hide
     */
    public static void hide(Tooltip tooltip) {
        HIDDEN_TOOLTIPS.putIfAbsent(tooltip, tooltip.getShowDelay());
        tooltip.setOpacity(0);
        tooltip.setShowDelay(Duration.INDEFINITE);
    }

    /**
     * Lets every tooltip hidden by {@link #hide(Tooltip)} show again with its original delay.
     */
    public static void showAll() {
        HIDDEN_TOOLTIPS.forEach((tooltip, delay) -> {
            tooltip.setShowDelay(delay);
            tooltip.setOpacity(1);
        });

        HIDDEN_TOOLTIPS.clear();
    }
}
