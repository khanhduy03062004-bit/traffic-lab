package trafficlab.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import trafficlab.core.ReceiverStats.Rate;
import trafficlab.core.ReceiverStats.Snapshot;

@DisplayName("Статистика приёма")
class ReceiverStatsTest {

    /** Условное начало отсчёта, нс. */
    private static final long T0 = 1_000_000_000L;
    /** Одна миллисекунда в наносекундах. */
    private static final long MS = 1_000_000L;

    @Test
    @DisplayName("потери, пакеты вне порядка и дубликаты во время и после сеанса")
    void countsLossReorderAndDuplicates() {
        ReceiverStats stats = new ReceiverStats(1000);
        int[] order = {0, 1, 2, 4, 3, 3, 6, 9};
        for (int i = 0; i < order.length; i++) {
            stats.onPacket(new Packet(1, order[i], 10, 1_000L * i, 200), 1_000L * i + 2_000, T0 + i * 10 * MS);
        }

        Snapshot during = stats.snapshot(T0 + 80 * MS);
        assertAll("во время приёма",
                () -> assertEquals(7, during.received()),
                () -> assertEquals(1, during.duplicates()),
                () -> assertEquals(1, during.outOfOrder()),
                () -> assertEquals(2.0, during.latencyAvgMs(), 1e-9),
                () -> assertEquals(0.0, during.jitterMs(), 1e-9),
                () -> assertFalse(during.finished()),
                () -> assertEquals(3, during.lost(), "пропуски до номера 9: 5, 7, 8"));

        Snapshot end = stats.snapshot(T0 + 5_000 * MS);
        assertAll("после завершения по таймауту",
                () -> assertTrue(end.finished()),
                () -> assertEquals(3, end.lost()),
                () -> assertEquals(30.0, end.lossPercent(), 1e-9),
                () -> assertEquals(0.07, end.durationSec(), 1e-9),
                () -> assertEquals(7 * 200 * 8 / 0.07 / 1e6, end.avgRateMbps(), 1e-6));
    }

    @Test
    @DisplayName("хвост сеанса считается потерянным только после завершения")
    void tailLossCountedAfterFinish() {
        ReceiverStats stats = new ReceiverStats(1000);
        for (int seq = 0; seq < 3; seq++) {
            stats.onPacket(new Packet(1, seq, 10, 0, 100), 1_000, T0 + seq * MS);
        }

        Snapshot during = stats.snapshot(T0 + 10 * MS);
        Snapshot end = stats.snapshot(T0 + 2_000 * MS);

        assertAll(
                () -> assertEquals(0, during.lost()),
                () -> assertEquals(7, end.lost()),
                () -> assertEquals(70.0, end.lossPercent(), 1e-9));
    }

    @Test
    @DisplayName("сеанс завершается сразу, когда приняты все пакеты")
    void finishesWhenAllReceived() {
        ReceiverStats stats = new ReceiverStats(60_000);
        stats.onPacket(new Packet(1, 0, 2, 0, 100), 500, T0);
        stats.onPacket(new Packet(1, 1, 2, 0, 100), 500, T0 + MS);

        Snapshot snapshot = stats.snapshot(T0 + 2 * MS);

        assertTrue(snapshot.finished());
        assertEquals(0, snapshot.lost());
    }

    @Test
    @DisplayName("джиттер считается по RFC 3550")
    void jitterFollowsRfc3550() {
        ReceiverStats stats = new ReceiverStats(1000);
        stats.onPacket(new Packet(1, 0, 10, 0, 100), 1_000, T0);
        stats.onPacket(new Packet(1, 1, 10, 1_000, 100), 4_000, T0 + MS);

        Snapshot snapshot = stats.snapshot(T0 + 2 * MS);

        assertAll(
                () -> assertEquals(2.0 / 16, snapshot.jitterMs(), 1e-12),
                () -> assertEquals(1.0, snapshot.latencyMinMs(), 1e-12),
                () -> assertEquals(3.0, snapshot.latencyMaxMs(), 1e-12));
    }

    @Test
    @DisplayName("новый идентификатор сеанса сбрасывает счётчики")
    void newRunResetsCounters() {
        ReceiverStats stats = new ReceiverStats(1000);
        stats.onPacket(new Packet(1, 0, 5, 0, 100), 0, 0);
        stats.onPacket(new Packet(2, 0, 3, 0, 100), 0, 1);

        Snapshot snapshot = stats.snapshot(2);

        assertAll(
                () -> assertEquals(2, snapshot.runId()),
                () -> assertEquals(3, snapshot.expected()),
                () -> assertEquals(1, snapshot.received()));
    }

    @Test
    @DisplayName("запоздавший пакет предыдущего сеанса не портит новый")
    void ignoresLatePacketOfPreviousRun() {
        ReceiverStats stats = new ReceiverStats(1000);
        stats.onPacket(new Packet(1, 0, 5, 0, 100), 0, 0);
        stats.onPacket(new Packet(2, 0, 3, 0, 100), 0, 1);
        stats.onPacket(new Packet(1, 1, 5, 0, 100), 0, 2);

        Snapshot snapshot = stats.snapshot(3);

        assertEquals(2, snapshot.runId());
        assertEquals(1, snapshot.received());
    }

    @Test
    @DisplayName("до первого пакета сеанс не начат")
    void emptyBeforeFirstPacket() {
        Snapshot snapshot = new ReceiverStats(1000).snapshot(T0);

        assertFalse(snapshot.started());
        assertEquals(0, snapshot.received());
    }

    @Test
    @DisplayName("текущая скорость между двумя состояниями")
    void rateBetweenSnapshots() {
        ReceiverStats stats = new ReceiverStats(10_000);
        stats.onPacket(new Packet(1, 0, 10, 0, 100), 0, T0);
        Snapshot earlier = stats.snapshot(T0);
        stats.onPacket(new Packet(1, 1, 10, 0, 100), 0, T0 + 500 * MS);
        stats.onPacket(new Packet(1, 2, 10, 0, 100), 0, T0 + 900 * MS);
        Snapshot later = stats.snapshot(T0 + 1_000 * MS);

        Rate rate = Rate.between(earlier, later);

        assertAll(
                () -> assertEquals(2.0, rate.pps(), 1e-9),
                () -> assertEquals(200 * 8 / 1e6, rate.mbps(), 1e-12),
                () -> assertEquals(Rate.ZERO, Rate.between(null, later)),
                () -> assertEquals(Rate.ZERO, Rate.between(later, later)));
    }

    @Test
    @DisplayName("скорость между состояниями разных сеансов равна нулю")
    void rateAcrossRunsIsZero() {
        ReceiverStats stats = new ReceiverStats(10_000);
        stats.onPacket(new Packet(1, 0, 10, 0, 100), 0, T0);
        Snapshot first = stats.snapshot(T0);
        stats.onPacket(new Packet(2, 0, 10, 0, 100), 0, T0 + MS);
        Snapshot second = stats.snapshot(T0 + 2 * MS);

        assertEquals(Rate.ZERO, Rate.between(first, second));
    }
}
