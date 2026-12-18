package trafficlab.ui;

import javafx.scene.Node;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;

/** График скорости приёма за последние 30 секунд. */
final class RateChart {

    /** Ширина окна графика по времени, с. */
    private static final double WINDOW_SECONDS = 30;
    /** Шаг делений по оси времени, с. */
    private static final double TIME_TICK = 5;

    /** Ось времени. */
    private final NumberAxis timeAxis = new NumberAxis();
    /** Ось скорости. */
    private final NumberAxis rateAxis = new NumberAxis();
    /** Точки графика. */
    private final XYChart.Series<Number, Number> series = new XYChart.Series<>();
    /** Линейный график. */
    private final LineChart<Number, Number> chart = new LineChart<>(timeAxis, rateAxis);

    /** Создаёт пустой график. */
    RateChart() {
        timeAxis.setLabel("Время приёма, с");
        timeAxis.setAutoRanging(false);
        timeAxis.setTickUnit(TIME_TICK);
        rateAxis.setLabel("Мбит/с");
        rateAxis.setForceZeroInRange(true);
        chart.setAnimated(false);
        chart.setCreateSymbols(false);
        chart.setLegendVisible(false);
        chart.setPrefSize(520, 190);
        chart.getData().add(series);
        showWindowEndingAt(WINDOW_SECONDS);
    }

    /**
     * Элемент интерфейса графика.
     *
     * @return график
     */
    Node node() {
        return chart;
    }

    /**
     * Добавляет точку и удаляет точки, вышедшие за окно графика.
     * Окно сдвигается шагами по {@value #TIME_TICK} с, чтобы деления оси были целыми.
     *
     * @param timeSec время от начала приёма, с
     * @param mbps    скорость приёма, Мбит/с
     */
    void add(double timeSec, double mbps) {
        double endSec = Math.max(WINDOW_SECONDS, Math.ceil(timeSec / TIME_TICK) * TIME_TICK);
        double startSec = endSec - WINDOW_SECONDS;
        series.getData().add(new XYChart.Data<>(timeSec, mbps));
        series.getData().removeIf(point -> point.getXValue().doubleValue() < startSec);
        showWindowEndingAt(endSec);
    }

    /** Очищает график. */
    void clear() {
        series.getData().clear();
        showWindowEndingAt(WINDOW_SECONDS);
    }

    /**
     * Сдвигает ось времени так, чтобы окно графика заканчивалось в заданный момент.
     *
     * @param endSec правая граница оси времени, с
     */
    private void showWindowEndingAt(double endSec) {
        timeAxis.setLowerBound(endSec - WINDOW_SECONDS);
        timeAxis.setUpperBound(endSec);
    }
}
