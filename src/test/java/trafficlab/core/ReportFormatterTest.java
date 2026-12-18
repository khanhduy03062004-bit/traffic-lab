package trafficlab.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import trafficlab.core.ReceiverStats.Snapshot;
import trafficlab.core.TrafficGenerator.Config;
import trafficlab.core.TrafficGenerator.Progress;

@DisplayName("Текст отчётов")
class ReportFormatterTest {

    private static final Config CONFIG = new Config("127.0.0.1", 5000, 1000, 1024, 100);

    @Test
    @DisplayName("оценка нагрузки с русским десятичным разделителем")
    void estimateUsesRussianDecimalComma() {
        assertEquals("≈ 0,819 Мбит/с, ≈ 10,0 с", ReportFormatter.estimate(CONFIG));
    }

    @Test
    @DisplayName("сводка параметров содержит адрес и ожидаемую скорость")
    void configSummary() {
        assertEquals("1000 пакетов × 1024 байт, 100,0 пакетов/с → 127.0.0.1:5000 (≈0,819 Мбит/с)",
                ReportFormatter.configSummary(CONFIG));
    }

    @Test
    @DisplayName("итог отправки различает завершение и остановку")
    void progressSummary() {
        String done = ReportFormatter.progressSummary(new Progress(1000, 1000, 1_024_000, 10));
        String stopped = ReportFormatter.progressSummary(new Progress(10, 1000, 10_240, 0.1));

        assertTrue(done.startsWith("Готово: отправлено 1000 из 1000 пакетов"), done);
        assertTrue(stopped.startsWith("Остановлено: отправлено 10 из 1000 пакетов"), stopped);
    }

    @Test
    @DisplayName("ход отправки: количество, доля и время")
    void progressFigures() {
        Progress half = new Progress(500, 1000, 512_000, 5);

        assertEquals("500 из 1000  (50 %)", ReportFormatter.sent(half));
        assertEquals("5,00 с", ReportFormatter.seconds(half.elapsedSec()));
        assertEquals("0,819 Мбит/с  (100,0 пакетов/с)", ReportFormatter.rate(half.rateMbps(), half.ratePps()));
    }

    @Test
    @DisplayName("потери помечаются как предварительные до конца сеанса")
    void lossMarkedPreliminaryUntilFinished() {
        ReceiverStats stats = new ReceiverStats(1000);
        stats.onPacket(new Packet(1, 0, 4, 0, 100), 1_000, 0);
        stats.onPacket(new Packet(1, 2, 4, 0, 100), 1_000, 1);

        Snapshot during = stats.snapshot(2);
        Snapshot end = stats.snapshot(5_000_000_000L);

        assertEquals("1  (33,33 %) на данный момент", ReportFormatter.lost(during));
        assertEquals("2  (50,00 %)", ReportFormatter.lost(end));
        assertEquals("2 из 4  (200 байт)", ReportFormatter.received(end));
    }

    @Test
    @DisplayName("сводка сеанса состоит из трёх строк")
    void sessionSummaryHasThreeLines() {
        ReceiverStats stats = new ReceiverStats(1000);
        stats.onPacket(new Packet(1, 0, 1, 0, 100), 1_000, 0);

        String summary = ReportFormatter.sessionSummary(stats.snapshot(1));

        assertEquals(3, summary.lines().count(), summary);
        assertTrue(summary.contains("Задержка мин / ср / макс: 1,000 / 1,000 / 1,000 мс"), summary);
    }
}
