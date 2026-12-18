package trafficlab.core;

/**
 * Общие проверки и разбор чисел, введённых пользователем.
 * Используются генератором, приёмником, консольным режимом и графическим интерфейсом.
 */
public final class Validation {

    /** Наименьший допустимый номер порта. */
    public static final int MIN_PORT = 1;
    /** Наибольший допустимый номер порта. */
    public static final int MAX_PORT = 65_535;

    /** Закрытый конструктор: класс содержит только статические методы. */
    private Validation() {
    }

    /**
     * Проверяет, что значение лежит в диапазоне {@code [min, max]}.
     *
     * @param value   проверяемое значение
     * @param min     нижняя граница (включительно)
     * @param max     верхняя граница (включительно)
     * @param message текст ошибки
     * @return то же значение, если оно допустимо
     * @throws IllegalArgumentException если значение вне диапазона
     */
    public static int requireRange(int value, int min, int max, String message) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(message);
        }
        return value;
    }

    /**
     * Проверяет номер UDP-порта.
     *
     * @param port номер порта
     * @return тот же номер порта
     * @throws IllegalArgumentException если порт вне диапазона 1..65535
     */
    public static int requirePort(int port) {
        return requireRange(port, MIN_PORT, MAX_PORT, "Порт должен быть в диапазоне 1..65535");
    }

    /**
     * Разбирает целое число из текста.
     *
     * @param text текст, введённый пользователем
     * @param what название поля или параметра для сообщения об ошибке
     * @return число
     * @throws IllegalArgumentException если текст не является целым числом
     */
    public static int parseInt(String text, String what) {
        try {
            return Integer.parseInt(normalize(text));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(notNumber(what, text, "целое число"), e);
        }
    }

    /**
     * Разбирает целое число типа {@code long} из текста.
     *
     * @param text текст, введённый пользователем
     * @param what название поля или параметра для сообщения об ошибке
     * @return число
     * @throws IllegalArgumentException если текст не является целым числом
     */
    public static long parseLong(String text, String what) {
        try {
            return Long.parseLong(normalize(text));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(notNumber(what, text, "целое число"), e);
        }
    }

    /**
     * Разбирает дробное число; допускается десятичная запятая.
     *
     * @param text текст, введённый пользователем
     * @param what название поля или параметра для сообщения об ошибке
     * @return конечное число
     * @throws IllegalArgumentException если текст не является конечным числом
     */
    public static double parseDecimal(String text, String what) {
        double value;
        try {
            value = Double.parseDouble(normalize(text).replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(notNumber(what, text, "число"), e);
        }
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(notNumber(what, text, "конечное число"));
        }
        return value;
    }

    /**
     * Формирует сообщение об ошибочном числе.
     *
     * @param what     название поля или параметра
     * @param text     введённый текст
     * @param expected что ожидалось («целое число», «число»)
     * @return текст сообщения
     */
    private static String notNumber(String what, String text, String expected) {
        return what + ": ожидается " + expected + ", введено «" + text + "»";
    }

    /**
     * Убирает пробелы по краям и пробелы-разделители разрядов («10 000» → «10000»).
     *
     * @param text исходный текст (может быть {@code null})
     * @return нормализованный текст
     */
    private static String normalize(String text) {
        return text == null ? "" : text.strip().replace(" ", "").replace(" ", "");
    }
}
