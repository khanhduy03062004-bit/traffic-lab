package trafficlab.core;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Приёмник UDP-трафика: слушает порт в отдельном потоке и передаёт принятые пакеты в {@link ReceiverStats}.
 */
public final class TrafficReceiver implements AutoCloseable {

    /** Журнал приёмника. */
    private static final Logger LOG = LogManager.getLogger(TrafficReceiver.class);
    /** Размер буфера приёма сокета, байт. */
    private static final int RECEIVE_BUFFER_BYTES = 4 * 1024 * 1024;
    /** Таймаут ожидания датаграммы, после которого поток проверяет флаг остановки, мс. */
    private static final int POLL_TIMEOUT_MS = 200;
    /** Максимальный размер UDP-датаграммы, байт. */
    private static final int MAX_DATAGRAM = 65_535;
    /** Время ожидания завершения потока приёма при закрытии, мс. */
    private static final long JOIN_TIMEOUT_MS = 1_000;

    /** Сокет, на который приходят пакеты. */
    private final DatagramSocket socket;
    /** Номер открытого порта. */
    private final int port;
    /** Статистика, в которую передаются принятые пакеты. */
    private final ReceiverStats stats;
    /** Поток приёма датаграмм. */
    private final Thread thread;
    /** Число отброшенных посторонних датаграмм. */
    private final AtomicLong rejected = new AtomicLong();
    /** Признак работы потока приёма; сбрасывается при закрытии. */
    private volatile boolean running = true;

    /**
     * Открывает UDP-порт и запускает поток приёма.
     *
     * @param bindAddress адрес интерфейса («0.0.0.0» — все интерфейсы)
     * @param port        номер порта (0 — выбрать свободный порт)
     * @param stats       статистика, которую обновляет приёмник
     * @throws SocketException если порт занят или недоступен
     */
    public TrafficReceiver(String bindAddress, int port, ReceiverStats stats) throws SocketException {
        this.stats = stats;
        this.socket = openSocket(bindAddress, port);
        this.port = socket.getLocalPort();
        this.thread = new Thread(this::receiveLoop, "traffic-receiver");
        thread.setDaemon(true);
        thread.start();
        LOG.info("Приём запущен: {}:{}", bindAddress, this.port);
    }

    /**
     * Создаёт сокет и привязывает его к адресу. Повторное использование адреса не включается,
     * поэтому занятый порт приводит к ошибке, а не к «тихому» разделению трафика.
     *
     * @param bindAddress адрес интерфейса
     * @param port        номер порта
     * @return привязанный сокет
     * @throws SocketException если порт занят или недоступен
     */
    private static DatagramSocket openSocket(String bindAddress, int port) throws SocketException {
        DatagramSocket socket = new DatagramSocket(null);
        try {
            socket.setReceiveBufferSize(RECEIVE_BUFFER_BYTES);
            socket.setSoTimeout(POLL_TIMEOUT_MS);
            socket.bind(new InetSocketAddress(bindAddress, port));
            return socket;
        } catch (SocketException e) {
            socket.close();
            throw e;
        }
    }

    /**
     * Номер порта, на котором идёт приём.
     *
     * @return номер порта
     */
    public int localPort() {
        return port;
    }

    /**
     * Количество отброшенных (посторонних или повреждённых) датаграмм.
     *
     * @return число отброшенных датаграмм
     */
    public long rejected() {
        return rejected.get();
    }

    /** Останавливает приём и закрывает сокет. Повторный вызов ничего не делает. */
    @Override
    public void close() {
        if (!running) {
            return;
        }
        running = false;
        socket.close();
        joinQuietly();
        LOG.info("Приём на порту {} остановлен, отброшено посторонних датаграмм: {}", port, rejected.get());
    }

    /** Цикл потока приёма: принимает датаграммы до вызова {@link #close()}. */
    private void receiveLoop() {
        DatagramPacket datagram = new DatagramPacket(new byte[MAX_DATAGRAM], MAX_DATAGRAM);
        while (running) {
            receiveOne(datagram);
        }
    }

    /**
     * Принимает одну датаграмму и учитывает её. Ошибки не прерывают поток приёма.
     *
     * @param datagram переиспользуемый буфер датаграммы
     */
    private void receiveOne(DatagramPacket datagram) {
        try {
            datagram.setLength(MAX_DATAGRAM);
            socket.receive(datagram);
            long recvMicros = Packet.nowMicros();
            long recvNanos = System.nanoTime();
            Packet.parse(datagram.getData(), datagram.getLength()).ifPresentOrElse(
                    packet -> stats.onPacket(packet, recvMicros, recvNanos),
                    () -> reject(datagram));
        } catch (SocketTimeoutException e) {
            // Данных нет: цикл проверит флаг running и продолжит ожидание.
        } catch (IOException | RuntimeException e) {
            if (running) {
                LOG.warn("Ошибка приёма датаграммы: {}", e.toString());
            }
        }
    }

    /**
     * Учитывает постороннюю датаграмму.
     *
     * @param datagram отброшенная датаграмма
     */
    private void reject(DatagramPacket datagram) {
        long count = rejected.incrementAndGet();
        LOG.debug("Отброшена посторонняя датаграмма: {} байт от {} (всего {})",
                datagram.getLength(), datagram.getSocketAddress(), count);
    }

    /** Ожидает завершения потока приёма, сохраняя флаг прерывания текущего потока. */
    private void joinQuietly() {
        try {
            thread.join(JOIN_TIMEOUT_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
