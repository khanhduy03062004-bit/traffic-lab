package trafficlab.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Пакет: запись и разбор заголовка")
class PacketTest {

    @Test
    @DisplayName("заголовок записывается и читается без искажений")
    void headerRoundTrip() {
        byte[] buffer = Packet.newBuffer(100);
        Packet.writeHeader(buffer, 42, 7, 10, 123_456L);

        Packet packet = Packet.parse(buffer, 100).orElseThrow();

        assertEquals(new Packet(42, 7, 10, 123_456L, 100), packet);
    }

    @Test
    @DisplayName("полезная нагрузка заполняется после заголовка")
    void payloadFollowsHeader() {
        byte[] buffer = Packet.newBuffer(Packet.HEADER_SIZE + 3);

        assertEquals((byte) Packet.HEADER_SIZE, buffer[Packet.HEADER_SIZE]);
        assertEquals((byte) (Packet.HEADER_SIZE + 2), buffer[Packet.HEADER_SIZE + 2]);
    }

    @Test
    @DisplayName("датаграмма короче заголовка отбрасывается")
    void rejectsShortDatagram() {
        assertTrue(Packet.parse(new byte[10], 10).isEmpty());
    }

    @Test
    @DisplayName("датаграмма с чужой сигнатурой отбрасывается")
    void rejectsForeignMagic() {
        assertTrue(Packet.parse(new byte[64], 64).isEmpty());
    }

    @Test
    @DisplayName("длина больше буфера отбрасывается")
    void rejectsLengthBeyondBuffer() {
        assertTrue(Packet.parse(new byte[30], 100).isEmpty());
    }

    @Test
    @DisplayName("пустой буфер отбрасывается")
    void rejectsNullBuffer() {
        assertTrue(Packet.parse(null, 0).isEmpty());
    }

    @ParameterizedTest(name = "seq={0}, total={1}")
    @CsvSource({"10, 10", "-1, 10", "0, 0", "0, 10000001", "0, 2147483647"})
    @DisplayName("несогласованные номер и количество пакетов отбрасываются")
    void rejectsInconsistentHeader(int seq, int total) {
        byte[] buffer = Packet.newBuffer(64);
        Packet.writeHeader(buffer, 1, seq, total, 0);

        assertTrue(Packet.parse(buffer, 64).isEmpty());
    }
}
