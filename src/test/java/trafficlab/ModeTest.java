package trafficlab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import trafficlab.ui.StartWindow;

@DisplayName("Режимы запуска")
class ModeTest {

    @Test
    @DisplayName("режим ищется без учёта регистра и пробелов")
    void findsModeIgnoringCase() {
        assertEquals(Optional.of(Mode.BOTH), Mode.of(" Both "));
        assertEquals(Optional.of(Mode.SEND), Mode.of("SEND"));
    }

    @Test
    @DisplayName("без аргумента открывается окно выбора")
    void emptyKeyMeansChooser() {
        assertEquals(Optional.of(Mode.CHOOSER), Mode.of(""));
        assertEquals(Optional.of(Mode.CHOOSER), Mode.of(null));
    }

    @Test
    @DisplayName("неизвестный режим не находится")
    void unknownModeIsEmpty() {
        assertTrue(Mode.of("fly").isEmpty());
    }

    @ParameterizedTest
    @EnumSource(value = Mode.class, names = {"SEND", "RECV", "HELP"})
    @DisplayName("консольные режимы не открывают окон")
    void consoleModesHaveNoWindow(Mode mode) {
        assertTrue(mode.window().isEmpty());
    }

    @Test
    @DisplayName("оконный режим знает свои окна")
    void guiModeKnowsItsWindow() {
        assertEquals(Optional.of(StartWindow.BOTH), Mode.BOTH.window());
        assertEquals(Optional.of(StartWindow.RECEIVER), Mode.RECEIVER.window());
    }
}
