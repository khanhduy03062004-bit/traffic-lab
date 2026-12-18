package trafficlab.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Проверка вводимых значений")
class ValidationTest {

    @Test
    @DisplayName("пробелы вокруг и внутри числа допускаются")
    void parsesIntegerWithSpaces() {
        assertEquals(10_000, Validation.parseInt("  10 000 ", "Количество"));
        assertEquals(1_500, Validation.parseInt("1 500", "Количество"));
    }

    @Test
    @DisplayName("дробное число можно ввести через запятую")
    void parsesDecimalWithComma() {
        assertEquals(2.5, Validation.parseDecimal("2,5", "Частота"));
        assertEquals(100.0, Validation.parseDecimal("100", "Частота"));
    }

    @Test
    @DisplayName("не число — понятное сообщение с введённым текстом")
    void reportsNotANumber() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> Validation.parseInt("abc", "UDP-порт"));

        assertEquals("UDP-порт: ожидается целое число, введено «abc»", error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "12.5", "99999999999"})
    @DisplayName("пустое, дробное и слишком большое целое отклоняются")
    void rejectsBadIntegers(String text) {
        assertThrows(IllegalArgumentException.class, () -> Validation.parseInt(text, "Количество"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"NaN", "Infinity", "-Infinity", "1e400", "сто"})
    @DisplayName("бесконечность, NaN и текст вместо частоты отклоняются")
    void rejectsBadDecimals(String text) {
        assertThrows(IllegalArgumentException.class, () -> Validation.parseDecimal(text, "Частота"));
    }

    @Test
    @DisplayName("границы диапазона портов 1..65535")
    void checksPortRange() {
        assertEquals(1, Validation.requirePort(1));
        assertEquals(65_535, Validation.requirePort(65_535));
        assertThrows(IllegalArgumentException.class, () -> Validation.requirePort(0));
        assertThrows(IllegalArgumentException.class, () -> Validation.requirePort(65_536));
    }

    @Test
    @DisplayName("большие целые разбираются как long")
    void parsesLong() {
        assertEquals(5_000_000_000L, Validation.parseLong("5000000000", "Таймаут"));
        assertThrows(IllegalArgumentException.class, () -> Validation.parseLong("5 с", "Таймаут"));
    }
}
