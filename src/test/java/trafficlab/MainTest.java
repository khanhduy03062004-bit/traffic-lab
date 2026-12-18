package trafficlab;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.DatagramSocket;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Коды завершения программы")
class MainTest {

    @Test
    @DisplayName("справка завершается успешно")
    void helpSucceeds() {
        assertEquals(0, Main.run(new String[] {"help"}));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "неизвестный режим            | fly",
            "параметр без значения        | send --port",
            "неизвестный параметр         | send --speed 10",
            "не число                     | send --count много",
            "объём меньше заголовка       | send --size 10",
            "порт вне диапазона           | recv --port 70000",
            "нулевой таймаут              | recv --timeout-ms 0",
            "параметры у оконного режима  | both --port 5000"})
    @DisplayName("ошибка в параметрах — код 2, без аварийного завершения")
    void invalidArgumentsGiveUsageCode(String description, String commandLine) {
        assertEquals(Main.EXIT_USAGE, Main.run(commandLine.split(" ")));
    }

    @Test
    @DisplayName("ошибочный адрес получателя — код 1")
    void unknownHostGivesNetworkCode() {
        String[] args = {"send", "--host", "host..name", "--count", "1"};

        assertEquals(Main.EXIT_NETWORK, Main.run(args));
    }

    @Test
    @DisplayName("занятый порт приёмника — код 1")
    void busyPortGivesNetworkCode() throws Exception {
        try (DatagramSocket busy = new DatagramSocket(0)) {
            String[] args = {"recv", "--port", String.valueOf(busy.getLocalPort())};

            assertEquals(Main.EXIT_NETWORK, Main.run(args));
        }
    }
}
