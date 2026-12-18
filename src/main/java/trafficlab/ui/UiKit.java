package trafficlab.ui;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;

/** Общие элементы оформления окон, чтобы окна генератора и клиента выглядели одинаково. */
final class UiKit {

    /** Стиль обычной строки состояния. */
    private static final String NORMAL_STYLE = "-fx-font-weight: bold;";
    /** Стиль строки с ошибкой. */
    private static final String ERROR_STYLE = "-fx-font-weight: bold; -fx-text-fill: #c62828;";
    /** Стиль значения показателя. */
    private static final String VALUE_STYLE = "-fx-font-family: 'Monospaced'; -fx-font-weight: bold;";

    /** Закрытый конструктор: класс содержит только статические методы. */
    private UiKit() {
    }

    /**
     * Создаёт поле ввода.
     *
     * @param value   начальное значение
     * @param columns ширина поля в символах
     * @return поле ввода
     */
    static TextField textField(String value, int columns) {
        TextField field = new TextField(value);
        field.setPrefColumnCount(columns);
        return field;
    }

    /**
     * Оборачивает содержимое в несворачиваемую панель с заголовком.
     *
     * @param title   заголовок панели
     * @param content содержимое
     * @return панель
     */
    static TitledPane titled(String title, Node content) {
        TitledPane pane = new TitledPane(title, content);
        pane.setCollapsible(false);
        return pane;
    }

    /**
     * Создаёт метку для значения показателя.
     *
     * @return метка с прочерком
     */
    static Label valueLabel() {
        Label label = new Label("—");
        label.setStyle(VALUE_STYLE);
        return label;
    }

    /**
     * Выделяет метку как сообщение об ошибке.
     *
     * @param label метка
     */
    static void markError(Label label) {
        label.setStyle(ERROR_STYLE);
    }

    /**
     * Возвращает метке обычный вид.
     *
     * @param label метка
     */
    static void markNormal(Label label) {
        label.setStyle(NORMAL_STYLE);
    }
}
