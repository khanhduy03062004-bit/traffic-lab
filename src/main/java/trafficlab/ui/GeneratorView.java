package trafficlab.ui;

import java.io.IOException;
import java.net.UnknownHostException;
import java.util.stream.Stream;
import javafx.application.Platform;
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
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import trafficlab.core.ReportFormatter;
import trafficlab.core.TrafficGenerator;
import trafficlab.core.TrafficGenerator.Config;
import trafficlab.core.TrafficGenerator.Progress;
import trafficlab.core.Validation;

/** Окно генератора: запрашивает количество, объём и частоту пакетов и отправляет их получателю. */
final class GeneratorView {

    /** Журнал окна генератора. */
    private static final Logger LOG = LogManager.getLogger(GeneratorView.class);
    /** Ширина полей ввода в символах. */
    private static final int FIELD_COLUMNS = 16;

    /** Поле адреса получателя. */
    private final TextField hostField = UiKit.textField("127.0.0.1", FIELD_COLUMNS);
    /** Поле UDP-порта получателя. */
    private final TextField portField = UiKit.textField("5000", FIELD_COLUMNS);
    /** Поле количества пакетов. */
    private final TextField countField = UiKit.textField("1000", FIELD_COLUMNS);
    /** Поле объёма пакета. */
    private final TextField sizeField = UiKit.textField("1024", FIELD_COLUMNS);
    /** Поле частоты отправки. */
    private final TextField rateField = UiKit.textField("100", FIELD_COLUMNS);
    /** Ожидаемая скорость и длительность отправки. */
    private final Label estimateLabel = UiKit.valueLabel();
    /** Кнопка запуска отправки. */
    private final Button startButton = new Button("Начать отправку");
    /** Кнопка остановки отправки. */
    private final Button stopButton = new Button("Остановить");
    /** Индикатор хода отправки. */
    private final ProgressBar progressBar = new ProgressBar(0);
    /** Сколько пакетов отправлено. */
    private final Label sentValue = UiKit.valueLabel();
    /** Фактическая скорость отправки. */
    private final Label rateValue = UiKit.valueLabel();
    /** Время от начала отправки. */
    private final Label timeValue = UiKit.valueLabel();
    /** Строка состояния (ошибки — красным). */
    private final Label statusLabel = new Label("Готов к отправке");
    /** Журнал событий окна. */
    private final LogPane log = new LogPane(LOG, 5);
    /** Генератор текущей отправки; {@code null}, если отправка не идёт. */
    private TrafficGenerator generator;

    /** Создаёт окно и связывает элементы управления с действиями. */
    private GeneratorView() {
        startButton.setDefaultButton(true);
        startButton.setOnAction(event -> start());
        stopButton.setOnAction(event -> stop());
        stopButton.setDisable(true);
        progressBar.setMaxWidth(Double.MAX_VALUE);
        statusLabel.setWrapText(true);
        UiKit.markNormal(statusLabel);
        fields().forEach(field -> field.textProperty().addListener((text, before, after) -> updateEstimate()));
        updateEstimate();
    }

    /**
     * Показывает окно генератора.
     *
     * @param stage окно JavaFX, в котором разместить генератор
     */
    static void open(Stage stage) {
        GeneratorView view = new GeneratorView();
        stage.setTitle("Генератор трафика");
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
        FormGrid form = new FormGrid(HPos.RIGHT)
                .row("Адрес получателя:", hostField)
                .row("UDP-порт:", portField)
                .row("Количество пакетов:", countField)
                .row("Объём пакета, байт:", sizeField)
                .row("Частота, пакетов/с:", rateField)
                .row("Ожидаемая нагрузка:", estimateLabel);
        FormGrid progress = new FormGrid(HPos.RIGHT)
                .row("Отправлено:", sentValue)
                .row("Скорость отправки:", rateValue)
                .row("Время отправки:", timeValue);
        VBox parameters = new VBox(10, form.build(), new HBox(10, startButton, stopButton));
        VBox root = new VBox(10,
                UiKit.titled("Параметры отправки", parameters),
                UiKit.titled("Ход отправки", new VBox(6, progressBar, progress.build())),
                statusLabel,
                UiKit.titled("Журнал", log.node()));
        root.setPadding(new Insets(12));
        return root;
    }

