package trafficlab;

import java.util.Arrays;
import java.util.Optional;
import trafficlab.ui.StartWindow;

/** Режим работы программы, задаётся первым аргументом командной строки. */
public enum Mode {

    /** Окно выбора компонента (без аргументов). */
    CHOOSER("", "окно выбора", StartWindow.CHOOSER),
    /** Окно генератора трафика. */
    GENERATOR("generator", "генератор", StartWindow.GENERATOR),
    /** Окно клиента (приёмника) трафика. */
    RECEIVER("receiver", "клиент", StartWindow.RECEIVER),
    /** Оба окна одновременно. */
    BOTH("both", "оба окна", StartWindow.BOTH),
    /** Консольный генератор. */
    SEND("send", "консольный генератор", null),
    /** Консольный приёмник. */
    RECV("recv", "консольный приёмник", null),
    /** Справка по запуску. */
    HELP("help", "справка", null);

    /** Аргумент командной строки. */
    private final String key;
    /** Название режима для журнала. */
    private final String title;
    /** Окна интерфейса или {@code null} для консольного режима. */
    private final StartWindow window;

    /**
     * Создаёт режим.
     *
     * @param key    аргумент командной строки
     * @param title  название для журнала
     * @param window окна графического интерфейса или {@code null} для консольных режимов
     */
    Mode(String key, String title, StartWindow window) {
        this.key = key;
        this.title = title;
        this.window = window;
    }

    /**
     * Аргумент командной строки, включающий режим.
     *
     * @return ключ режима
     */
    public String key() {
        return key;
    }

    /**
     * Название режима для журнала.
     *
     * @return название
     */
    public String title() {
        return title;
    }

    /**
     * Окна, которые открывает режим.
     *
     * @return окна для оконных режимов или пустой {@link Optional} для консольных
     */
    public Optional<StartWindow> window() {
        return Optional.ofNullable(window);
    }

    /**
     * Ищет режим по аргументу командной строки (без учёта регистра).
     *
     * @param key аргумент командной строки
     * @return режим или пустой {@link Optional}, если такого режима нет
     */
    public static Optional<Mode> of(String key) {
        String normalized = key == null ? "" : key.strip();
        return Arrays.stream(values())
                .filter(mode -> mode.key.equalsIgnoreCase(normalized))
                .findFirst();
    }
}
