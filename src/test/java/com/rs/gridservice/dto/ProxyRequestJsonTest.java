package com.rs.gridservice.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Cok kuruculu record'un JSON'dan dogru (kanonik) kurucuyla uretildigini kanitlar: bodyBase64 kaybolmamali. */
class ProxyRequestJsonTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void deserializesBodyBase64() throws Exception {
        ProxyRequest r = mapper.readValue(
                "{\"method\":\"POST\",\"url\":\"https://h.io/up\",\"headers\":{\"Content-Type\":\"multipart/form-data; boundary=x\"},\"bodyBase64\":\"AAEC\"}",
                ProxyRequest.class);
        assertEquals("POST", r.method());
        assertEquals("AAEC", r.bodyBase64());
        assertNull(r.body());
        assertEquals("multipart/form-data; boundary=x", r.headers().get("Content-Type"));
    }

    @Test
    void deserializesTextBody() throws Exception {
        ProxyRequest r = mapper.readValue("{\"method\":\"POST\",\"url\":\"https://h.io\",\"body\":\"{}\"}", ProxyRequest.class);
        assertEquals("{}", r.body());
        assertNull(r.bodyBase64());
    }
}
