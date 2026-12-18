package trafficlab;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import trafficlab.core.Validation;

/** Параметры консольного режима вида {@code --имя значение}. */
public final class CliOptions {

    /** Значения параметров по именам (без «--»). */
    private final Map<String, String> values;

    /**
     * Создаёт набор параметров.
     *
     * @param values пары «имя → значение»
     */
    private CliOptions(Map<String, String> values) {
        this.values = Collections.unmodifiableMap(values);
    }

    /**
     * Разбирает аргументы командной строки, начиная с заданной позиции.
     *
     * @param args аргументы командной строки
     * @param from индекс первого параметра (после имени режима)
     * @return разобранные параметры
     * @throws IllegalArgumentException если параметры заданы не парами «--имя значение»
     */
    public static CliOptions parse(String[] args, int from) {
        if (from > args.length || (args.length - from) % 2 != 0) {
            throw new IllegalArgumentException("Параметры задаются парами «--имя значение»");
        }
        Map<String, String> parsed = IntStream.iterate(from, i -> i < args.length, i -> i + 2)
                .boxed()
                .collect(Collectors.toMap(i -> keyOf(args[i]), i -> args[i + 1],
                        (first, second) -> second, LinkedHashMap::new));
        return new CliOptions(parsed);
    }

    /**
     * Проверяет, что заданы только известные параметры.
     *
     * @param allowed допустимые имена параметров
     * @return этот же набор параметров
     * @throws IllegalArgumentException если найден неизвестный параметр
     */
    public CliOptions requireOnly(Set<String> allowed) {
        values.keySet().stream()
                .filter(name -> !allowed.contains(name))
                .findFirst()
                .ifPresent(name -> {
                    throw new IllegalArgumentException("Неизвестный параметр --" + name);
                });
        return this;
    }

    /**
     * Текстовый параметр.
     *
     * @param name         имя параметра
     * @param defaultValue значение по умолчанию
     * @return значение параметра
     */
    public String text(String name, String defaultValue) {
        return values.getOrDefault(name, defaultValue);
    }

    /**
     * Целочисленный параметр.
     *
     * @param name         имя параметра
     * @param defaultValue значение по умолчанию
     * @return значение параметра
     * @throws IllegalArgumentException если значение не является целым числом
     */
    public int integer(String name, int defaultValue) {
        String value = values.get(name);
        return value == null ? defaultValue : Validation.parseInt(value, label(name));
    }

    /**
     * Целочисленный параметр типа {@code long}.
     *
     * @param name         имя параметра
     * @param defaultValue значение по умолчанию
     * @return значение параметра
     * @throws IllegalArgumentException если значение не является целым числом
     */
    public long longInteger(String name, long defaultValue) {
        String value = values.get(name);
        return value == null ? defaultValue : Validation.parseLong(value, label(name));
    }

    /**
     * Дробный параметр.
     *
     * @param name         имя параметра
     * @param defaultValue значение по умолчанию
     * @return значение параметра
     * @throws IllegalArgumentException если значение не является числом
     */
    public double decimal(String name, double defaultValue) {
        String value = values.get(name);
        return value == null ? defaultValue : Validation.parseDecimal(value, label(name));
    }

    /**
     * Извлекает имя параметра из аргумента вида {@code --имя}.
     *
     * @param argument аргумент командной строки
     * @return имя без «--»
     * @throws IllegalArgumentException если аргумент не начинается с «--»
     */
    private static String keyOf(String argument) {
        if (!argument.startsWith("--") || argument.length() < 3) {
            throw new IllegalArgumentException("Ожидался параметр вида --имя, получено: «" + argument + "»");
        }
        return argument.substring(2);
    }

    /**
     * Подпись параметра для сообщений об ошибках.
     *
     * @param name имя параметра
     * @return строка «Параметр --имя»
     */
    private static String label(String name) {
        return "Параметр --" + name;
    }
}
