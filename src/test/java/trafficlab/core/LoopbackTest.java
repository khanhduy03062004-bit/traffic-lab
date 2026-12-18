package trafficlab.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.BindException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import trafficlab.core.ReceiverStats.Snapshot;
import trafficlab.core.TrafficGenerator.Config;
import trafficlab.core.TrafficGenerator.Progress;

@DisplayName("Генератор и приёмник через петлевой интерфейс")
@Timeout(20)
class LoopbackTest {

    private static final String LOOPBACK = "127.0.0.1";
    /** Предельное время ожидания результата, нс. */
    private static final long WAIT_NANOS = 5_000_000_000L;

    @Test
    @DisplayName("500 пакетов по 512 байт доходят без потерь, задержка разумная")
    void deliversAllPackets() throws Exception {
        ReceiverStats stats = new ReceiverStats(500);
        try (TrafficReceiver receiver = new TrafficReceiver(LOOPBACK, 0, stats)) {
            Progress sent = new TrafficGenerator()
                    .run(new Config(LOOPBACK, receiver.localPort(), 500, 512, 1000), progress -> { });
            Snapshot result = awaitFinished(stats);

            assertAll(
                    () -> assertEquals(500, sent.sent()),
                    () -> assertTrue(sent.completed()),
                    () -> assertTrue(result.finished()),
                    () -> assertEquals(500, result.received()),
                    () -> assertEquals(0, result.lost()),
                    () -> assertEquals(500L * 512, result.bytes()),
                    () -> assertTrue(result.latencyMinMs() >= 0 && result.latencyMaxMs() < 50,
                            "задержка " + result.latencyMinMs() + " … " + result.latencyMaxMs() + " мс"));
        }
    }

    @Test
    @DisplayName("частота отправки выдерживается: 101 пакет при 200/с ≈ 0,5 с")
    void respectsRate() throws Exception {
        try (TrafficReceiver receiver = new TrafficReceiver(LOOPBACK, 0, new ReceiverStats(500))) {
            Progress sent = new TrafficGenerator()
                    .run(new Config(LOOPBACK, receiver.localPort(), 101, 100, 200), progress -> { });

            assertTrue(sent.elapsedSec() > 0.48 && sent.elapsedSec() < 0.65, "время " + sent.elapsedSec() + " с");
        }
    }

    @Test
    @DisplayName("остановка генератора прерывает отправку")
    void cancelStopsSending() throws Exception {
        TrafficGenerator generator = new TrafficGenerator();
        try (TrafficReceiver receiver = new TrafficReceiver(LOOPBACK, 0, new ReceiverStats(500))) {
            Config config = new Config(LOOPBACK, receiver.localPort(), 100_000, 64, 1000);
            CompletableFuture<Progress> running = CompletableFuture.supplyAsync(() -> runUnchecked(generator, config));
            Thread.sleep(300);
            generator.cancel();
            Progress result = running.get(3, TimeUnit.SECONDS);

            assertFalse(result.completed());
            assertTrue(result.sent() > 0 && result.sent() < 100_000, "отправлено " + result.sent());
        }
    }

    @Test
    @DisplayName("посторонняя датаграмма отбрасывается и не попадает в статистику")
    void rejectsForeignDatagram() throws Exception {
        ReceiverStats stats = new ReceiverStats(500);
        try (TrafficReceiver receiver = new TrafficReceiver(LOOPBACK, 0, stats);
             DatagramSocket sender = new DatagramSocket()) {
            byte[] junk = "hello".getBytes(StandardCharsets.US_ASCII);
            sender.send(new DatagramPacket(junk, junk.length, InetAddress.getByName(LOOPBACK), receiver.localPort()));

            assertTrue(await(() -> receiver.rejected() == 1), "датаграмма не отброшена");
            assertFalse(stats.snapshot(System.nanoTime()).started());
        }
    }

    @Test
    @DisplayName("занятый порт приводит к BindException")
    void busyPortIsReported() throws Exception {
        try (TrafficReceiver first = new TrafficReceiver(LOOPBACK, 0, new ReceiverStats(500))) {
            assertThrows(BindException.class,
                    () -> new TrafficReceiver(LOOPBACK, first.localPort(), new ReceiverStats(500)).close());
        }
    }

    @Test
    @DisplayName("ошибочный адрес получателя (опечатка «host..name») приводит к UnknownHostException")
    void unknownHostIsReported() {
        Config config = new Config("host..name", 5000, 1, 100, 10);

        assertThrows(UnknownHostException.class, () -> new TrafficGenerator().run(config, progress -> { }));
    }

    /**
     * Ждёт завершения сеанса приёма.
     *
     * @param stats статистика приёма
     * @return последнее состояние
     * @throws InterruptedException если ожидание прервано
     */
    private static Snapshot awaitFinished(ReceiverStats stats) throws InterruptedException {
        await(() -> stats.snapshot(System.nanoTime()).finished());
        return stats.snapshot(System.nanoTime());
    }

    /**
     * Ждёт выполнения условия не дольше {@link #WAIT_NANOS}.
     *
     * @param condition условие
     * @return выполнено ли условие
     * @throws InterruptedException если ожидание прервано
     */
    private static boolean await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + WAIT_NANOS;
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                return false;
            }
            Thread.sleep(20);
        }
        return true;
    }

    /**
     * Запускает генератор, превращая ошибку ввода-вывода в непроверяемое исключение.
     *
     * @param generator генератор
     * @param config    параметры
     * @return итог отправки
     */
    private static Progress runUnchecked(TrafficGenerator generator, Config config) {
        try {
            return generator.run(config, progress -> { });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
