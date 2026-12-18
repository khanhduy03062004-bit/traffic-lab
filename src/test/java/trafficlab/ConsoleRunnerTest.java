package trafficlab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.DatagramSocket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@DisplayName("Консольный режим")
class ConsoleRunnerTest {

    @Test
    @Timeout(20)
    @DisplayName("send и recv: 20 пакетов приняты без потерь, отчёт выведен")
    void sendAndReceiveFromConsole() throws Exception {
        int port = freePort();
        ByteArrayOutputStream receiverOutput = new ByteArrayOutputStream();
        ByteArrayOutputStream senderOutput = new ByteArrayOutputStream();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Callable<Integer> receive = () -> new ConsoleRunner(printStream(receiverOutput)).receive(
                    CliOptions.parse(new String[] {"--port", String.valueOf(port), "--timeout-ms", "500"}, 0));
            Future<Integer> receiver = executor.submit(receive);
            assertTrue(awaitText(receiverOutput, "Ожидание пакетов"), "приёмник не запустился");

            int sendCode = new ConsoleRunner(printStream(senderOutput)).send(CliOptions.parse(new String[] {
                "--port", String.valueOf(port), "--count", "20", "--size", "200", "--rate", "1000"}, 0));

            assertEquals(0, sendCode);
            assertEquals(0, receiver.get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
        String sent = senderOutput.toString(StandardCharsets.UTF_8);
        String received = receiverOutput.toString(StandardCharsets.UTF_8);
        assertTrue(sent.contains("Готово: отправлено 20 из 20 пакетов"), sent);
        assertTrue(received.contains("Принято: 20 из 20  (4000 байт), потеряно: 0  (0,00 %)"), received);
    }

    /**
     * Ждёт появления текста в выводе не дольше 5 секунд.
     *
     * @param output вывод
     * @param text   ожидаемый текст
     * @return появился ли текст
     * @throws InterruptedException если ожидание прервано
     */
    private static boolean awaitText(ByteArrayOutputStream output, String text) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!output.toString(StandardCharsets.UTF_8).contains(text)) {
            if (System.nanoTime() > deadline) {
                return false;
            }
            Thread.sleep(20);
        }
        return true;
    }

    /**
     * Находит свободный UDP-порт.
     *
     * @return номер порта
     * @throws Exception если порт не удалось открыть
     */
    private static int freePort() throws Exception {
        try (DatagramSocket socket = new DatagramSocket(0)) {
            return socket.getLocalPort();
        }
    }

    /**
     * Поток вывода в память в кодировке UTF-8.
     *
     * @param target буфер
     * @return поток вывода
     */
    private static PrintStream printStream(ByteArrayOutputStream target) {
        return new PrintStream(target, true, StandardCharsets.UTF_8);
    }
}