    /**
     * Все поля ввода окна.
     *
     * @return поток полей ввода
     */
    private Stream<TextField> fields() {
        return Stream.of(hostField, portField, countField, sizeField, rateField);
    }

    /**
     * Читает и проверяет параметры отправки из полей ввода.
     *
     * @return проверенные параметры
     * @throws IllegalArgumentException если значение поля не число или вне допустимого диапазона
     */
    private Config parseConfig() {
        return new Config(hostField.getText().strip(),
                Validation.parseInt(portField.getText(), "UDP-порт"),
                Validation.parseInt(countField.getText(), "Количество пакетов"),
                Validation.parseInt(sizeField.getText(), "Объём пакета"),
                Validation.parseDecimal(rateField.getText(), "Частота"));
    }

    /** Пересчитывает ожидаемую скорость и длительность при изменении полей. */
    private void updateEstimate() {
        try {
            estimateLabel.setText(ReportFormatter.estimate(parseConfig()));
        } catch (IllegalArgumentException e) {
            estimateLabel.setText("—");
        }
    }

    /** Проверяет параметры и запускает отправку; при ошибке показывает её причину. */
    private void start() {
        try {
            launch(parseConfig());
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
        }
    }

    /**
     * Запускает отправку в отдельном потоке, чтобы окно не зависало.
     *
     * @param config проверенные параметры отправки
     */
    private void launch(Config config) {
        TrafficGenerator current = new TrafficGenerator();
        generator = current;
        setRunning(true);
        showProgress(new Progress(0, config.count(), 0, 0));
        log.append("Старт: " + ReportFormatter.configSummary(config));
        showStatus("Идёт отправка");
        Thread worker = new Thread(() -> send(current, config), "traffic-generator");
        worker.setDaemon(true);
        worker.start();
    }

    /**
     * Отправляет пакеты (выполняется в рабочем потоке) и передаёт результат в поток JavaFX.
     *
     * @param current генератор этой отправки
     * @param config  параметры отправки
     */
    private void send(TrafficGenerator current, Config config) {
        try {
            Progress result = current.run(config, progress -> Platform.runLater(() -> showProgress(progress)));
            Platform.runLater(() -> finish(result));
        } catch (UnknownHostException e) {
            Platform.runLater(() -> fail("Адрес получателя не найден: «" + config.host() + "»"));
        } catch (IOException | RuntimeException e) {
            LOG.error("Отправка прервана ошибкой", e);
            Platform.runLater(() -> fail("Ошибка сети: " + e.getMessage()));
        }
    }

    /** Останавливает текущую отправку, если она идёт. */
    private void stop() {
        if (generator != null) {
            generator.cancel();
            stopButton.setDisable(true);
            log.info("Отправка остановлена пользователем");
        }
    }

    /**
     * Показывает ход отправки.
     *
     * @param progress текущий ход отправки
     */
    private void showProgress(Progress progress) {
        progressBar.setProgress(progress.fraction());
        sentValue.setText(ReportFormatter.sent(progress));
        rateValue.setText(ReportFormatter.rate(progress.rateMbps(), progress.ratePps()));
        timeValue.setText(ReportFormatter.seconds(progress.elapsedSec()));
    }

    /**
     * Завершает отправку и показывает итог.
     *
     * @param result итог отправки
     */
    private void finish(Progress result) {
        generator = null;
        setRunning(false);
        showProgress(result);
        log.append(ReportFormatter.progressSummary(result));
        showStatus(result.completed() ? "Отправка завершена" : "Отправка остановлена");
    }

    /**
     * Завершает отправку из-за ошибки.
     *
     * @param message причина ошибки
     */
    private void fail(String message) {
        generator = null;
        setRunning(false);
        showError(message);
    }

    /**
     * Переключает доступность элементов управления.
     *
     * @param running {@code true}, если отправка идёт
     */
    private void setRunning(boolean running) {
        fields().forEach(field -> field.setDisable(running));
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
