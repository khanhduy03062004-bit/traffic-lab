package trafficlab.ui;

import java.net.BindException;
import java.net.SocketException;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import trafficlab.core.ReceiverStats;
import trafficlab.core.ReceiverStats.Rate;
import trafficlab.core.ReceiverStats.Snapshot;
import trafficlab.core.ReportFormatter;
import trafficlab.core.TrafficReceiver;
import trafficlab.core.Validation;

/** Окно клиента: принимает трафик и показывает приём, потери, задержку и скорость приёма. */
final class ReceiverView {

    /** Журнал окна клиента. */
    private static final Logger LOG = LogManager.getLogger(ReceiverView.class);
    /** Адрес приёма: все сетевые интерфейсы компьютера. */
    private static final String BIND_ADDRESS = "0.0.0.0";
    /** Пауза без пакетов, после которой сеанс считается завершённым, мс. */
    private static final long IDLE_TIMEOUT_MS = 2_000;
    /** Период обновления показателей. */
    private static final Duration REFRESH_PERIOD = Duration.millis(250);

    /**
     * Показания приёма в момент обновления окна.
     *
     * @param snapshot состояние приёма
     * @param rate     текущая скорость приёма
     * @param rejected число отброшенных посторонних датаграмм
     */
    private record Reading(Snapshot snapshot, Rate rate, long rejected) {
    }

    /** Показатели, которые отображает окно, и способ получить каждый из показаний. */
    private enum Metric {

        /** Принятые пакеты. */
        RECEIVED("Принято пакетов:", reading -> ReportFormatter.received(reading.snapshot())),
        /** Потерянные пакеты. */
        LOST("Потеряно:", reading -> ReportFormatter.lost(reading.snapshot())),
        /** Пакеты вне порядка и дубликаты. */
        ORDER("Вне порядка / дубликаты:", reading -> ReportFormatter.orderAndDuplicates(reading.snapshot())),
        /** Задержка доставки. */
        LATENCY("Задержка мин / ср / макс:", reading -> ReportFormatter.latency(reading.snapshot())),
        /** Джиттер задержки. */
        JITTER("Джиттер задержки:", reading -> ReportFormatter.jitter(reading.snapshot())),
        /** Скорость за последний период обновления. */
        CURRENT_RATE("Текущая скорость:",
                reading -> ReportFormatter.rate(reading.rate().mbps(), reading.rate().pps())),
        /** Средняя скорость за сеанс. */
        AVERAGE_RATE("Средняя скорость:", reading -> ReportFormatter.rate(
                reading.snapshot().avgRateMbps(), reading.snapshot().avgRatePps())),
        /** Длительность сеанса. */
        DURATION("Длительность сеанса:", reading -> ReportFormatter.duration(reading.snapshot())),
        /** Отброшенные посторонние датаграммы. */
        REJECTED("Посторонние датаграммы:", reading -> String.valueOf(reading.rejected()));

        /** Подпись показателя в окне. */
        private final String caption;
        /** Способ получить текст показателя. */
        private final Function<Reading, String> formatter;

        /**
         * Создаёт показатель.
         *
         * @param caption   подпись в окне
         * @param formatter способ получить текст показателя из показаний
         */
        Metric(String caption, Function<Reading, String> formatter) {
            this.caption = caption;
            this.formatter = formatter;
        }
    }

    /** Поле UDP-порта приёма. */
    private final TextField portField = UiKit.textField("5000", 8);
    /** Кнопка запуска приёма. */
    private final Button startButton = new Button("Начать приём");
    /** Кнопка остановки приёма. */
    private final Button stopButton = new Button("Остановить");
    /** Строка состояния (ошибки — красным). */
    private final Label statusLabel = new Label("Приём не запущен");
    /** Метки значений показателей. */
    private final Map<Metric, Label> values = new EnumMap<>(Metric.class);
    /** Доля принятых пакетов сеанса. */
    private final ProgressBar receivedBar = new ProgressBar(0);
    /** График скорости приёма. */
    private final RateChart chart = new RateChart();
    /** Журнал событий окна. */
    private final LogPane log = new LogPane(LOG, 4);
    /** Таймер периодического обновления показателей. */
    private final Timeline refresher = new Timeline(new KeyFrame(REFRESH_PERIOD, event -> refresh()));
    /** Приёмник; {@code null}, если приём не идёт. */
    private TrafficReceiver receiver;
    /** Статистика текущего приёма. */
    private ReceiverStats stats;
    /** Состояние на предыдущем обновлении — для расчёта текущей скорости. */
    private Snapshot previous;
    /** Момент запуска приёма, нс — начало оси времени графика. */
    private long startNanos;
    /** Идентификатор сеанса, начало которого уже записано в журнал. */
    private long sessionRunId;
    /** Записан ли в журнал итог текущего сеанса. */
    private boolean sessionReported;

    /** Создаёт окно и связывает элементы управления с действиями. */
    private ReceiverView() {
        Arrays.stream(Metric.values()).forEach(metric -> values.put(metric, UiKit.valueLabel()));
        startButton.setDefaultButton(true);
        startButton.setOnAction(event -> start());
        stopButton.setOnAction(event -> stop());
        stopButton.setDisable(true);
        receivedBar.setMaxWidth(Double.MAX_VALUE);
        statusLabel.setWrapText(true);
        UiKit.markNormal(statusLabel);
        refresher.setCycleCount(Animation.INDEFINITE);
    }

