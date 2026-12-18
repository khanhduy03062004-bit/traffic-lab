package trafficlab;

import java.io.IOException;
import java.io.PrintStream;
import java.util.Set;
import trafficlab.core.ReceiverStats;
import trafficlab.core.ReceiverStats.Snapshot;
import trafficlab.core.ReportFormatter;
import trafficlab.core.TrafficGenerator;
import trafficlab.core.TrafficReceiver;
import trafficlab.core.Validation;

/** Консольный режим: генерация и приём трафика без графического интерфейса. */
final class ConsoleRunner {

    /** Допустимые параметры консольного генератора. */
    private static final Set<String> SEND_OPTIONS = Set.of("host", "port", "count", "size", "rate");
    /** Допустимые параметры консольного приёмника. */
    private static final Set<String> RECV_OPTIONS = Set.of("port", "timeout-ms");
    /** Период опроса статистики в консольном приёмнике, мс. */
    private static final long POLL_MS = 100;

    /** Поток, в который выводятся результаты. */
    private final PrintStream out;

    /**
     * Создаёт консольный режим.
     *
     * @param out поток для вывода результатов
     */
    ConsoleRunner(PrintStream out) {
        this.out = out;
    }

    /**
     * Консольный генератор: отправляет трафик и выводит итог.
     *
     * @param options параметры {@code --host --port --count --size --rate}
     * @return код завершения 0
     * @throws IOException при ошибке сети
     */
    int send(CliOptions options) throws IOException {
        options.requireOnly(SEND_OPTIONS);
        TrafficGenerator.Config config = new TrafficGenerator.Config(options.text("host", "127.0.0.1"),
                options.integer("port", 5000), options.integer("count", 1000),
                options.integer("size", 1024), options.decimal("rate", 100));
        out.println("Отправка: " + ReportFormatter.configSummary(config));
        TrafficGenerator.Progress result = new TrafficGenerator().run(config, null);
        out.println(ReportFormatter.progressSummary(result));
        return 0;
    }

    /**
     * Консольный приёмник: ждёт один сеанс генерации и выводит его статистику.
     *
     * @param options параметры {@code --port --timeout-ms}
     * @return код завершения 0
     * @throws IOException          если порт занят или недоступен
     * @throws InterruptedException если ожидание прервано
     */
    int receive(CliOptions options) throws IOException, InterruptedException {
        options.requireOnly(RECV_OPTIONS);
        int port = Validation.requirePort(options.integer("port", 5000));
        long timeoutMs = options.longInteger("timeout-ms", 2000);
        if (timeoutMs < 1) {
            throw new IllegalArgumentException("Параметр --timeout-ms должен быть больше 0");
        }
        ReceiverStats stats = new ReceiverStats(timeoutMs);
        try (TrafficReceiver receiver = new TrafficReceiver("0.0.0.0", port, stats)) {
            out.println("Ожидание пакетов на UDP-порту " + receiver.localPort() + " …");
            out.println(ReportFormatter.sessionSummary(awaitSession(stats)));
            return 0;
        }
    }

    /**
     * Ожидает завершения сеанса приёма.
     *
     * @param stats статистика приёма
     * @return снимок завершённого сеанса
     * @throws InterruptedException если ожидание прервано
     */
    private static Snapshot awaitSession(ReceiverStats stats) throws InterruptedException {
        Snapshot snapshot;
        do {
            Thread.sleep(POLL_MS);
            snapshot = stats.snapshot(System.nanoTime());
        } while (!snapshot.finished());
        return snapshot;
    }
}
