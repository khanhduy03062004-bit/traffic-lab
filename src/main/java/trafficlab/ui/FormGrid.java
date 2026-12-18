package trafficlab.ui;

import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;

/** Построитель таблицы «подпись — значение» для форм и показателей. */
final class FormGrid {

    /** Таблица элементов. */
    private final GridPane grid = new GridPane();
    /** Выравнивание подписей. */
    private final HPos captionAlignment;
    /** Число добавленных строк. */
    private int rows;

    /**
     * Создаёт пустую таблицу.
     *
     * @param captionAlignment выравнивание подписей в первом столбце
     */
    FormGrid(HPos captionAlignment) {
        this.captionAlignment = captionAlignment;
        grid.setHgap(10);
        grid.setVgap(6);
        grid.setPadding(new Insets(4));
    }

    /**
     * Добавляет строку таблицы.
     *
     * @param caption подпись
     * @param value   элемент значения (поле ввода или метка)
     * @return этот же построитель
     */
    FormGrid row(String caption, Node value) {
        Label label = new Label(caption);
        GridPane.setHalignment(label, captionAlignment);
        GridPane.setHgrow(value, Priority.ALWAYS);
        grid.addRow(rows++, label, value);
        return this;
    }

    /**
     * Возвращает построенную таблицу.
     *
     * @return таблица
     */
    GridPane build() {
        return grid;
    }
}
