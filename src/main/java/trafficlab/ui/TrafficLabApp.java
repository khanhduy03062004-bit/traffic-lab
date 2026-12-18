package trafficlab.ui;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** JavaFX-приложение: окно выбора компонента, окно генератора и окно клиента. */
public final class TrafficLabApp extends Application {

    /** Журнал приложения. */
    private static final Logger LOG = LogManager.getLogger(TrafficLabApp.class);
    /** Отступ от края экрана и между окнами, пикселей. */
    private static final double GAP = 24;

    /** Создаётся платформой JavaFX при запуске приложения. */
    public TrafficLabApp() {
        // Окна строятся в методе start.
    }

    /**
     * Запускает графический интерфейс и ждёт закрытия всех окон.
     *
     * @param window окно, которое нужно открыть при запуске
     */
    public static void launch(StartWindow window) {
        Application.launch(TrafficLabApp.class, window.name());
    }

    /**
     * Открывает окна, заданные параметром запуска.
     *
     * @param primaryStage главное окно, созданное JavaFX
     */
    @Override
    public void start(Stage primaryStage) {
        StartWindow window = getParameters().getRaw().stream()
                .findFirst()
                .map(StartWindow::fromName)
                .orElse(StartWindow.CHOOSER);
        LOG.info("Графический интерфейс запущен: {}", window);
        openWindows(window, primaryStage);
    }

    /**
     * Открывает окна заданного вида.
     *
     * @param window вид окон
     * @param stage  окно, в котором показать первый компонент
     */
    private void openWindows(StartWindow window, Stage stage) {
        switch (window) {
            case GENERATOR -> GeneratorView.open(stage);
            case RECEIVER -> ReceiverView.open(stage);
            case BOTH -> openSideBySide(stage, new Stage());
            default -> showChooser(stage);
        }
    }

    /**
     * Открывает окно генератора слева и окно клиента справа от него.
     *
     * @param generatorStage окно для генератора
     * @param receiverStage  окно для клиента
     */
    private void openSideBySide(Stage generatorStage, Stage receiverStage) {
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        GeneratorView.open(generatorStage);
        generatorStage.setX(screen.getMinX() + GAP);
        generatorStage.setY(screen.getMinY() + GAP);
        ReceiverView.open(receiverStage);
        receiverStage.setX(generatorStage.getX() + generatorStage.getWidth() + GAP);
        receiverStage.setY(generatorStage.getY());
    }

    /**
     * Показывает окно выбора компонента.
     *
     * @param stage окно для выбора
     */
    private void showChooser(Stage stage) {
        HBox buttons = new HBox(10,
                chooserButton("Оба окна", StartWindow.BOTH, stage),
                chooserButton("Клиент (приёмник)", StartWindow.RECEIVER, stage),
                chooserButton("Генератор", StartWindow.GENERATOR, stage));
        VBox root = new VBox(14, new Label("Какой компонент запустить?"), buttons);
        root.setPadding(new Insets(18));
        stage.setTitle("Тестирование сетевой нагрузки");
        stage.setScene(new Scene(root));
        stage.show();
    }

    /**
     * Создаёт кнопку окна выбора.
     *
     * @param text    надпись кнопки
     * @param window  окна, которые открывает кнопка
     * @param chooser окно выбора, которое закрывается после нажатия
     * @return кнопка
     */
    private Button chooserButton(String text, StartWindow window, Stage chooser) {
        Button button = new Button(text);
        button.setDefaultButton(window == StartWindow.BOTH);
        button.setOnAction(event -> {
            LOG.info("Выбран компонент: {}", text);
            openWindows(window, new Stage());
            chooser.close();
        });
        return button;
    }
}
