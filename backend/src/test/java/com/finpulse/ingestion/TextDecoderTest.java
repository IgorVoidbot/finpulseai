package com.finpulse.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class TextDecoderTest {

    @Test
    void stripsUtf8Bom() {
        byte[] body = "Descrição".getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[body.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(body, 0, withBom, 3, body.length);
        assertThat(TextDecoder.decode(withBom)).isEqualTo("Descrição");
    }

    @Test
    void fallsBackToWindows1252ForInvalidUtf8() {
        byte[] cp1252 = "Pão – açúcar".getBytes(Charset.forName("windows-1252"));
        assertThat(TextDecoder.decode(cp1252)).isEqualTo("Pão – açúcar");
    }

    @Test
    void decodesPlainUtf8() {
        assertThat(TextDecoder.decode("São Paulo".getBytes(StandardCharsets.UTF_8))).isEqualTo("São Paulo");
    }
}
