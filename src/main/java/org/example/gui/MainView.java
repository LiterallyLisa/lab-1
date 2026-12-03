package org.example.gui;

import javafx.application.Platform;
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
import org.example.service.ProductService;
import org.example.async.BuildResult;
import org.example.async.ExportTask;
import org.example.async.GenerateTask;
import org.example.async.ImportTask;
import org.example.async.LoadTask;
import org.example.async.ReadCatalogTask;
import org.example.io.CsvLoader;
import org.example.migration.LossReport;
import org.example.migration.Migrations;
import org.example.model.DiscontinuedProduct;
import org.example.model.Editable;
import org.example.model.Product;
import org.example.model.WarrantyProduct;
import org.example.serialization.CatalogData;
import org.example.serialization.ProductMapper;
import org.example.serialization.SchemaVersions;
import org.example.serialization.SerializationException;
import org.example.serialization.Serializer;
import org.example.serialization.Serializers;
import org.example.structure.BTreeNode;
import org.example.structure.BTreeStore;
import org.example.structure.DataGenerator;
import org.example.structure.TreeStats;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;


public class MainView {

    private static final int MAX_SHOWN_ERRORS = 200;

    private static final int MAX_GENERATE = 500_000;

    private final Stage stage;
    private final ProductService productService;
    private final AutoCloseable changeSubscription;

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

    public MainView(Stage stage, ProductService productService) {
        this.stage = stage;
        this.productService = productService;
        this.changeSubscription = productService.addChangeListener(event -> {
            Runnable refresh = () -> {
                refreshTable(null);
                if (treeWindow != null && treeWindow.isShowing()) {
                    treeWindow.update(productService.snapshotTree(), Set.of());
                }
                setStatus("Каталог обновлён: " + event.total() + " товаров");
            };
            if (Platform.isFxApplicationThread()) {
                refresh.run();
            } else {
                Platform.runLater(refresh);
            }
        });
        buildUI();
        refreshTable(null);
        stage.setOnHidden(event -> closeChangeSubscription());
    }

    private void closeChangeSubscription() {
        try {
            changeSubscription.close();
        } catch (Exception ex) {
            System.getLogger(MainView.class.getName()).log(System.Logger.Level.WARNING,
                    "Не удалось снять подписку на изменения каталога", ex);
        }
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
        showAllBtn.setOnAction(e -> {
            refreshTable(null);
            setStatus("Показаны все товары: " + productService.size());
        });
        Button refreshBtn = new Button("Обновить");
        refreshBtn.setOnAction(e -> {
            refreshTable(null);
            setStatus("Обновлено. Всего товаров: " + productService.size());
        });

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

        loadExampleBtn.setOnAction(e -> loadFromResource("/products.csv"));
        loadBtn.setOnAction(e -> loadFromFileChooser());
        saveBtn.setOnAction(e -> saveToFileChooser());
        exportBtn.setOnAction(e -> onExport());
        importBtn.setOnAction(e -> onImport());
        addBtn.setOnAction(e -> onAdd());
        editBtn.setOnAction(e -> onEdit());
        deleteBtn.setOnAction(e -> onDelete());
        statsBtn.setOnAction(e -> onShowStats());
        showTreeBtn.setOnAction(e -> showTreeWindow(productService.snapshotTree(), Set.of()));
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
        stage.setTitle("Каталог магазина (B-дерево)");
        stage.setScene(scene);

        updateButtonsState();
    }

    public void show() {
        stage.show();
    }

    // ============================================================
    //                  ТАБЛИЦА, СТАТУС, ВИЗУАЛИЗАЦИЯ
    // ============================================================

    /**
     * Перезаполняет таблицу товарами из общего сервиса (в порядке возрастания артикула).
     * @param toSelect товар, который нужно выделить и показать (может быть null)
     */
    private void refreshTable(Product toSelect) {
        List<Product> all = productService.findAll();
        products.setAll(all);
        if (toSelect != null) {
            Product current = all.stream()
                    .filter(p -> p.getArticle() == toSelect.getArticle())
                    .findFirst().orElse(null);
            if (current != null) {
                table.getSelectionModel().select(current);
                table.scrollTo(current);
            }
        }
    }

    private void setStatus(String text) {
        statusLabel.setText(text);
    }

    private void updateButtonsState() {
        Product selected = table.getSelectionModel().getSelectedItem();
        boolean isEditable = selected instanceof Editable;
        editBtn.setDisable(!isEditable);
        deleteBtn.setDisable(selected == null);
    }

