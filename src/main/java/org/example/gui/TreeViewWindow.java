package org.example.gui;

import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import org.example.api.dto.TreeSnapshotDto;

/**
 * Отдельное (немодальное) окно для визуализации B-дерева.
 * Главное окно вызывает update(...) после каждой операции, поэтому картинка всегда актуальна,
 * даже если дерево было заменено целиком (загрузка, генерация).
 */
public class TreeViewWindow {

    private final Stage window;
    private final TreeCanvas treeCanvas;
    private final Label info = new Label();

    public TreeViewWindow(Stage owner, Runnable refresh) {
        this.window = new Stage();
        this.window.initOwner(owner);
        this.window.setTitle("Визуализация B-дерева");

        this.treeCanvas = new TreeCanvas(900, 600);

        // Кнопка «Обновить» — запрос нового снимка с сервера
        Button refreshBtn = new Button("Обновить");
        refreshBtn.setOnAction(e -> refresh.run());

        // Кнопка «Закрыть»
        Button closeBtn = new Button("Закрыть");
        closeBtn.setOnAction(e -> window.close());

        HBox buttons = new HBox(10, refreshBtn, closeBtn);
        buttons.setPadding(new Insets(10));

        info.setPadding(new Insets(10));

        BorderPane root = new BorderPane();
        root.setTop(info);
        root.setCenter(new ScrollPane(treeCanvas.getCanvas()));
        root.setBottom(buttons);

        window.setScene(new Scene(root, 920, 680));
    }

    public boolean isShowing() {
        return window.isShowing();
    }

    /** Показать окно (вынести на передний план) и сразу нарисовать дерево. */
    public void show(TreeSnapshotDto tree) {
        window.show();
        window.toFront();
        update(tree);
    }

    /** Перерисовать окно для (возможно, нового) дерева с подсветкой указанных узлов. */
    public void update(TreeSnapshotDto tree) {
        String note = treeCanvas.draw(tree);

        StringBuilder text = new StringBuilder("Элементов в дереве: " + tree.size());
        text.append("   |   Снимок сервера");
        if (!note.isEmpty()) {
            text.append("   |   ").append(note);
        }
        info.setText(text.toString());
    }
}
