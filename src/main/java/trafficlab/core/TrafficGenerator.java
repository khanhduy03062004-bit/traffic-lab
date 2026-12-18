package trafficlab.core;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.security.SecureRandom;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Генератор UDP-трафика: отправляет заданное количество пакетов заданного объёма с заданной частотой.
 *
 * <p>Пакет номер {@code i} отправляется в момент {@code start + i / rate}: расписание считается от начала
 * сеанса, поэтому погрешность таймера не накапливается от пакета к пакету.
 */
public final class TrafficGenerator {

    /** Журнал генератора. */
    private static final Logger LOG = LogManager.getLogger(TrafficGenerator.class);
    /** Размер буфера отправки сокета, байт. */
    private static final int SEND_BUFFER_BYTES = 4 * 1024 * 1024;
    /** Остаток ожидания, который выдерживается активным ожиданием (без сна потока), нс. */
    private static final long SPIN_THRESHOLD_NANOS = 500_000;
    /** Сколько раз в секунду сообщать слушателю о ходе отправки. */
    private static final int REPORTS_PER_SECOND = 10;
    /** Источник случайных идентификаторов сеансов. */
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Флаг отмены; выставляется из другого потока методом {@link #cancel()}. */
    private volatile boolean cancelled;

    /** Создаёт генератор; одновременно он выполняет одну отправку. */
    public TrafficGenerator() {
        // Состояние задаётся при каждом вызове run.
    }

    /**
     * Параметры генерации трафика. Проверяются при создании.
     *
     * @param host  адрес получателя (IP или имя узла)
     * @param port  UDP-порт получателя
     * @param count количество пакетов
     * @param size  объём одного пакета, байт
     * @param rate  частота отправки, пакетов в секунду
     */
    public record Config(String host, int port, int count, int size, double rate) {

        /** Максимальная частота отправки, пакетов/с. */
        public static final double MAX_RATE = 1_000_000;

        /**
         * Проверяет параметры генерации.
         *
         * @throws IllegalArgumentException если какой-либо параметр вне допустимого диапазона
         */
        public Config {
            if (host == null || host.isBlank()) {
                throw new IllegalArgumentException("Не указан адрес получателя");
            }
            host = host.strip();
            Validation.requirePort(port);
            Validation.requireRange(count, 1, Packet.MAX_TOTAL,
                    "Количество пакетов должно быть от 1 до " + Packet.MAX_TOTAL);
            Validation.requireRange(size, Packet.MIN_SIZE, Packet.MAX_SIZE,
                    "Объём пакета должен быть от " + Packet.MIN_SIZE + " до " + Packet.MAX_SIZE + " байт");
            if (!(rate > 0 && rate <= MAX_RATE)) {
                throw new IllegalArgumentException("Частота должна быть больше 0 и не больше 1000000 пакетов/с");
            }
        }

        /**
         * Расчётная скорость потока при заданных объёме и частоте.
         *
         * @return скорость, Мбит/с
         */
        public double expectedMbps() {
            return size * 8.0 * rate / 1e6;
        }

        /**
         * Ожидаемая длительность отправки при заданной частоте.
         *
         * @return длительность, с
         */
        public double expectedSeconds() {
            return count / rate;
        }
    }

    /**
     * Ход (или итог) отправки.
     *
     * @param sent       отправлено пакетов
     * @param total      всего пакетов в сеансе
     * @param bytes      отправлено байт
     * @param elapsedSec время от начала отправки, с
     */
    public record Progress(int sent, int total, long bytes, double elapsedSec) {

        /**
         * Фактическая скорость отправки.
         *
         * @return скорость, Мбит/с
         */
        public double rateMbps() {
            return elapsedSec > 0 ? bytes * 8 / elapsedSec / 1e6 : 0;
        }

        /**
         * Фактическая частота отправки.
         *
         * @return пакетов в секунду
         */
        public double ratePps() {
            return elapsedSec > 0 ? sent / elapsedSec : 0;
        }

        /**
         * Доля отправленных пакетов.
         *
         * @return значение от 0 до 1
         */
        public double fraction() {
            return total > 0 ? (double) sent / total : 0;
        }

        /**
         * Проверяет, отправлены ли все пакеты сеанса.
         *
         * @return {@code true}, если отправка не была прервана
         */
        public boolean completed() {
            return sent == total;
        }
    }

    /** Прерывает отправку; метод можно вызывать из любого потока. */
    public void cancel() {
        cancelled = true;
    }

    /**
     * Отправляет трафик в текущем потоке (блокирующий вызов).
     *
     * @param config   параметры генерации
     * @param listener получатель сведений о ходе отправки (может быть {@code null})
     * @return итог отправки
     * @throws java.net.UnknownHostException если адрес получателя не удалось определить
     * @throws IOException                   при ошибке сокета
     */
    public Progress run(Config config, Consumer<Progress> listener) throws IOException {
        cancelled = false;
        InetAddress address = InetAddress.getByName(config.host());
        LOG.info("Старт генерации: {}", ReportFormatter.configSummary(config));
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSendBufferSize(SEND_BUFFER_BYTES);
            Progress result = sendAll(socket, address, config, listener == null ? progress -> { } : listener);
            LOG.info(ReportFormatter.progressSummary(result));
            return result;
        }
    }

