package lift;

import javafx.application.*;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import java.nio.file.*;
import java.util.*;

public final class LiftApp extends Application {
    private final TextField floors = field("12"), lifts = field("3"), limits = field("320, 400, 500");
    private final TextField count = field("40"), seed = field("42"), min = field("1"), max = field("4");
    private final TextField from = field("1"), to = field("8"), kg = field("75");
    private final ComboBox<Dispatcher> algorithm = new ComboBox<>();
    private final ComboBox<String> speed = new ComboBox<>();
    private final Button start = new Button("Запустить"), pause = new Button("Пауза");
    private final Button finish = new Button("Завершить"), send = new Button("Вызвать лифт");
    private final Button compare = new Button("Сравнить алгоритмы"), report = new Button("Отчёт");
    private final Label status = label("Готово к запуску", "status");
    private final Label time = value(), pending = value(), riding = value(), done = value(), mean = value();
    private final Building building = new Building();
    private final ScrollPane viewport = new ScrollPane(building);
    private final TextArea events = new TextArea();
    private VBox settings, manual;
    private Stage stage;
    private volatile int millis = 250;
    private final Object gate = new Object();
    private volatile boolean paused;
    private Simulation active;
    private Report result;
    private Path saved;

    private static TextField field(String text) {
        TextField f = new TextField(text);
        f.setPrefColumnCount(4);
        f.setMinWidth(45);
        f.setMaxWidth(Double.MAX_VALUE);
        return f;
    }

    private static Label label(String text, String style) {
        Label l = new Label(text);
        l.getStyleClass().add(style);
        return l;
    }

    private static Label value() { return label("0", "value"); }

