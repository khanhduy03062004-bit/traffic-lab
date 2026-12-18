package trafficlab.ui;

import java.util.Arrays;

/** Окна, которые открываются при запуске графического интерфейса. */
public enum StartWindow {

    /** Окно выбора компонента. */
    CHOOSER,
    /** Окно генератора. */
    GENERATOR,
    /** Окно клиента (приёмника). */
    RECEIVER,
    /** Оба окна рядом. */
    BOTH;

    /**
     * Находит окно по имени константы; неизвестное имя означает окно выбора.
     *
     * @param name имя константы, переданное как параметр JavaFX-приложения
     * @return окно для открытия
     */
    static StartWindow fromName(String name) {
        return Arrays.stream(values())
                .filter(window -> window.name().equals(name))
                .findFirst()
                .orElse(CHOOSER);
    }
}
