package trafficlab.core;

import java.util.BitSet;

/**
 * Статистика приёма одного сеанса генерации (сеанс определяется идентификатором runId). Потокобезопасна.
 *
 * <p>Задержка — односторонняя: время приёма минус время отправки, записанное в пакете.
 * При работе на двух разных компьютерах их часы должны быть синхронизированы (NTP).
 */
public final class ReceiverStats {

    /** Коэффициент сглаживания джиттера по RFC 3550: {@code J = J + (|D| − J) / 16}. */
    private static final double JITTER_GAIN = 16.0;

    /**
     * Неизменяемый снимок статистики для отображения.
     *
     * @param started        принят ли хотя бы один пакет
     * @param runId          идентификатор текущего сеанса
     * @param expected       ожидаемое количество пакетов (total из пакета)
     * @param received       принято уникальных пакетов
     * @param bytes          принято байт
     * @param duplicates     число повторно принятых пакетов
     * @param outOfOrder     число пакетов, пришедших не по порядку
     * @param lost           потеряно пакетов (во время приёма — пропуски до максимального номера)
     * @param lossPercent    доля потерь, %
     * @param latencyMinMs   минимальная задержка, мс
     * @param latencyAvgMs   средняя задержка, мс
     * @param latencyMaxMs   максимальная задержка, мс
     * @param jitterMs       джиттер по RFC 3550, мс
     * @param avgRateMbps    средняя скорость приёма, Мбит/с
     * @param avgRatePps     средняя частота приёма, пакетов/с
     * @param durationSec    длительность сеанса (от первого до последнего пакета), с
     * @param finished       завершён ли сеанс (приняты все пакеты или истёк таймаут тишины)
     * @param timestampNanos момент снимка по {@link System#nanoTime()}
     */
    public record Snapshot(boolean started, long runId, int expected, long received, long bytes,
                           long duplicates, long outOfOrder, long lost, double lossPercent,
                           double latencyMinMs, double latencyAvgMs, double latencyMaxMs, double jitterMs,
                           double avgRateMbps, double avgRatePps, double durationSec, boolean finished,
                           long timestampNanos) {

        /**
         * Создаёт снимок для состояния «пакеты ещё не принимались».
         *
         * @param nowNanos момент снимка
         * @return пустой снимок
         */
        static Snapshot empty(long nowNanos) {
            return new Snapshot(false, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, nowNanos);
        }
    }

    /**
     * Мгновенная скорость приёма между двумя снимками.
     *
     * @param mbps скорость, Мбит/с
     * @param pps  частота, пакетов/с
     */
    public record Rate(double mbps, double pps) {

        /** Нулевая скорость. */
        public static final Rate ZERO = new Rate(0, 0);

        /**
         * Вычисляет скорость по приращению байт и пакетов между двумя снимками одного сеанса.
         *
         * @param earlier предыдущий снимок (может быть {@code null})
         * @param later   текущий снимок
         * @return скорость или {@link #ZERO}, если снимки относятся к разным сеансам
         */
        public static Rate between(Snapshot earlier, Snapshot later) {
            if (earlier == null || earlier.runId() != later.runId()) {
                return ZERO;
            }
            double dt = (later.timestampNanos() - earlier.timestampNanos()) / 1e9;
            if (dt <= 0) {
                return ZERO;
            }
            return new Rate((later.bytes() - earlier.bytes()) * 8 / dt / 1e6,
                    (later.received() - earlier.received()) / dt);
        }
    }

    /** Пауза без пакетов, после которой сеанс завершён, нс. */
    private final long idleTimeoutNanos;

    /** Начат ли хотя бы один сеанс. */
    private boolean active;
    /** Идентификатор текущего сеанса. */
    private long runId;
    /** Был ли сеанс до текущего. */
    private boolean hasPreviousRun;
    /** Идентификатор предыдущего сеанса: его запоздавшие пакеты отбрасываются. */
    private long previousRunId;
    /** Сколько пакетов отправитель передаёт в сеансе. */
    private int expected;
    /** Номера принятых пакетов — для поиска дубликатов. */
    private BitSet seen = new BitSet();
    /** Принято уникальных пакетов. */
    private long received;
    /** Принято байт в уникальных пакетах. */
    private long bytes;
    /** Принято повторных копий пакетов. */
    private long duplicates;
    /** Пакетов, пришедших после пакета с бóльшим номером. */
    private long outOfOrder;
    /** Наибольший принятый номер пакета. */
    private int maxSeq;
    /** Время приёма первого пакета сеанса, нс. */
    private long firstNanos;
    /** Время приёма последнего пакета сеанса, нс. */
    private long lastNanos;
    /** Минимальная задержка, мс. */
    private double latMin;
    /** Максимальная задержка, мс. */
    private double latMax;
    /** Сумма задержек для расчёта средней, мс. */
    private double latSum;
    /** Сглаженный джиттер задержки по RFC 3550, мс. */
    private double jitter;
    /** Задержка предыдущего пакета для расчёта джиттера, мс. */
    private double prevTransit;