    private static HBox row(Node... nodes) {
        HBox h = new HBox(10, nodes);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    private static Region spring() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private static VBox item(String name, Node field) {
        VBox box = new VBox(4, label(name, "caption"), field);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setPrefWidth(80);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private static VBox stat(String name, Label value) {
        VBox box = item(name, value);
        box.getStyleClass().add("stat");
        return box;
    }

    @Override public void start(Stage window) {
        stage = window;
        algorithm.getItems().addAll(Dispatcher.values());
        algorithm.setValue(Dispatcher.ETA);
        algorithm.setMaxWidth(Double.MAX_VALUE);
        speed.getItems().addAll("1×", "2×", "4×", "8×", "16×");
        speed.getSelectionModel().select(2);
        speed.setOnAction(e -> millis = 1000 / (1 << speed.getSelectionModel().getSelectedIndex()));
        start.getStyleClass().add("primary");
        send.getStyleClass().add("secondary");
        compare.setMaxWidth(Double.MAX_VALUE);
        send.setMaxWidth(Double.MAX_VALUE);
        settings = new VBox(10, label("Параметры здания", "heading"),
                row(item("Этажи", floors), item("Лифты", lifts)),
                item("Лимиты по кабинам, кг", limits),
                new Separator(), label("Поток вызовов", "heading"),
                row(item("Вызовы", count), item("Seed", seed)),
                row(item("Мин., с", min), item("Макс., с", max)),
                item("Диспетчер", algorithm), compare);
        limits.setTooltip(new Tooltip("Один лимит для всех или по значению на каждый лифт через запятую."));
        seed.setTooltip(new Tooltip("При одинаковом числе генератор повторяет последовательность вызовов."));
        count.setTooltip(new Tooltip("0 — только ручные вызовы. Для остановки нажмите «Завершить»."));
        manual = new VBox(10, label("Ручной вызов", "heading"),
                row(item("Откуда", from), item("Куда", to), item("Вес, кг", kg)), send);
        VBox sidebar = new VBox(15, settings, new Separator(), manual);
        sidebar.getStyleClass().add("card");
        sidebar.setPrefWidth(282);
        sidebar.setMinWidth(265);
        HBox header = row(label("Лифты", "title"), status, spring(), label("Скорость", "caption"),
                speed, report, pause, finish, start);
        HBox stats = row(stat("Время", time), stat("Ожидают", pending), stat("В кабинах", riding),
                stat("Доставлено", done), stat("Ожидание, с", mean));
        viewport.setFitToWidth(true);
        viewport.setFitToHeight(true);
        viewport.setMinHeight(160);
        viewport.setPrefHeight(465);
        viewport.getStyleClass().add("building");
        viewport.setPannable(true);
        VBox.setVgrow(viewport, Priority.ALWAYS);
        events.setEditable(false);
        events.setFocusTraversable(false);
        events.setPrefHeight(90);
        events.setMinHeight(60);
        events.getStyleClass().add("log");
        HBox legend = row(label("Журнал событий", "heading"), spring(),
                label("●  Кабина", "blue"), label("●  Двери открыты", "green"));
        VBox right = new VBox(10, stats, viewport, legend, events);
        HBox.setHgrow(right, Priority.ALWAYS);
        HBox main = row(sidebar, right);
        main.setAlignment(Pos.TOP_LEFT);
        main.setSpacing(16);
        VBox.setVgrow(main, Priority.ALWAYS);
        VBox root = new VBox(16, header, main);
        root.setPadding(new Insets(18));
        Scene scene = new Scene(root, 1120, 770);
        scene.getStylesheets().add(getClass().getResource("/style.css").toExternalForm());
        window.setScene(scene);
        window.setTitle("Лифты   /   Многопоточная симуляция");
        window.setMinWidth(970);
        window.setMinHeight(725);
        start.setOnAction(e -> safely(this::begin));
        send.setOnAction(e -> safely(() -> {
            active.call(number(from), number(to), number(kg));
            status.setText("Вызов принят");
        }));
        pause.setOnAction(e -> setPaused(!paused));
        finish.setTooltip(new Tooltip("Прекратить генерацию и доставить всех принятых пассажиров."));
        finish.setOnAction(e -> {
            active.finish();
            setPaused(false);
            manual.setDisable(true);
            finish.setDisable(true);
            pause.setDisable(true);
            status.setText("Доставка оставшихся");
        });
        compare.setOnAction(e -> safely(() -> compare(config())));
        report.setOnAction(e -> showReport());
        controls(false);
        show(new Building.Frame(new Simulation(Config.demo(), Dispatcher.ETA)), 0);
        events.setText("Задайте параметры и нажмите «Запустить». Для ручного режима задайте 0 вызовов.");
        window.show();
        viewport.setVvalue(1);
    }

    private void controls(boolean running) {
        settings.setDisable(running);
        start.setDisable(running);
        manual.setDisable(!running);
        pause.setDisable(!running);
        finish.setDisable(!running);
        report.setDisable(result == null || running);
    }

    private static int number(TextField field) { return Integer.parseInt(field.getText().trim()); }

    private Config config() {
        int n = number(lifts);
        if (n < 1 || n > 12) throw new IllegalArgumentException("Число лифтов от 1 до 12.");
        String[] parts = limits.getText().trim().split("[,;\\s]+");
        if (parts.length != 1 && parts.length != n)
            throw new IllegalArgumentException("Укажите общий лимит или " + n + " значений через запятую.");
        int[] loads = new int[n];
        for (int i = 0; i < n; i++) loads[i] = Integer.parseInt(parts[parts.length == 1 ? 0 : i]);
        return new Config(number(floors), loads, number(count), number(min), number(max),
                Long.parseLong(seed.getText().trim()));
    }

    private void safely(Runnable action) {
        try { action.run(); }
        catch (NumberFormatException e) { error("Заполните все числовые поля целыми числами."); }
        catch (RuntimeException e) { error(e.getMessage()); }
    }

    private void error(String text) {
        Alert a = new Alert(Alert.AlertType.WARNING, text, ButtonType.OK);
        a.initOwner(stage);
        a.setHeaderText("Проверьте параметры");
        a.showAndWait();
    }

    private void setPaused(boolean value) {
        synchronized (gate) {
            paused = value;
            gate.notifyAll();
        }
        status.setText(value ? "Пауза" : "Идёт симуляция");
        pause.setText(value ? "Продолжить" : "Пауза");
    }

    private void show(Building.Frame f, int delay) {
        building.update(f, delay);
        time.setText(String.format("%02d:%02d", f.time / 60, f.time % 60));
        pending.setText("" + f.waiting);
        riding.setText("" + f.riding);
        done.setText("" + f.done);
        mean.setText(String.format(Locale.forLanguageTag("ru"), "%.1f", f.mean));
        if (!events.getText().equals(f.log)) {
            events.setText(f.log);
            events.setScrollTop(0);
        }
    }

    private void begin() {
        final Simulation model = new Simulation(config(), algorithm.getValue());
        active = model;
        result = null;
        controls(true);
        setPaused(false);
        show(new Building.Frame(model), 0);
        viewport.setVvalue(1);
        background(() -> {
            Report r = model.run((s, last) -> {
                Building.Frame frame = new Building.Frame(s);
                int delay = millis;
                Platform.runLater(() -> show(frame, delay));
                if (!last) {
                    Thread.sleep(delay);
                    synchronized (gate) {
                        while (paused) gate.wait();
                    }
                }
            });
            Path dir = Main.folder();
            String warning = null;
            try { r.save(dir); }
            catch (Exception ex) { warning = ex.getMessage(); }
            final String writeError = warning;
            Platform.runLater(() -> {
                result = r;
                saved = writeError == null ? dir : null;
                controls(false);
                setPaused(false);
                status.setText("Завершено");
                if (writeError != null) error("Ошибка записи отчёта. " + writeError);
                showReport();
            });
        });
    }

    private interface Job { void run() throws Exception; }

    private void background(Job job) {
        Thread t = new Thread(() -> {
            try { job.run(); }
            catch (Exception e) {
                Platform.runLater(() -> {
                    controls(false);
                    status.setText("Ошибка");
                    error(e.toString());
                });
            }
        }, "Dispatcher");
        t.setDaemon(true);
        t.start();
    }

    private void compare(Config config) {
        if (config.count == 0) throw new IllegalArgumentException("Укажите ненулевое число вызовов.");
        settings.setDisable(true);
        start.setDisable(true);
        status.setText("Сравнение…");
        background(() -> {
            List<Report> results = Report.compare(config);
            Path dir = Main.folder();
            for (Report r : results) r.save(dir.resolve(r.strategy.name()));
            String text = Report.comparison(results);
            Files.write(dir.resolve("comparison.txt"), text.getBytes("UTF-8"));
            Platform.runLater(() -> {
                controls(false);
                status.setText("Сравнение готово");
                VBox chart = new VBox(8);
                double maxWait = results.stream().mapToDouble(r -> r.meanWait).max().orElse(0);
                for (Report r : results) {
                    ProgressBar bar = new ProgressBar(r.meanWait / Math.max(.001, maxWait));
                    bar.setPrefWidth(330);
                    Label name = new Label(r.strategy.toString());
                    name.setMinWidth(170);
                    chart.getChildren().add(row(name, bar, new Label(String.format("%.2f с", r.meanWait))));
                }
                dialog("Среднее ожидание   ·   " + config.count + " вызовов   ·   Seed " + config.seed,
                        chart, text, dir);
            });
        });
    }

    private void showReport() { dialog("Итоговый отчёт", null, result.summary, saved); }

    private void dialog(String title, Node chart, String text, Path dir) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle(title);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        TextArea info = new TextArea(text);
        info.setStyle("-fx-font-family: 'Consolas'; -fx-font-size: 14px;");
        info.setEditable(false);
        info.setPrefColumnCount(70);
        info.setPrefRowCount(chart == null ? 19 : 6);
        VBox content = new VBox(12);
        if (chart != null) content.getChildren().add(chart);
        content.getChildren().add(info);
        if (dir != null) {
            TextField path = field(dir.toString());
            path.setEditable(false);
            content.getChildren().addAll(new Label("Папка с отчётами TXT и CSV"), path);
        }
        dialog.getDialogPane().setContent(content);
        dialog.showAndWait();
    }
}