    /** Открывает окно визуализации (или выводит его вперёд) и рисует дерево. */
    private void showTreeWindow(BTreeStore<Integer, Product> snapshot, Set<BTreeNode<?, ?>> highlighted) {
        if (treeWindow == null) {
            treeWindow = new TreeViewWindow(stage);
        }
        treeWindow.show(snapshot, highlighted);
    }

    /** Перерисовывает окно визуализации снимком общего хранилища. */
    private void updateTreeView(BTreeStore<Integer, Product> snapshot, Set<BTreeNode<?, ?>> highlighted) {
        if (treeWindow != null && treeWindow.isShowing()) {
            treeWindow.update(snapshot, highlighted);
        }
    }

    // ============================================================
    //                           ПОИСК
    // ============================================================

    private void onFind() {
        Integer key = parseInt(findField.getText(), "Артикул");
        if (key == null) return;

        ProductService.TreeSearchResult search = productService.findWithPath(key);
        Product found = search.product();
        Set<BTreeNode<?, ?>> visited = new java.util.HashSet<>(search.visited());

        if (found != null) {
            refreshTable(found);
            setStatus("Найден: " + found.getName() + " (артикул " + key + "). Просмотрено узлов: " + visited.size());
        } else {
            table.getSelectionModel().clearSelection();
            setStatus("Артикул " + key + " не найден. Просмотрено узлов: " + visited.size());
        }
        showTreeWindow(search.tree(), visited);   // подсветка пути поиска на согласованном снимке
    }

    // ============================================================
    //                   ДИАПАЗОННЫЙ СКАН
    // ============================================================

    private void onRange() {
        Integer from = parseInt(rangeFromField.getText(), "от");
        if (from == null) return;
        Integer to = parseInt(rangeToField.getText(), "до");
        if (to == null) return;
        if (from > to) {
            showError("Диапазон", "Начало диапазона больше конца.");
            return;
        }

        List<Product> found = new ArrayList<>();
        long start = System.nanoTime();
        found.addAll(productService.findInRange(from, to));
        long micros = (System.nanoTime() - start) / 1_000;

        products.setAll(found);
        setStatus("Диапазон [" + from + "; " + to + "]: найдено " + found.size()
                + ", время " + micros + " мкс. «Показать все» возвращает полный список.");
    }

    /** Разбирает целое число из поля ввода; при ошибке показывает сообщение и возвращает null. */
    private Integer parseInt(String text, String fieldName) {
        try {
            return Integer.valueOf(text.trim());
        } catch (NumberFormatException e) {
            showError("Ошибка ввода", "Поле «" + fieldName + "»: ожидается целое число.");
            return null;
        }
    }

    // ============================================================
    //                        ДОБАВЛЕНИЕ
    // ============================================================

    private void onAdd() {
        ProductDialog dialog = new ProductDialog(stage, null);
        Optional<Product> result = dialog.showAndWait();
        if (result.isEmpty()) return;

        Product product = result.get();
        try {
            productService.add(product);
        } catch (org.example.exception.DuplicateProductException duplicate) {
            showError("Дубликат артикула", duplicate.getMessage());
            return;
        }
        refreshTable(product);
        ProductService.TreeSearchResult path = productService.findWithPath(product.getArticle());
        updateTreeView(path.tree(), new java.util.HashSet<>(path.visited()));
        setStatus("Добавлен: " + product.getName() + ". Всего: " + productService.size());
    }

    // ============================================================
    //                       РЕДАКТИРОВАНИЕ
    // ============================================================

    private void onEdit() {
        Product selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        if (!(selected instanceof Editable)) {
            showError("Нельзя редактировать",
                    "Товар «" + selected.getName() + "» доступен только для чтения.");
            return;
        }

        ProductDialog dialog = new ProductDialog(stage, selected);
        Optional<Product> result = dialog.showAndWait();
        if (result.isEmpty()) return;

        Product updated = result.get();
        int oldKey = selected.getArticle();

        try {
            productService.update(oldKey, updated);
        } catch (org.example.exception.DuplicateProductException | org.example.exception.NotEditableProductException ex) {
            showError("Не удалось изменить товар", ex.getMessage());
            return;
        } catch (org.example.exception.ProductNotFoundException ex) {
            showError("Товар не найден", ex.getMessage());
            refreshTable(null);
            return;
        }

        refreshTable(updated);
        ProductService.TreeSearchResult path = productService.findWithPath(updated.getArticle());
        updateTreeView(path.tree(), new java.util.HashSet<>(path.visited()));
        setStatus("Изменён: " + updated.getName());
    }

    // ============================================================
    //                         УДАЛЕНИЕ
    // ============================================================

