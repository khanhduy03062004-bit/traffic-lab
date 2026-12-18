package trafficlab.core;

import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import trafficlab.core.ReceiverStats.Snapshot;
import trafficlab.core.TrafficGenerator.Config;
import trafficlab.core.TrafficGenerator.Progress;

/**
 * Единое текстовое представление результатов для консоли, окон программы и журнала.
 * Числа форматируются по русским правилам (десятичная запятая).
 */
public final class ReportFormatter {

    /** Локаль форматирования чисел. */
    private static final Locale RU = Locale.forLanguageTag("ru-RU");

    /** Закрытый конструктор: класс содержит только статические методы. */
    private ReportFormatter() {
    }

    /**
     * Краткое описание параметров генерации.
     *
     * @param config параметры генерации
     * @return строка вида «1000 пакетов × 1024 байт, 100,0 пакетов/с → 127.0.0.1:5000 (≈0,819 Мбит/с)»
     */
    public static String configSummary(Config config) {
        return format("%d пакетов × %d байт, %.1f пакетов/с → %s:%d (≈%.3f Мбит/с)", config.count(),
                config.size(), config.rate(), config.host(), config.port(), config.expectedMbps());
    }

    /**
     * Формирует оценку скорости и длительности отправки по параметрам.
     *
     * @param config параметры отправки
     * @return строка вида «≈ 0,819 Мбит/с, ≈ 10,0 с»
     */
    public static String estimate(Config config) {
        return format("≈ %.3f Мбит/с, ≈ %.1f с", config.expectedMbps(), config.expectedSeconds());
    }

    /**
     * Формирует строку о количестве отправленных пакетов.
     *
     * @param progress ход отправки
     * @return строка вида «500 из 1000  (50 %)»
     */
    public static String sent(Progress progress) {
        return format("%d из %d  (%.0f %%)", progress.sent(), progress.total(), progress.fraction() * 100);
    }

    /**
     * Формирует длительность в секундах.
     *
     * @param seconds длительность, с
     * @return строка вида «9,99 с»
     */
    public static String seconds(double seconds) {
        return format("%.2f с", seconds);
    }

    /**
     * Итог отправки.
     *
     * @param progress итог отправки
     * @return строка «Готово: …» или «Остановлено: …»
     */
    public static String progressSummary(Progress progress) {
        return format("%s: отправлено %d из %d пакетов, %d байт за %.2f с (%.1f пакетов/с, %.3f Мбит/с)",
                progress.completed() ? "Готово" : "Остановлено", progress.sent(), progress.total(),
                progress.bytes(), progress.elapsedSec(), progress.ratePps(), progress.rateMbps());
    }

    /**
     * Принятые пакеты.
     *
     * @param snapshot снимок статистики
     * @return строка «принято из ожидаемых (байт)»
     */
    public static String received(Snapshot snapshot) {
        return format("%d из %d  (%d байт)", snapshot.received(), snapshot.expected(), snapshot.bytes());
    }

    /**
     * Потерянные пакеты.
     *
     * @param snapshot снимок статистики
     * @return строка с числом и долей потерь
     */
    public static String lost(Snapshot snapshot) {
        return format("%d  (%.2f %%)%s", snapshot.lost(), snapshot.lossPercent(),
                snapshot.finished() ? "" : " на данный момент");
    }

    /**
     * Пакеты вне порядка и дубликаты.
     *
     * @param snapshot снимок статистики
     * @return строка «вне порядка / дубликаты»
     */
    public static String orderAndDuplicates(Snapshot snapshot) {
        return snapshot.outOfOrder() + " / " + snapshot.duplicates();
    }

    /**
     * Задержка: минимальная, средняя и максимальная.
     *
     * @param snapshot снимок статистики
     * @return строка «мин / ср / макс мс»
     */
    public static String latency(Snapshot snapshot) {
        return format("%.3f / %.3f / %.3f мс", snapshot.latencyMinMs(), snapshot.latencyAvgMs(),
                snapshot.latencyMaxMs());
    }

    /**
     * Джиттер.
     *
     * @param snapshot снимок статистики
     * @return строка «x,xxx мс»
     */
    public static String jitter(Snapshot snapshot) {
        return format("%.3f мс", snapshot.jitterMs());
    }

    /**
     * Скорость приёма.
     *
     * @param mbps скорость, Мбит/с
     * @param pps  частота, пакетов/с
     * @return строка «x,xxx Мбит/с  (y,y пакетов/с)»
     */
    public static String rate(double mbps, double pps) {
        return format("%.3f Мбит/с  (%.1f пакетов/с)", mbps, pps);
    }

    /**
     * Формирует длительность сеанса приёма.
     *
     * @param snapshot состояние приёма
     * @return строка вида «9,99 с»
     */
    public static String duration(Snapshot snapshot) {
        return seconds(snapshot.durationSec());
    }

    /**
     * Формирует строку о начале нового сеанса приёма.
     *
     * @param snapshot состояние приёма
     * @return строка для журнала
     */
    public static String sessionStart(Snapshot snapshot) {
        return format("Начат сеанс приёма: ожидается %d пакетов", snapshot.expected());
    }

    /**
     * Однострочный итог сеанса для журнала окна клиента.
     *
     * @param snapshot снимок статистики завершённого сеанса
     * @return итоговая строка
     */
    public static String sessionLine(Snapshot snapshot) {
        return format("Сеанс завершён: принято %d из %d, потери %.2f %%, задержка ср. %.3f мс, "
                        + "средняя скорость %.3f Мбит/с", snapshot.received(), snapshot.expected(),
                snapshot.lossPercent(), snapshot.latencyAvgMs(), snapshot.avgRateMbps());
    }

    /**
     * Многострочный итог сеанса для консольного режима.
     *
     * @param snapshot снимок статистики
     * @return итог из трёх строк
     */
    public static String sessionSummary(Snapshot snapshot) {
        return Stream.of(
                        "Принято: " + received(snapshot) + ", потеряно: " + lost(snapshot)
                                + ", вне порядка / дубликаты: " + orderAndDuplicates(snapshot),
                        "Задержка мин / ср / макс: " + latency(snapshot) + ", джиттер: " + jitter(snapshot),
                        "Средняя скорость приёма: " + rate(snapshot.avgRateMbps(), snapshot.avgRatePps()))
                .collect(Collectors.joining(System.lineSeparator()));
    }

    /**
     * Форматирует строку по русской локали.
     *
     * @param pattern шаблон {@link String#format}
     * @param args    аргументы шаблона
     * @return отформатированная строка
     */
    private static String format(String pattern, Object... args) {
        return String.format(RU, pattern, args);
    }
}
