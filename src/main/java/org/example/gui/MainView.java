package org.example.gui;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.example.client.ApiClient;
import org.example.client.ApiException;
import org.example.api.dto.*;
import org.example.api.mapper.ProductDtoMapper;
import org.example.io.CsvLoader;
import org.example.model.*;
import org.example.serialization.CatalogData;
import org.example.serialization.SchemaVersions;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public class MainView {

    private static final int MAX_SHOWN_ERRORS = 200;

    private static final int MAX_GENERATE = 500_000;

    private final Stage stage;
    private final ApiClient api;

    private final ObservableList<Product> products = FXCollections.observableArrayList();

    private final TableView<Product> table = new TableView<>();
    private final CsvLoader csvLoader = new CsvLoader();

    private Button editBtn;
    private Button deleteBtn;
    private final Label statusLabel = new Label("Готово");

    private final TextField findField = new TextField();
    private final TextField rangeFromField = new TextField();
    private final TextField rangeToField = new TextField();

    /** Окно визуализации; создаётся при первом показе и потом переиспользуется. */
    private TreeViewWindow treeWindow;

    public MainView(Stage stage, ApiClient api) {
        this.stage = stage;
        this.api = api;
        buildUI();
    }

    private void buildUI() {
        table.setItems(products);

        TableColumn<Product, String> typeCol = new TableColumn<>("Тип");
        typeCol.setCellValueFactory(cd -> {
            Product p = cd.getValue();
            return new javafx.beans.property.SimpleStringProperty(p.getClass().getSimpleName());
        });
        typeCol.setPrefWidth(140);

        TableColumn<Product, Integer> articleCol = new TableColumn<>("Артикул");
        articleCol.setCellValueFactory(new PropertyValueFactory<>("article"));
        articleCol.setPrefWidth(80);

        TableColumn<Product, String> nameCol = new TableColumn<>("Название");
        nameCol.setCellValueFactory(new PropertyValueFactory<>("name"));
        nameCol.setPrefWidth(200);

        TableColumn<Product, String> categoryCol = new TableColumn<>("Категория");
        categoryCol.setCellValueFactory(new PropertyValueFactory<>("category"));
        categoryCol.setPrefWidth(140);

        TableColumn<Product, Double> priceCol = new TableColumn<>("Цена");
        priceCol.setCellValueFactory(new PropertyValueFactory<>("price"));
        priceCol.setPrefWidth(100);

        TableColumn<Product, Integer> stockCol = new TableColumn<>("Остаток");
        stockCol.setCellValueFactory(new PropertyValueFactory<>("stock"));
        stockCol.setPrefWidth(80);

        TableColumn<Product, String> warrantyCol = new TableColumn<>("Гарантия (мес.)");
        warrantyCol.setCellValueFactory(cd -> {
            Product p = cd.getValue();
            String text = (p instanceof WarrantyProduct wp)
                    ? String.valueOf(wp.getWarrantyMonths())
                    : "—";
            return new javafx.beans.property.SimpleStringProperty(text);
        });
        warrantyCol.setPrefWidth(120);

        TableColumn<Product, String> discontinuedCol = new TableColumn<>("Снят с продажи");
        discontinuedCol.setCellValueFactory(cd -> {
            Product p = cd.getValue();
            String text = (p instanceof DiscontinuedProduct dp && dp.getDiscontinuedDate() != null)
                    ? dp.getDiscontinuedDate().toString()
                    : "—";
            return new javafx.beans.property.SimpleStringProperty(text);
        });
        discontinuedCol.setPrefWidth(130);

        TableColumn<Product, Double> ratingCol = new TableColumn<>("Рейтинг");       // поле версии 2
        ratingCol.setCellValueFactory(new PropertyValueFactory<>("rating"));
        ratingCol.setPrefWidth(80);

        TableColumn<Product, String> noteCol = new TableColumn<>("Заметка");         // поле версии 3
        noteCol.setCellValueFactory(new PropertyValueFactory<>("note"));
        noteCol.setPrefWidth(200);

        table.getColumns().addAll(typeCol, articleCol, nameCol, categoryCol,
                priceCol, stockCol, warrantyCol, discontinuedCol, ratingCol, noteCol);

        table.setPlaceholder(new Label("Нет данных. Нажмите «Загрузить пример» или «Сгенерировать N»."));

        table.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldVal, newVal) -> updateButtonsState()
        );

        // ---------- Панель поиска и диапазона ----------
        findField.setPromptText("Артикул");
        findField.setPrefWidth(100);
        findField.setOnAction(e -> onFind());
        Button findBtn = new Button("Найти");
        findBtn.setOnAction(e -> onFind());

        rangeFromField.setPromptText("от");
        rangeFromField.setPrefWidth(80);
        rangeToField.setPromptText("до");
        rangeToField.setPrefWidth(80);
        Button rangeBtn = new Button("Показать диапазон");
        rangeBtn.setOnAction(e -> onRange());
        Button showAllBtn = new Button("Показать все");
        showAllBtn.setOnAction(e -> refreshTable());
        Button refreshBtn = new Button("Обновить");
        refreshBtn.setOnAction(e -> refreshTable());

        HBox searchBar = new HBox(10,
                new Label("Поиск по артикулу:"), findField, findBtn,
                new Separator(javafx.geometry.Orientation.VERTICAL),
                new Label("Диапазон артикулов:"), rangeFromField, rangeToField, rangeBtn, showAllBtn, refreshBtn);
        searchBar.setAlignment(Pos.CENTER_LEFT);
        searchBar.setPadding(new Insets(10));

        // ---------- Кнопки операций ----------
        Button loadExampleBtn = new Button("Загрузить пример");
        Button loadBtn = new Button("Загрузить из CSV");
        Button saveBtn = new Button("Сохранить в CSV");
        Button exportBtn = new Button("Экспорт (JSON/BIN)");
        Button importBtn = new Button("Импорт (JSON/BIN)");
        Button addBtn = new Button("Добавить");
        editBtn = new Button("Изменить");
        deleteBtn = new Button("Удалить");
        Button statsBtn = new Button("Статистика");
        Button showTreeBtn = new Button("Показать дерево");
        Button generateBtn = new Button("Сгенерировать N");

        loadExampleBtn.setOnAction(e -> loadExample());
        loadBtn.setOnAction(e -> loadFromFileChooser());
        saveBtn.setOnAction(e -> saveToFileChooser());
        exportBtn.setOnAction(e -> onExport());
        importBtn.setOnAction(e -> onImport());
        addBtn.setOnAction(e -> onAdd());
        editBtn.setOnAction(e -> onEdit());
        deleteBtn.setOnAction(e -> onDelete());
        statsBtn.setOnAction(e -> onShowStats());
        showTreeBtn.setOnAction(e -> requestTree(null));
        generateBtn.setOnAction(e -> onGenerate());

        HBox buttons = new HBox(10,
                loadExampleBtn, loadBtn, saveBtn, exportBtn, importBtn, addBtn, editBtn, deleteBtn,
                statsBtn, showTreeBtn, generateBtn);
        buttons.setPadding(new Insets(10));

        statusLabel.setPadding(new Insets(0, 10, 10, 10));

        BorderPane root = new BorderPane();
        root.setTop(searchBar);
        root.setCenter(table);
        root.setBottom(new VBox(buttons, statusLabel));

        Scene scene = new Scene(root, 1500, 650);
        stage.setTitle("Каталог магазина — REST-клиент (ЛР6)");
        stage.setScene(scene);

        updateButtonsState();
    }

    public void show() {
        stage.show();
        refreshTable();
    }

    /** Преобразование DTO выполняется только для совместимости с таблицей и диалогом ЛР5. */
    private List<Product> displayModels(List<ProductDto> dtos) {
        return dtos.stream().map(ProductDtoMapper::toProduct).toList();
    }

    private void showProducts(List<Product> all, Integer select) {
        products.setAll(all);
        if (select != null) {
            all.stream().filter(p -> p.getArticle() == select).findFirst().ifPresent(p -> {
                table.getSelectionModel().select(p);
                table.scrollTo(p);
            });
        }
    }

    private void refreshTable() {
        network("Загрузка каталога", () -> displayModels(api.findAll()), all -> {
            showProducts(all, null);
            setStatus("Обновлено. Всего товаров: " + all.size());
            refreshOpenTree(null);
        });
    }

    private void setStatus(String text) { statusLabel.setText(text); }

    private void updateButtonsState() {
        Product selected = table.getSelectionModel().getSelectedItem();
        editBtn.setDisable(!(selected instanceof Editable));
        deleteBtn.setDisable(selected == null);
    }

    private void requestTree(Integer article) {
        network("Получение снимка B-дерева", () -> api.tree(article), snapshot -> {
            if (treeWindow == null) treeWindow = new TreeViewWindow(stage, () -> requestTree(null));
            treeWindow.show(snapshot);
        });
    }

    private void refreshOpenTree(Integer article) {
        if (treeWindow != null && treeWindow.isShowing()) {
            network("Обновление снимка B-дерева", () -> api.tree(article), snapshot -> treeWindow.update(snapshot));
        }
    }

    private Integer parseInt(String text, String fieldName) {
        try {
            int value = Integer.parseInt(text.trim());
            if (value <= 0) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException e) {
            showError("Ошибка ввода", "Поле «" + fieldName + "»: ожидается положительное целое число.");
            return null;
        }
    }

    private void onFind() {
        Integer key = parseInt(findField.getText(), "Артикул");
        if (key == null) return;
        network("Поиск товара", () -> api.findByArticle(key), found -> {
            List<Product> result = found.map(dto -> List.of(ProductDtoMapper.toProduct(dto))).orElseGet(List::of);
            showProducts(result, key);
            setStatus(found.isPresent() ? "Найден: " + found.get().name() : "Артикул " + key + " не найден");
            requestTree(key);
        });
    }

    private void onRange() {
        Integer from = parseInt(rangeFromField.getText(), "от");
        if (from == null) return;
        Integer to = parseInt(rangeToField.getText(), "до");
        if (to == null) return;
        if (from > to) { showError("Диапазон", "Начало диапазона больше конца."); return; }
        network("Диапазонный поиск", () -> displayModels(api.findInRange(from, to)), all -> {
            showProducts(all, null);
            setStatus("Диапазон [" + from + "; " + to + "]: найдено " + all.size());
        });
    }

    private void onAdd() {
        new ProductDialog(stage, null).showAndWait().ifPresent(product ->
                network("Добавление товара", () -> api.create(ProductDtoMapper.toDto(product)), created -> {
                    setStatus("Добавлен: " + created.name());
                    refreshAfterChange(created.article());
                }));
    }

    private void onEdit() {
        Product selected = table.getSelectionModel().getSelectedItem();
        if (!(selected instanceof Editable)) return;
        new ProductDialog(stage, selected).showAndWait().ifPresent(product ->
                network("Изменение товара", () -> api.update(selected.getArticle(), ProductDtoMapper.toDto(product)), updated -> {
                    setStatus("Изменён: " + updated.name());
                    refreshAfterChange(updated.article());
                }));
    }

    private void onDelete() {
        Product selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "Удалить «" + selected.getName() + "»?");
        confirm.initOwner(stage);
        if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        network("Удаление товара", () -> { api.delete(selected.getArticle()); return true; }, deleted -> {
            setStatus("Удалён: " + selected.getName());
            refreshAfterChange(null);
        });
    }

    /** После успешной записи перечитываем данные, а не изменяем локальное хранилище. */
    private void refreshAfterChange(Integer article) {
        network("Получение актуального каталога", () -> displayModels(api.findAll()), all -> {
            showProducts(all, article);
            setStatus("Каталог обновлён. Всего товаров: " + all.size());
            refreshOpenTree(article);
        });
    }

    private void onShowStats() {
        network("Статистика сервера", api::stats, stats -> {
            StringBuilder message = new StringBuilder(String.format(
                    "Статистика B-дерева:%nВсего узлов: %d%nЛистьев: %d%nВнутренних: %d%nВысота: %d%n"
                    + "Среднее ключей в узле: %.2f%nЗаполненность: %.1f%%%nПолных узлов: %d%nНеполных узлов: %d%nВсего элементов: %d%n",
                    stats.totalNodes(), stats.leafNodes(), stats.internalNodes(), stats.height(),
                    stats.avgKeysPerNode(), stats.fillFactor() * 100, stats.fullNodes(), stats.notFullNodes(), stats.totalKeys()));
            for (int i = 1; i < stats.keysHistogram().size(); i++) {
                message.append(String.format("%nУзлов с %d ключ(ами): %d", i, stats.keysHistogram().get(i)));
            }
            showInfo(message.toString());
        });
    }

    private void onGenerate() {
        TextInputDialog dialog = new TextInputDialog("100");
        dialog.initOwner(stage);
        dialog.setTitle("Генерация данных");
        dialog.setHeaderText("Сколько товаров сгенерировать?");
        dialog.showAndWait().ifPresent(input -> {
            Integer count = parseInt(input, "Количество");
            if (count == null) return;
            if (count > MAX_GENERATE) { showError("Ошибка", "Максимум " + MAX_GENERATE); return; }
            network("Генерация на сервере", () -> api.generate(count), result -> refreshAfterChange(null));
        });
    }

    private boolean confirmReplace(String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message + "\nТекущий каталог на сервере будет заменён.");
        alert.initOwner(stage);
        return alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    private void loadExample() {
        if (confirmReplace("Загрузить встроенный пример?")) network("Загрузка примера", api::loadExample, this::applyCsvResult);
    }

    private void loadFromFileChooser() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Выберите CSV-файл");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV-файлы", "*.csv"));
        File file = fc.showOpenDialog(stage);
        if (file != null && confirmReplace("Загрузить " + file.getName() + "?")) {
            network("Передача CSV на сервер", () -> api.loadCsv(file.toPath()), this::applyCsvResult);
        }
    }

    private void applyCsvResult(CsvResultDto result) {
        if (!result.errors().isEmpty()) showErrorsDialog("Загружено с ошибками", "Загружено: " + result.imported(), result.errors());
        refreshAfterChange(null);
    }

    private void saveToFileChooser() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Сохранить в CSV");
        fc.setInitialFileName("products_export.csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV-файлы", "*.csv"));
        File file = fc.showSaveDialog(stage);
        if (file == null) return;
        network("Получение данных и сохранение CSV", () -> {
            List<Product> snapshot = displayModels(api.findAll());
            csvLoader.save(snapshot, file.toPath());
            return snapshot.size();
        }, count -> setStatus("CSV сохранён, товаров: " + count));
    }

    private record VersionChoice(int version, String label) {
        @Override public String toString() { return label; }
    }

    private void onExport() {
        List<VersionChoice> choices = new ArrayList<>();
        for (int v = CatalogData.CURRENT_VERSION; v >= CatalogData.MIN_SUPPORTED_VERSION; v--) {
            choices.add(new VersionChoice(v, SchemaVersions.describe(v)));
        }
        ChoiceDialog<VersionChoice> dialog = new ChoiceDialog<>(choices.getFirst(), choices);
        dialog.initOwner(stage);
        dialog.setTitle("Версия формата");
        dialog.setHeaderText("Выберите версию экспортируемого каталога");
        var selected = dialog.showAndWait();
        if (selected.isEmpty()) return;
        int version = selected.get().version();
        if (version < CatalogData.CURRENT_VERSION) {
            Alert warning = new Alert(Alert.AlertType.WARNING,
                    "При экспорте в старую версию будут отброшены новые поля: "
                            + (version == 1 ? "рейтинг и заметка" : "заметка") + ". Продолжить?", ButtonType.OK, ButtonType.CANCEL);
            warning.initOwner(stage);
            if (warning.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle("Экспорт каталога");
        fc.setInitialFileName("catalog_v" + version);
        var json = new FileChooser.ExtensionFilter("JSON", "*.json");
        var bin = new FileChooser.ExtensionFilter("Бинарный формат", "*.bin");
        fc.getExtensionFilters().addAll(json, bin);
        fc.setSelectedExtensionFilter(json);
        File file = fc.showSaveDialog(stage);
        if (file == null) return;
        String name = file.getName().toLowerCase(java.util.Locale.ROOT);
        String format = name.endsWith(".bin") ? "bin" : name.endsWith(".json") ? "json" : fc.getSelectedExtensionFilter() == bin ? "bin" : "json";
        Path target = name.endsWith("." + format) ? file.toPath() : file.toPath().resolveSibling(file.getName() + "." + format);
        network("Экспорт с сервера", () -> {
            var result = api.exportCatalog(format, version);
            saveExport(target, result.content());
            return result.productCount();
        }, count -> setStatus("Экспортировано: " + count + " товаров в " + target.getFileName()));
    }

    /** Сначала записываем временный файл, чтобы не испортить предыдущий экспорт. */
    private void saveExport(Path target, byte[] content) throws java.io.IOException {
        Path absolute = target.toAbsolutePath();
        Path temp = Files.createTempFile(absolute.getParent(), "lab6-export-", ".tmp");
        try {
            Files.write(temp, content);
            try {
                Files.move(temp, absolute, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                Files.move(temp, absolute, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } finally { Files.deleteIfExists(temp); }
    }

    private void onImport() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Импорт каталога");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON / BIN", "*.json", "*.bin"));
        File file = fc.showOpenDialog(stage);
        if (file == null || !confirmReplace("Импортировать " + file.getName() + "? Старые версии будут мигрированы сервером.")) return;
        network("Импорт на сервер", () -> api.importCatalog(file.toPath()), result -> {
            showInfo("Импортировано: " + result.imported() + " товаров. Версия " + result.sourceVersion()
                    + " → " + result.currentVersion() + ". " + result.migration());
            refreshAfterChange(null);
        });
    }

    private void showFailure(Throwable ex) {
        if (ex instanceof ApiException error) {
            setStatus("Ошибка [" + error.code() + "]. Показанные данные могут быть неактуальны.");
            showError("Ошибка REST-клиента", error.getMessage());
        } else {
            setStatus("Операция завершилась ошибкой");
            showError("Ошибка", ex == null ? "Неизвестная ошибка" : String.valueOf(ex.getMessage()));
        }
    }

    /** Все сетевые операции — в фоновом потоке, UI остаётся отзывчивым. */
    private <T> void network(String title, Callable<T> operation, Consumer<T> success) {
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception {
                updateMessage(title + "…");
                return operation.call();
            }
        };
        runTask(task, title, false, success);
    }

    // ============================================================
    //                    ФОНОВЫЕ ЗАДАЧИ
    // ============================================================

    private <T> void runTask(Task<T> task, String title, boolean cancellable, Consumer<T> onSuccess) {
        ProgressBar progressBar = new ProgressBar();
        progressBar.progressProperty().bind(task.progressProperty());
        progressBar.setPrefWidth(350);

        Label messageLabel = new Label();
        messageLabel.textProperty().bind(task.messageProperty());

        VBox content = new VBox(10, messageLabel, progressBar);
        content.setPadding(new Insets(15));
        if (cancellable) {
            Button cancelBtn = new Button("Отмена");
            cancelBtn.setOnAction(e -> task.cancel());
            content.getChildren().add(cancelBtn);
        }

        Stage dialog = new Stage();
        dialog.initOwner(stage);
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle(title);
        dialog.setScene(new Scene(content, 420, 150));
        dialog.setOnCloseRequest(e -> {
            if (cancellable) {
                task.cancel();
            } else {
                e.consume();   // сохранение нельзя прервать закрытием окна
            }
        });

        task.setOnSucceeded(e -> {
            dialog.close();
            T value = task.getValue();
            if (value != null) {
                try { onSuccess.accept(value); } catch (RuntimeException ex) { showFailure(ex); }
            }
        });

        task.setOnFailed(e -> {
            dialog.close();
            showFailure(task.getException());
        });

        task.setOnCancelled(e -> {
            dialog.close();
            setStatus("Операция отменена, данные не изменены");
        });

        Thread thread = new Thread(task);
        thread.setDaemon(true);
        dialog.show();
        thread.start();
    }

    // ============================================================
    //                        ДИАЛОГИ
    // ============================================================

    private void showInfo(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.initOwner(stage);
        alert.setTitle("Информация");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(stage);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    /** Предупреждение с раскрывающимся прокручиваемым списком сообщений (первые MAX_SHOWN_ERRORS). */
    private void showErrorsDialog(String title, String header, List<String> lines) {
        StringBuilder text = new StringBuilder();
        int shown = Math.min(lines.size(), MAX_SHOWN_ERRORS);
        for (int i = 0; i < shown; i++) {
            text.append(lines.get(i)).append('\n');
        }
        if (lines.size() > shown) {
            text.append("… и ещё ").append(lines.size() - shown);
        }

        TextArea area = new TextArea(text.toString());
        area.setEditable(false);
        area.setPrefRowCount(12);
        area.setPrefColumnCount(60);

        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.initOwner(stage);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.getDialogPane().setExpandableContent(area);
        alert.getDialogPane().setExpanded(true);
        alert.showAndWait();
    }
}
