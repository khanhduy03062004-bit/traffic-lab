package trafficlab.core;

import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * Тестовый UDP-пакет и его двоичный формат.
 *
 * <pre>
 * | magic (4) | runId (8) | seq (4) | total (4) | sendTimeMicros (8) | полезная нагрузка ... |
 * </pre>
 *
 * <p>Все поля заголовка записываются в сетевом порядке байт (big-endian).
 *
 * @param runId          идентификатор сеанса генерации
 * @param seq            порядковый номер пакета в сеансе (0 … total − 1)
 * @param total          общее количество пакетов в сеансе
 * @param sendTimeMicros время отправки, микросекунды от эпохи Unix
 * @param size           фактический размер датаграммы, байт
 */
public record Packet(long runId, int seq, int total, long sendTimeMicros, int size) {

    /** Сигнатура «TRAF»: отличает тестовые пакеты от посторонних датаграмм. */
    public static final int MAGIC = 0x54524146;
    /** Размер заголовка пакета, байт. */
    public static final int HEADER_SIZE = 28;
    /** Минимальный объём пакета (только заголовок), байт. */
    public static final int MIN_SIZE = HEADER_SIZE;
    /** Максимальный объём пакета — предел полезной нагрузки UDP в IPv4 (65 535 − 20 − 8), байт. */
    public static final int MAX_SIZE = 65_507;
    /** Максимальное число пакетов в сеансе (защищает приёмник от огромных значений total). */
    public static final int MAX_TOTAL = 10_000_000;

    /**
     * Создаёт буфер пакета заданного объёма с предсказуемой полезной нагрузкой.
     * Заголовок заполняется позже методом {@link #writeHeader}.
     *
     * @param size объём пакета, байт (не меньше {@link #HEADER_SIZE})
     * @return новый буфер пакета
     */
    public static byte[] newBuffer(int size) {
        byte[] buffer = new byte[size];
        IntStream.range(HEADER_SIZE, size).forEach(i -> buffer[i] = (byte) i);
        return buffer;
    }

    /**
     * Записывает заголовок в начало буфера; остальные байты буфера остаются полезной нагрузкой.
     *
     * @param buffer         буфер пакета длиной не меньше {@link #HEADER_SIZE}
     * @param runId          идентификатор сеанса
     * @param seq            номер пакета
     * @param total          количество пакетов в сеансе
     * @param sendTimeMicros время отправки, мкс от эпохи Unix
     */
    public static void writeHeader(byte[] buffer, long runId, int seq, int total, long sendTimeMicros) {
        ByteBuffer.wrap(buffer, 0, HEADER_SIZE)
                .putInt(MAGIC).putLong(runId).putInt(seq).putInt(total).putLong(sendTimeMicros);
    }

    /**
     * Разбирает принятую датаграмму.
     *
     * @param data   буфер с данными датаграммы
     * @param length число принятых байт
     * @return пакет или пустой {@link Optional} для посторонних и повреждённых датаграмм
     */
    public static Optional<Packet> parse(byte[] data, int length) {
        if (!hasValidLength(data, length)) {
            return Optional.empty();
        }
        ByteBuffer header = ByteBuffer.wrap(data, 0, HEADER_SIZE);
        if (header.getInt() != MAGIC) {
            return Optional.empty();
        }
        Packet packet = new Packet(header.getLong(), header.getInt(), header.getInt(), header.getLong(), length);
        return Optional.of(packet).filter(Packet::isConsistent);
    }

    /**
     * Возвращает текущее время в микросекундах от эпохи Unix.
     * Используется для расчёта односторонней задержки.
     *
     * @return текущее время, мкс
     */
    public static long nowMicros() {
        Instant now = Instant.now();
        return now.getEpochSecond() * 1_000_000L + now.getNano() / 1_000;
    }

    /**
     * Проверяет, что длина датаграммы допустима для разбора заголовка.
     *
     * @param data   буфер с данными
     * @param length число принятых байт
     * @return {@code true}, если заголовок целиком помещается в принятые данные
     */
    private static boolean hasValidLength(byte[] data, int length) {
        return data != null && length >= HEADER_SIZE && length <= data.length;
    }

    /**
     * Проверяет согласованность номера пакета и количества пакетов в сеансе.
     *
     * @return {@code true}, если {@code 0 ≤ seq < total ≤ MAX_TOTAL}
     */
    private boolean isConsistent() {
        return total > 0 && total <= MAX_TOTAL && seq >= 0 && seq < total;
    }
}
