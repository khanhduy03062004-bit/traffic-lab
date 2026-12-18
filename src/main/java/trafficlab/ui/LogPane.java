package trafficlab.ui;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import javafx.scene.Node;
import javafx.scene.control.TextArea;
import org.apache.logging.log4j.Logger;

/** Журнал событий в нижней части окна; важные события дублируются в журнал log4j. */
final class LogPane {

    /** Формат времени в начале строки журнала. */
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    /** Текстовая область журнала. */
    private final TextArea area = new TextArea();
    /** Журнал log4j, в который дублируются события. */
    private final Logger logger;

    /**
     * Создаёт журнал окна.
     *
     * @param logger журнал log4j, в который дублируются события
     * @param rows   высота журнала в строках
     */
    LogPane(Logger logger, int rows) {
        this.logger = logger;
        area.setEditable(false);
        area.setWrapText(true);
        area.setPrefRowCount(rows);
        area.setPrefColumnCount(58);
        area.setStyle("-fx-font-family: 'Monospaced'; -fx-font-size: 12px;");
    }

    /**
     * Элемент интерфейса журнала.
     *
     * @return текстовая область
     */
    Node node() {
        return area;
    }

    /**
     * Добавляет строку только в окно (событие уже записано в журнал другим классом).
     *
     * @param message текст события
     */
    void append(String message) {
        area.appendText(LocalTime.now().format(TIME) + "  " + message + "\n");
        area.setScrollTop(Double.MAX_VALUE);
    }

    /**
     * Добавляет строку в окно и записывает её в журнал log4j с уровнем INFO.
     *
     * @param message текст события
     */
    void info(String message) {
        logger.info(message);
        append(message);
    }

    /**
     * Добавляет сообщение об ошибке в окно и записывает его в журнал log4j с уровнем WARN.
     *
     * @param message текст ошибки
     */
    void warn(String message) {
        logger.warn(message);
        append("Ошибка: " + message);
    }
}
