package trafficlab;

import java.io.IOException;
import java.net.BindException;
import java.net.UnknownHostException;
import java.util.Optional;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import trafficlab.ui.TrafficLabApp;

/**
 * Точка входа программного комплекса тестирования сетевой нагрузки.
 *
 * <pre>
 * java -jar traffic-lab.jar                       — окно выбора компонента
 * java -jar traffic-lab.jar generator|receiver|both
 * java -jar traffic-lab.jar send --host H --port P --count N --size S --rate F
 * java -jar traffic-lab.jar recv --port P [--timeout-ms T]
 * </pre>
 */
public final class Main {

    /** Журнал программы. */
    private static final Logger LOG = LogManager.getLogger(Main.class);
    /** Код завершения при ошибке в параметрах. */
    static final int EXIT_USAGE = 2;
    /** Код завершения при ошибке сети. */
    static final int EXIT_NETWORK = 1;

    /** Текст справки по запуску. */
    private static final String USAGE = String.join(System.lineSeparator(),
            "Использование:",
            "  java -jar traffic-lab.jar                      — окно выбора компонента",
            "  java -jar traffic-lab.jar generator|receiver|both",
            "  java -jar traffic-lab.jar send --host 127.0.0.1 --port 5000 --count 1000 --size 1024 --rate 100",
            "  java -jar traffic-lab.jar recv --port 5000 [--timeout-ms 2000]");

    /** Закрытый конструктор: класс содержит только статические методы. */
    private Main() {
    }

    /**
     * Запускает программу в режиме, заданном первым аргументом.
     *
     * @param args аргументы командной строки
     */
    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler(
                (thread, error) -> LOG.error("Необработанная ошибка в потоке {}", thread.getName(), error));
        System.exit(run(args));
    }

    /**
     * Выполняет программу и возвращает код завершения вместо вызова {@link System#exit}.
     *
     * @param args аргументы командной строки
     * @return 0 — успешно, 1 — ошибка сети, 2 — ошибка в параметрах
     */
    static int run(String[] args) {
        String key = args.length > 0 ? args[0] : "";
        Optional<Mode> mode = Mode.of(key);
        if (mode.isEmpty()) {
            return usageError("Неизвестный режим «" + key + "»");
        }
        try {
            return execute(mode.get(), args);
        } catch (IllegalArgumentException e) {
            return usageError(e.getMessage());
        } catch (UnknownHostException e) {
            return networkError("Адрес получателя не найден: " + e.getMessage());
        } catch (BindException e) {
            return networkError("Порт уже занят другим приложением: " + e.getMessage());
        } catch (IOException e) {
            return networkError("Ошибка сети: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return networkError("Работа прервана");
        }
    }

    /**
     * Выполняет выбранный режим.
     *
     * @param mode режим работы
     * @param args аргументы командной строки
     * @return код завершения
     * @throws IOException          при ошибке сети
     * @throws InterruptedException если ожидание прервано
     */
    private static int execute(Mode mode, String[] args) throws IOException, InterruptedException {
        LOG.info("Запуск, режим: {}", mode.title());
        ConsoleRunner console = new ConsoleRunner(System.out);
        return switch (mode) {
            case SEND -> console.send(CliOptions.parse(args, 1));
            case RECV -> console.receive(CliOptions.parse(args, 1));
            case HELP -> printUsage();
            default -> launchGui(mode, args);
        };
    }

    /**
     * Выводит справку по запуску.
     *
     * @return код успешного завершения
     */
    private static int printUsage() {
        System.out.println(USAGE);
        return 0;
    }

    /**
     * Открывает окна графического интерфейса и ждёт их закрытия.
     *
     * @param mode оконный режим
     * @param args аргументы командной строки (кроме режима параметров быть не должно)
     * @return код успешного завершения
     * @throws IllegalArgumentException если после режима указаны параметры
     */
    private static int launchGui(Mode mode, String[] args) {
        if (args.length > 1) {
            throw new IllegalArgumentException("Режим «" + mode.key() + "» не принимает параметров");
        }
        TrafficLabApp.launch(mode.window().orElseThrow());
        return 0;
    }

    /**
     * Сообщает об ошибке в параметрах и выводит справку.
     *
     * @param message текст ошибки
     * @return код {@link #EXIT_USAGE}
     */
    private static int usageError(String message) {
        LOG.warn("Неверные параметры запуска: {}", message);
        System.err.println("Ошибка: " + message);
        System.err.println(USAGE);
        return EXIT_USAGE;
    }

    /**
     * Сообщает об ошибке сети.
     *
     * @param message текст ошибки
     * @return код {@link #EXIT_NETWORK}
     */
    private static int networkError(String message) {
        LOG.error(message);
        System.err.println("Ошибка: " + message);
        return EXIT_NETWORK;
    }
}
