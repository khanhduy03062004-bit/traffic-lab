package trafficlab;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Параметры командной строки")
class CliOptionsTest {

    @Test
    @DisplayName("значения читаются, отсутствующие берутся по умолчанию")
    void readsValuesAndDefaults() {
        CliOptions options = CliOptions.parse(new String[] {"send", "--port", "6000", "--rate", "2,5"}, 1);

        assertAll(
                () -> assertEquals(6000, options.integer("port", 5000)),
                () -> assertEquals(2.5, options.decimal("rate", 100)),
                () -> assertEquals(1000, options.integer("count", 1000)),
                () -> assertEquals("127.0.0.1", options.text("host", "127.0.0.1")));
    }

    @Test
    @DisplayName("повторный параметр: действует последнее значение")
    void lastValueWins() {
        CliOptions options = CliOptions.parse(new String[] {"--port", "1", "--port", "2"}, 0);

        assertEquals(2, options.integer("port", 5000));
    }

    @Test
    @DisplayName("параметр без значения отклоняется")
    void rejectsOddArguments() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> CliOptions.parse(new String[] {"send", "--port"}, 1));

        assertEquals("Параметры задаются парами «--имя значение»", error.getMessage());
    }

    @Test
    @DisplayName("имя параметра без «--» отклоняется")
    void rejectsNameWithoutDashes() {
        assertThrows(IllegalArgumentException.class, () -> CliOptions.parse(new String[] {"port", "5000"}, 0));
        assertThrows(IllegalArgumentException.class, () -> CliOptions.parse(new String[] {"--", "5000"}, 0));
    }

    @Test
    @DisplayName("неизвестный параметр отклоняется")
    void rejectsUnknownOption() {
        CliOptions options = CliOptions.parse(new String[] {"--speed", "10"}, 0);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> options.requireOnly(Set.of("rate")));
        assertEquals("Неизвестный параметр --speed", error.getMessage());
    }

    @Test
    @DisplayName("нечисловое значение отклоняется с именем параметра")
    void rejectsNotANumber() {
        CliOptions options = CliOptions.parse(new String[] {"--port", "abc"}, 0);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> options.integer("port", 5000));
        assertEquals("Параметр --port: ожидается целое число, введено «abc»", error.getMessage());
    }
}