    /**
     * Показывает окно клиента.
     *
     * @param stage окно JavaFX, в котором разместить клиента
     */
    static void open(Stage stage) {
        ReceiverView view = new ReceiverView();
        stage.setTitle("Клиент (приёмник трафика)");
        stage.setScene(new Scene(view.layout()));
        stage.setOnHidden(event -> view.stop());
        stage.show();
    }

    /**
     * Строит содержимое окна.
     *
     * @return корневой элемент окна
     */
    private Parent layout() {
        FormGrid settings = new FormGrid(HPos.RIGHT).row("UDP-порт:", portField);
        FormGrid metrics = new FormGrid(HPos.RIGHT);
        values.forEach((metric, label) -> metrics.row(metric.caption, label));
        VBox root = new VBox(10,
                UiKit.titled("Параметры приёма",
                        new HBox(16, settings.build(), new HBox(10, startButton, stopButton))),
                statusLabel,
                UiKit.titled("Приём трафика", new VBox(8, metrics.build(), receivedBar)),
                UiKit.titled("Скорость приёма", chart.node()),
                UiKit.titled("Журнал", log.node()));
        root.setPadding(new Insets(12));
        return root;
    }

    /** Проверяет номер порта и запускает приём; при ошибке показывает её причину. */
    private void start() {
        String portText = portField.getText().strip();
        try {
            open(Validation.requirePort(Validation.parseInt(portText, "UDP-порт")));
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
        } catch (BindException e) {
            showError("UDP-порт " + portText + " уже занят другим приложением");
        } catch (SocketException e) {
            showError("Не удалось открыть UDP-порт " + portText + ": " + e.getMessage());
        }
    }

    /**
     * Открывает порт и запускает периодическое обновление показателей.
     *
     * @param port номер UDP-порта
     * @throws SocketException если порт не удалось открыть
     */
    private void open(int port) throws SocketException {
        ReceiverStats newStats = new ReceiverStats(IDLE_TIMEOUT_MS);
        receiver = new TrafficReceiver(BIND_ADDRESS, port, newStats);
        stats = newStats;
        previous = null;
        sessionRunId = 0;
        sessionReported = false;
        startNanos = System.nanoTime();
        chart.clear();
        receivedBar.setProgress(0);
        setRunning(true);
        log.append("Приём запущен на UDP-порту " + port);
        showStatus("Ожидание пакетов на UDP-порту " + port);
        refresh();
        refresher.play();
    }

    /** Останавливает приём и закрывает порт. */
    private void stop() {
        if (receiver == null) {
            return;
        }
        refresh();
        refresher.stop();
        receiver.close();
        receiver = null;
        setRunning(false);
        log.append("Приём остановлен");
        showStatus("Приём остановлен");
    }

    /** Обновляет показатели, график и журнал по текущему состоянию приёма. */
    private void refresh() {
        Snapshot snapshot = stats.snapshot(System.nanoTime());
        Rate rate = Rate.between(previous, snapshot);
        previous = snapshot;
        Reading reading = new Reading(snapshot, rate, receiver.rejected());
        values.forEach((metric, label) -> label.setText(metric.formatter.apply(reading)));
        receivedBar.setProgress(snapshot.expected() > 0 ? (double) snapshot.received() / snapshot.expected() : 0);
        chart.add((snapshot.timestampNanos() - startNanos) / 1e9, rate.mbps());
        if (snapshot.started()) {
            trackSession(snapshot);
        }
    }

    /**
     * Записывает в журнал начало и итог сеанса и обновляет строку состояния.
     *
     * @param snapshot состояние приёма
     */
    private void trackSession(Snapshot snapshot) {
        if (snapshot.runId() != sessionRunId) {
            sessionRunId = snapshot.runId();
            sessionReported = false;
            log.info(ReportFormatter.sessionStart(snapshot));
        }
        if (snapshot.finished() && !sessionReported) {
            sessionReported = true;
            log.info(ReportFormatter.sessionLine(snapshot));
        }
        showStatus(snapshot.finished() ? "Сеанс завершён, ожидание следующего сеанса" : "Идёт приём пакетов");
    }

    /**
     * Переключает доступность элементов управления.
     *
     * @param running {@code true}, если приём идёт
     */
    private void setRunning(boolean running) {
        portField.setDisable(running);
        startButton.setDisable(running);
        stopButton.setDisable(!running);
    }

    /**
     * Показывает сообщение о состоянии.
     *
     * @param text текст сообщения
     */
    private void showStatus(String text) {
        UiKit.markNormal(statusLabel);
        statusLabel.setText(text);
    }

    /**
     * Показывает сообщение об ошибке красным цветом и записывает его в журнал.
     *
     * @param message текст ошибки
     */
    private void showError(String message) {
        UiKit.markError(statusLabel);
        statusLabel.setText("Ошибка: " + message);
        log.warn(message);
    }
}
