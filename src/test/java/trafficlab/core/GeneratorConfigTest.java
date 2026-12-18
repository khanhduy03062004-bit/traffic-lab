package trafficlab.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import trafficlab.core.TrafficGenerator.Config;
import trafficlab.core.TrafficGenerator.Progress;

@DisplayName("Параметры генератора")
class GeneratorConfigTest {

    @Test
    @DisplayName("корректные параметры принимаются, оценка нагрузки верна")
    void acceptsValidConfig() {
        Config config = new Config(" 127.0.0.1 ", 5000, 1000, 1024, 100);

        assertAll(
                () -> assertEquals("127.0.0.1", config.host()),
                () -> assertEquals(0.8192, config.expectedMbps(), 1e-12),
                () -> assertEquals(10.0, config.expectedSeconds(), 1e-12));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = ';', value = {
            "пустой адрес;          '';        5000;  10; 100;   50;  адрес получателя",
            "порт 0;                127.0.0.1; 0;     10; 100;   50;  Порт",
            "порт 70000;            127.0.0.1; 70000; 10; 100;   50;  Порт",
            "ноль пакетов;          127.0.0.1; 5000;  0;  100;   50;  Количество пакетов",
            "объём меньше 28 байт;  127.0.0.1; 5000;  10; 10;    50;  Объём пакета",
            "объём больше 65507;    127.0.0.1; 5000;  10; 70000; 50;  Объём пакета",
            "частота 0;             127.0.0.1; 5000;  10; 100;   0;   Частота",
            "отрицательная частота; 127.0.0.1; 5000;  10; 100;   -5;  Частота",
            "частота NaN;           127.0.0.1; 5000;  10; 100;   NaN; Частота",
            "частота выше 1000000;  127.0.0.1; 5000;  10; 100;   2e6; Частота"})
    @DisplayName("ошибочные параметры отклоняются с понятной причиной")
    void rejectsInvalidConfig(String description, String host, int port, int count, int size, double rate,
                              String reason) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new Config(host, port, count, size, rate));

        assertTrue(error.getMessage().contains(reason), error.getMessage());
    }

    @Test
    @DisplayName("ход отправки: доля, скорость и признак завершения")
    void progressFigures() {
        Progress half = new Progress(50, 100, 50 * 1000, 0.5);
        Progress done = new Progress(100, 100, 100 * 1000, 1.0);

        assertAll(
                () -> assertEquals(0.5, half.fraction(), 1e-12),
                () -> assertEquals(100.0, half.ratePps(), 1e-9),
                () -> assertEquals(0.8, half.rateMbps(), 1e-9),
                () -> assertFalse(half.completed()),
                () -> assertTrue(done.completed()));
    }
}