    /**
     * Отправляет пакеты по расписанию, пока не будут отправлены все или не будет вызван {@link #cancel()}.
     *
     * @param socket   открытый сокет
     * @param address  адрес получателя
     * @param config   параметры генерации
     * @param listener получатель сведений о ходе отправки
     * @return итог отправки
     * @throws IOException при ошибке сокета
     */
    private Progress sendAll(DatagramSocket socket, InetAddress address, Config config,
                             Consumer<Progress> listener) throws IOException {
        byte[] buffer = Packet.newBuffer(config.size());
        DatagramPacket datagram = new DatagramPacket(buffer, buffer.length, address, config.port());
        long runId = RANDOM.nextLong();
        long reportEvery = Math.max(1, Math.round(config.rate() / REPORTS_PER_SECOND));
        long start = System.nanoTime();
        int sent = 0;
        while (sent < config.count() && !cancelled) {
            waitUntil(start + scheduledOffsetNanos(sent, config.rate()));
            Packet.writeHeader(buffer, runId, sent, config.count(), Packet.nowMicros());
            socket.send(datagram);
            sent++;
            if (sent % reportEvery == 0) {
                listener.accept(progress(sent, config, start));
            }
        }
        Progress result = progress(sent, config, start);
        listener.accept(result);
        return result;
    }

    /**
     * Смещение момента отправки пакета от начала сеанса.
     *
     * @param seq  номер пакета
     * @param rate частота отправки, пакетов/с
     * @return смещение, нс
     */
    private static long scheduledOffsetNanos(int seq, double rate) {
        return (long) (seq * 1e9 / rate);
    }

    /**
     * Формирует сведения о ходе отправки.
     *
     * @param sent       отправлено пакетов
     * @param config     параметры генерации
     * @param startNanos момент начала отправки по {@link System#nanoTime()}
     * @return ход отправки
     */
    private static Progress progress(int sent, Config config, long startNanos) {
        double elapsedSec = (System.nanoTime() - startNanos) / 1e9;
        return new Progress(sent, config.count(), (long) sent * config.size(), elapsedSec);
    }

    /**
     * Точное ожидание наступления момента: сон для длинных пауз, активное ожидание для последних 0,5 мс.
     *
     * @param deadlineNanos момент по {@link System#nanoTime()}
     */
    private void waitUntil(long deadlineNanos) {
        long left;
        while ((left = deadlineNanos - System.nanoTime()) > 0 && !cancelled) {
            if (left > SPIN_THRESHOLD_NANOS) {
                LockSupport.parkNanos(left - SPIN_THRESHOLD_NANOS);
            } else {
                Thread.onSpinWait();
            }
        }
    }
}