    /**
     * Создаёт пустую статистику.
     *
     * @param idleTimeoutMillis время тишины, после которого сеанс считается завершённым, мс
     */
    public ReceiverStats(long idleTimeoutMillis) {
        this.idleTimeoutNanos = idleTimeoutMillis * 1_000_000L;
    }

    /**
     * Учитывает принятый пакет. Пакет нового сеанса сбрасывает счётчики, а запоздавшие пакеты
     * предыдущего сеанса игнорируются.
     *
     * @param packet     принятый пакет
     * @param recvMicros время приёма, мкс от эпохи Unix
     * @param recvNanos  время приёма по {@link System#nanoTime()}
     */
    public synchronized void onPacket(Packet packet, long recvMicros, long recvNanos) {
        if (isFromPreviousRun(packet.runId())) {
            return;
        }
        if (!active || packet.runId() != runId) {
            startSession(packet.runId(), packet.total(), recvNanos);
        }
        if (seen.get(packet.seq())) {
            duplicates++;
            return;
        }
        seen.set(packet.seq());
        received++;
        bytes += packet.size();
        lastNanos = recvNanos;
        registerOrder(packet.seq());
        registerLatency((recvMicros - packet.sendTimeMicros()) / 1000.0);
    }

    /**
     * Возвращает снимок статистики на заданный момент.
     *
     * @param nowNanos текущий момент по {@link System#nanoTime()}
     * @return снимок статистики
     */
    public synchronized Snapshot snapshot(long nowNanos) {
        if (!active) {
            return Snapshot.empty(nowNanos);
        }
        boolean finished = received >= expected || nowNanos - lastNanos > idleTimeoutNanos;
        // Во время приёма потерянными считаются пропуски до максимального номера,
        // после завершения — все пакеты, которые не пришли из total.
        long base = finished ? expected : maxSeq + 1L;
        long lost = base - received;
        double durationSec = (lastNanos - firstNanos) / 1e9;
        return new Snapshot(true, runId, expected, received, bytes, duplicates, outOfOrder, lost,
                base > 0 ? 100.0 * lost / base : 0, latMin, latSum / received, latMax, jitter,
                durationSec > 0 ? bytes * 8 / durationSec / 1e6 : 0,
                durationSec > 0 ? (received - 1) / durationSec : 0,
                durationSec, finished, nowNanos);
    }

    /**
     * Проверяет, относится ли пакет к уже завершённому предыдущему сеансу.
     *
     * @param packetRunId идентификатор сеанса из пакета
     * @return {@code true} для запоздавшего пакета предыдущего сеанса
     */
    private boolean isFromPreviousRun(long packetRunId) {
        return hasPreviousRun && packetRunId == previousRunId && packetRunId != runId;
    }

    /**
     * Начинает новый сеанс и сбрасывает все счётчики.
     *
     * @param newRunId идентификатор нового сеанса
     * @param total    ожидаемое количество пакетов
     * @param nowNanos момент начала по {@link System#nanoTime()}
     */
    private void startSession(long newRunId, int total, long nowNanos) {
        hasPreviousRun = active;
        previousRunId = runId;
        runId = newRunId;
        expected = total;
        seen = new BitSet(total);
        received = bytes = duplicates = outOfOrder = 0;
        maxSeq = -1;
        firstNanos = lastNanos = nowNanos;
        latMin = Double.POSITIVE_INFINITY;
        latMax = Double.NEGATIVE_INFINITY;
        latSum = jitter = 0;
        prevTransit = Double.NaN;
        active = true;
    }

    /**
     * Учитывает порядок прихода: пакет с номером меньше уже принятого максимума пришёл не по порядку.
     *
     * @param seq номер пакета
     */
    private void registerOrder(int seq) {
        if (seq < maxSeq) {
            outOfOrder++;
        } else {
            maxSeq = seq;
        }
    }

    /**
     * Учитывает задержку пакета и пересчитывает джиттер по RFC 3550.
     *
     * @param transitMs односторонняя задержка пакета, мс
     */
    private void registerLatency(double transitMs) {
        latMin = Math.min(latMin, transitMs);
        latMax = Math.max(latMax, transitMs);
        latSum += transitMs;
        if (!Double.isNaN(prevTransit)) {
            jitter += (Math.abs(transitMs - prevTransit) - jitter) / JITTER_GAIN;
        }
        prevTransit = transitMs;
    }
}
