package dev.railroadide.railroad.ide.ui.music;

import dev.railroadide.railroad.ide.ui.IDEContentRouter;
import dev.railroadide.railroad.ide.ui.WorkspaceContentTargets;
import dev.railroadide.railroad.localization.L18n;
import dev.railroadide.railroad.plugin.spi.dto.Project;
import dev.railroadide.railroad.ui.localized.LocalizedLabel;
import dev.railroadide.railroad.window.DialogBuilder;
import dev.railroadide.railroad.window.WindowBuilder;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import org.jetbrains.annotations.Nullable;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Opens the music editor from the Tools menu as its own editor tab, holding a new song that is not saved to a file.
 * The song is shared by exporting it, so closing a tab with notes asks first.
 */
public final class MusicEditorTabs {
    private static int opened;

    private MusicEditorTabs() {
    }

    /**
     * Opens a new music editor tab in the code editor.
     *
     * @param project the open project, whose folder file choosers and resource pack exports start in, or null
     */
    public static void openNew(@Nullable Project project) {
        IDEContentRouter.routeActive(WorkspaceContentTargets.CODE_EDITOR, tabPane -> {
            var sequencer = MusicSequencerPane.untitled(project == null ? null : project.getPath());
            var tab = new Tab(title(++opened), sequencer);
            tab.setGraphic(new FontIcon(FontAwesomeSolid.MUSIC));
            tab.setOnCloseRequest(event -> {
                if (sequencer.getSong().notes().isEmpty())
                    return;

                event.consume();
                confirmClose(tabPane, tab, sequencer);
            });

            tab.setOnClosed(_ -> sequencer.close());
            tabPane.getTabs().add(tab);
            tabPane.getSelectionModel().select(tab);
        });
    }

    /**
     * Names the tab, numbering every editor after the first.
     *
     * @param number how many music editors have been opened, including this one
     * @return the tab title
     */
    public static String title(int number) {
        String title = L18n.localize("railroad.menu.tools.music_editor");
        return number <= 1 ? title : title + " " + number;
    }

    private static void confirmClose(TabPane tabPane, Tab tab, MusicSequencerPane sequencer) {
        var message = new LocalizedLabel("railroad.music_editor.close.message");
        message.setWrapText(true);
        message.setMaxWidth(360);
        WindowBuilder.createDialog("railroad.music_editor.close.title", DialogBuilder.create()
            .title("railroad.music_editor.close.title")
            .contentNode(message)
            .onConfirm(() -> {
                tabPane.getTabs().remove(tab);
                sequencer.close();
            }));
    }
}