    private void onDelete() {
        Product selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) return;

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.initOwner(stage);
        confirm.setTitle("Подтверждение удаления");
        confirm.setHeaderText("Удалить товар?");
        confirm.setContentText("Товар: " + selected.getName() +
                " (артикул " + selected.getArticle() + ")");

        Optional<ButtonType> answer = confirm.showAndWait();
        if (answer.isPresent() && answer.get() == ButtonType.OK) {
            try {
                productService.delete(selected.getArticle());
                refreshTable(null);
                updateTreeView(productService.snapshotTree(), Set.of());
                setStatus("Удалён: " + selected.getName() + ". Всего: " + productService.size());
            } catch (org.example.exception.ProductNotFoundException ex) {
                showError("Товар не найден", ex.getMessage());
                refreshTable(null);
            }
        }
    }

    // ============================================================
    //                       СТАТИСТИКА
    // ============================================================

    private void onShowStats() {
        TreeStats stats = productService.getStats();
        StringBuilder message = new StringBuilder(String.format(
                "Статистика B-дерева:%n" +
                        "  Всего узлов: %d%n" +
                        "  Листьев: %d%n" +
                        "  Внутренних: %d%n" +
                        "  Высота: %d%n" +
                        "  Среднее ключей в узле: %.2f%n" +
                        "  Заполненность: %.1f%%%n" +
                        "  Полных узлов: %d%n" +
                        "  Неполных узлов: %d%n" +
                        "  Всего элементов: %d%n%n" +
                        "Распределение узлов по числу ключей:",
                stats.getTotalNodes(),
                stats.getLeafNodes(),
                stats.getInternalNodes(),
                stats.getHeight(),
                stats.getAvgKeysPerNode(),
                stats.getFillFactor() * 100,
                stats.getFullNodes(),
                stats.getNotFullNodes(),
                stats.getTotalKeys()));

        int[] histogram = stats.getKeysHistogram();
        for (int keys = 1; keys <= BTreeNode.MAX_KEYS; keys++) {
            message.append(String.format("%n  узлов с %d ключ(ами): %d", keys, histogram[keys]));
        }
        showInfo(message.toString());
    }

    // ============================================================
    //                       ГЕНЕРАЦИЯ ДАННЫХ
    // ============================================================

    private void onGenerate() {
        TextInputDialog dialog = new TextInputDialog("100");
        dialog.initOwner(stage);
        dialog.setTitle("Генерация данных");
        dialog.setHeaderText("Сколько товаров сгенерировать?");
        dialog.setContentText("Число:");

        Optional<String> input = dialog.showAndWait();
        if (input.isEmpty()) return;

        int count;
        try {
            count = Integer.parseInt(input.get().trim());
        } catch (NumberFormatException ex) {
            showError("Ошибка", "Неверный формат числа: " + input.get());
            return;
        }
        if (count <= 0) {
            showError("Ошибка", "Число должно быть положительным.");
            return;
        }
        if (count > MAX_GENERATE) {
            showError("Ошибка", "Максимум " + MAX_GENERATE + " товаров за раз.");
            return;
        }

        final int generated = count;
        GenerateTask task = new GenerateTask(productService.snapshotTree(), new DataGenerator(System.nanoTime()), generated);
        runTask(task, "Генерация данных", true, result -> {
            productService.replaceTree(result.getTree());
            refreshTable(null);
            setStatus("Сгенерировано: " + generated + " товаров за " + result.getElapsedMillis()
                    + " мс. Всего: " + productService.size());
        });
    }

    // ============================================================
    //                     ЗАГРУЗКА ИЗ CSV (с Task)
    // ============================================================

    private void loadFromResource(String resourcePath) {
        runTask(LoadTask.fromResource(resourcePath), "Загрузка примера", true,
                result -> applyLoadResult(result, "Встроенный пример"));
    }

    private void loadFromFileChooser() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Выберите CSV-файл");
        fc.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("CSV-файлы", "*.csv"));
        File file = fc.showOpenDialog(stage);
        if (file == null) return;

        runTask(LoadTask.fromFile(file.toPath()), "Загрузка файла: " + file.getName(), true,
                result -> applyLoadResult(result, file.getName()));
    }

    /** Подменяет дерево уже готовым (оно построено в фоне) и показывает итог. */
    private void applyLoadResult(BuildResult result, String source) {
        productService.replaceTree(result.getTree());
        refreshTable(null);

        String summary = source + ": загружено " + productService.size() + " товаров за "
                + result.getElapsedMillis() + " мс";
        if (result.getErrors().isEmpty()) {
            setStatus(summary);
        } else {
            setStatus(summary + ", пропущено: " + result.getSkippedCount());
            showErrorsDialog("Загружено с ошибками",
                    summary + "\nПропущено строк: " + result.getSkippedCount(),
                    result.getErrors());
        }
    }

    // ============================================================
    //                     СОХРАНЕНИЕ В CSV
    // ============================================================

    private void saveToFileChooser() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Сохранить в CSV");
        fc.setInitialFileName("products_export.csv");
        fc.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("CSV-файлы", "*.csv"));

        File file = fc.showSaveDialog(stage);
        if (file == null) return;

        // Снимок данных делаем в GUI-потоке, а запись на диск — в фоне
        List<Product> snapshot = productService.findAll();

        Task<Integer> task = new Task<>() {
            @Override
            protected Integer call() throws Exception {
                updateMessage("Сохранение: " + file.getName());
                updateProgress(-1, -1);
                csvLoader.save(snapshot, file.toPath());
                return snapshot.size();
            }
        };
        runTask(task, "Сохранение файла", false,
                saved -> setStatus("Файл сохранён: " + file.getName() + ", товаров: " + saved));
    }

    // ============================================================
    //              ЭКСПОРТ / ИМПОРТ (JSON и бинарный формат)
    // ============================================================

    private void onExport() {
        // Снимок делаем в GUI-потоке, запись на диск — в фоне
        List<Product> snapshot = productService.findAll();

        // 1. В какой версии формата сохранять (по умолчанию — текущая)
        Integer version = askExportVersion();
        if (version == null) return;

        // 2. Сохранение в более старую версию отбрасывает новые поля — предупреждаем заранее
        if (version < CatalogData.CURRENT_VERSION) {
            LossReport report = Migrations.lossReport(ProductMapper.toCatalog(snapshot), version);
            if (!confirmDowngrade(version, report)) {
                setStatus("Экспорт отменён, файл не создан");
                return;
            }
        }

        // 3. Куда сохранять
        FileChooser fc = new FileChooser();
        fc.setTitle("Экспорт каталога (версия " + version + ")");
        fc.setInitialFileName("catalog_v" + version);
        for (Serializer<CatalogData> s : Serializers.all()) {
            fc.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter(s.description(), "*." + s.extension()));
        }
        File file = fc.showSaveDialog(stage);
        if (file == null) return;

        // Формат: по расширению, которое ввёл пользователь, иначе по выбранному фильтру
        Serializer<CatalogData> serializer = Serializers.byFileName(file.getName());
        Path target = file.toPath();
        if (serializer == null) {
            FileChooser.ExtensionFilter filter = fc.getSelectedExtensionFilter();
            String ext = filter == null ? "json" : filter.getExtensions().get(0).substring(2);
            serializer = Serializers.byExtension(ext);
            target = target.resolveSibling(file.getName() + "." + serializer.extension());
        }

        Path finalTarget = target;
        int exportedVersion = version;
        runTask(new ExportTask(snapshot, serializer, target, exportedVersion),
                "Экспорт: " + target.getFileName(), false,
                saved -> setStatus("Экспортировано в " + finalTarget.getFileName()
                        + " (версия формата " + exportedVersion + "): " + saved + " товаров"));
    }

    /** Вариант в списке выбора версии: показывает описание версии, хранит её номер. */
    private record VersionChoice(int version, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    /** Диалог выбора версии формата для экспорта; null, если пользователь отказался. */
    private Integer askExportVersion() {
        List<VersionChoice> choices = new ArrayList<>();
        for (int v = CatalogData.CURRENT_VERSION; v >= CatalogData.MIN_SUPPORTED_VERSION; v--) {
            String label = SchemaVersions.describe(v) + (v == CatalogData.CURRENT_VERSION ? " (текущая)" : "");
            choices.add(new VersionChoice(v, label));
        }
        ChoiceDialog<VersionChoice> dialog = new ChoiceDialog<>(choices.get(0), choices);
        dialog.initOwner(stage);
        dialog.setTitle("Версия формата");
        dialog.setHeaderText("В какой версии формата сохранить файл?");
        dialog.setContentText("Версия:");
        return dialog.showAndWait().map(VersionChoice::version).orElse(null);
    }

    /** Предупреждение о потере данных при сохранении в старую версию. true — пользователь согласен. */
    private boolean confirmDowngrade(int targetVersion, LossReport report) {
        StringBuilder text = new StringBuilder("Файл будет сохранён в версии " + targetVersion
                + ". Эта версия не хранит поля, добавленные позже, поэтому они будут потеряны:\n\n");
        for (LossReport.FieldLoss loss : report.lostFields()) {
            text.append("  • ").append(loss.fieldTitle())
                    .append(" (появилось в v").append(loss.addedInVersion()).append("): ");
            if (loss.recordsWithData() == 0) {
                text.append("значения не заданы, ничего не теряется");
            } else {
                text.append("значение задано у ").append(loss.recordsWithData())
                        .append(" из ").append(loss.totalRecords()).append(" товаров");
            }
            text.append('\n');
        }
        text.append("\nСтарые версии приложения откроют такой файл, но этих данных в нём уже не будет. Продолжить?");

        Alert alert = new Alert(Alert.AlertType.WARNING, text.toString(), ButtonType.OK, ButtonType.CANCEL);
        alert.initOwner(stage);
        alert.setTitle("Потеря данных при сохранении");
        alert.setHeaderText("Сохранение в более старую версию формата");
        alert.getDialogPane().setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);   // длинный текст не обрезается
        Optional<ButtonType> answer = alert.showAndWait();
        return answer.isPresent() && answer.get() == ButtonType.OK;
    }

    private void onImport() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Импорт каталога");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Все поддерживаемые форматы", "*.json", "*.bin"));
        for (Serializer<CatalogData> s : Serializers.all()) {
            fc.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter(s.description(), "*." + s.extension()));
        }
        File file = fc.showOpenDialog(stage);
        if (file == null) return;

        Serializer<CatalogData> serializer = Serializers.byFileName(file.getName());
        if (serializer == null) {
            showError("Неизвестный формат",
                    "Не удалось определить формат по имени файла «" + file.getName()
                            + "». Поддерживаются файлы .json и .bin.");
            return;
        }
        // Стадия 1: прочитать и проверить файл (данные остаются в версии файла)
        String fileName = file.getName();
        runTask(new ReadCatalogTask(file.toPath(), serializer), "Чтение: " + fileName, false,
                data -> onFileRead(data, fileName));
    }

    private void onFileRead(CatalogData data, String fileName) {
        if (data.needsMigration() && !confirmMigration(data.schemaVersion(), fileName)) {
            setStatus("Импорт отменён: файл версии " + data.schemaVersion() + " не мигрирован, данные не изменены");
            return;
        }
        // После успеха: дерево подменяется, таблица и окно визуализации обновляются (applyLoadResult)
        runTask(new ImportTask(data), "Импорт: " + fileName, true,
                result -> applyLoadResult(result, fileName));
    }

    private boolean confirmMigration(int fileVersion, String fileName) {
        StringBuilder text = new StringBuilder("Файл «" + fileName + "» создан в старой версии формата.\n\n"
                + "Цепочка миграции: " + Migrations.describePath(fileVersion, CatalogData.CURRENT_VERSION)
                + "\nЧто будет добавлено:\n");
        for (int v = fileVersion + 1; v <= CatalogData.CURRENT_VERSION; v++) {
            text.append("  • ").append(SchemaVersions.describe(v)).append('\n');
        }
        text.append("\nИсходный файл не изменяется. Если отказаться, импорт будет отменён.");

        ButtonType migrate = new ButtonType("Мигрировать", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Отмена", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, text.toString(), migrate, cancel);
        alert.initOwner(stage);
        alert.setTitle("Файл старой версии");
        alert.setHeaderText("Файл версии " + fileVersion + ". Мигрировать до " + CatalogData.CURRENT_VERSION + "?");
        alert.getDialogPane().setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);   // длинный текст не обрезается
        Optional<ButtonType> answer = alert.showAndWait();
        return answer.isPresent() && answer.get() == migrate;
    }

    /** Ошибки формата показываем с понятным заголовком по коду, остальные — как раньше. */
    private void showFailure(Throwable ex) {
        if (ex instanceof SerializationException se) {
            String title = switch (se.getErrorCode()) {
                case IO_ERROR -> "Ошибка файла";
                case EMPTY_FILE -> "Пустой файл";
                case BAD_FORMAT -> "Неверный формат файла";
                case CORRUPTED_FILE -> "Файл повреждён";
                case UNSUPPORTED_VERSION -> "Неподдерживаемая версия файла";
                case VERSION_TOO_NEW -> "Файл из более новой версии приложения";
                case BAD_FIELD -> "Недопустимые данные в файле";
                case MIGRATION_FAILED -> "Ошибка миграции";
            };
            showError(title, se.getMessage());
            setStatus("Ошибка [" + se.getErrorCode() + "]: данные не изменены");
            return;
        }
        showError("Ошибка", ex == null ? "Неизвестная ошибка"
                : (ex.getMessage() != null ? ex.getMessage() : ex.toString()));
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
                onSuccess.accept(value);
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
        thread.start();

        dialog.show();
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
