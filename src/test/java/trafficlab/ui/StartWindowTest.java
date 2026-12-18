package trafficlab.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Выбор окон при запуске интерфейса")
class StartWindowTest {

    @Test
    @DisplayName("окно находится по имени")
    void findsWindowByName() {
        assertEquals(StartWindow.BOTH, StartWindow.fromName("BOTH"));
        assertEquals(StartWindow.GENERATOR, StartWindow.fromName("GENERATOR"));
    }

    @Test
    @DisplayName("неизвестное имя означает окно выбора")
    void unknownNameMeansChooser() {
        assertEquals(StartWindow.CHOOSER, StartWindow.fromName("nonsense"));
        assertEquals(StartWindow.CHOOSER, StartWindow.fromName(null));
    }
}
