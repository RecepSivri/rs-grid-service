package com.rs.gridservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rs.gridservice.exception.InvalidCollectionException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** RequestDraftSanitizerTest'in kapsamadigi dallar: ic ice gizli yapilar, govde bicimleri, bos degerler, derinlik siniri. */
class RequestDraftSanitizerGapsTest {

    private static final String MASK = RequestDraftSanitizer.MASK;

    private final ObjectMapper mapper = new ObjectMapper();
    private final RequestDraftSanitizer sanitizer = new RequestDraftSanitizer(mapper);

    private JsonNode run(String json) throws Exception {
        return mapper.readTree(sanitizer.sanitize(json));
    }

    @Test
    void masksEverythingInsideASensitiveObjectOrArray() throws Exception {
        JsonNode out = run("{\"password\":{\"a\":\"x\",\"b\":{\"c\":\"y\"},\"n\":1,\"keep\":\"{{v}}\"},"
                + "\"tokens\":[\"p\",{\"q\":\"r\"},\"{{t}}\"]}");

        assertThat(out.at("/password/a").asText()).isEqualTo(MASK);
        assertThat(out.at("/password/b/c").asText()).isEqualTo(MASK);
        assertThat(out.at("/password/n").asInt()).isEqualTo(1);
        assertThat(out.at("/password/keep").asText()).isEqualTo("{{v}}");
        assertThat(out.at("/tokens/0").asText()).isEqualTo(MASK);
        assertThat(out.at("/tokens/1/q").asText()).isEqualTo(MASK);
        assertThat(out.at("/tokens/2").asText()).isEqualTo("{{t}}");
    }

    @Test
    void masksBooleanSecretsAndLeavesNullSecretsAlone() throws Exception {
        JsonNode out = run("{\"secret\":true,\"token\":null}");

        assertThat(out.get("secret").asText()).isEqualTo(MASK);
        assertThat(out.get("token").isNull()).isTrue();
    }

    @Test
    void pairWithSensitiveKeyButNoValueIsLeftAlone() throws Exception {
        JsonNode out = run("{\"headers\":[{\"key\":\"Authorization\"}]}");

        assertThat(out.at("/headers/0/key").asText()).isEqualTo("Authorization");
        assertThat(out.at("/headers/0").has("value")).isFalse();
    }

    @Test
    void pairWithSensitiveKeyAndNullValueKeepsTheNull() throws Exception {
        JsonNode out = run("{\"headers\":[{\"key\":\"Authorization\",\"value\":null}]}");

        assertThat(out.at("/headers/0/value").isNull()).isTrue();
    }

    @Test
    void nonTextKeyFallsBackToName() throws Exception {
        JsonNode out = run("{\"headers\":[{\"key\":5,\"name\":\"Authorization\",\"value\":\"abc\"}]}");

        assertThat(out.at("/headers/0/value").asText()).isEqualTo(MASK);
    }

    @Test
    void rejectsEmptyPayload() {
        assertThatThrownBy(() -> sanitizer.sanitize("")).isInstanceOf(InvalidCollectionException.class);
    }

    @Test
    void rejectsTooDeeplyNestedPayload() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 45; i++) {
            sb.append("{\"a\":");
        }
        sb.append("1");
        for (int i = 0; i < 45; i++) {
            sb.append("}");
        }
        assertThatThrownBy(() -> sanitizer.sanitize(sb.toString()))
                .isInstanceOf(InvalidCollectionException.class)
                .hasMessageContaining("derin");
    }

    @Test
    void maskedBodyHandlesJsonArraysAndBrokenJson() throws Exception {
        JsonNode array = run("{\"body\":\"[{\\\"password\\\":\\\"x\\\"}]\"}");
        assertThat(array.get("body").asText()).isEqualTo("[{\"password\":\"" + MASK + "\"}]");

        JsonNode broken = run("{\"body\":\"{not json\"}");
        assertThat(broken.get("body").asText()).isEqualTo("{not json");
    }

    @Test
    void maskedBodyLeavesXmlAndPlainTextAlone() throws Exception {
        JsonNode xml = run("{\"body\":\"<a x=\\\"1\\\"><password>p</password></a>\"}");
        assertThat(xml.get("body").asText()).isEqualTo("<a x=\"1\"><password>p</password></a>");

        JsonNode text = run("{\"body\":\"just some text\"}");
        assertThat(text.get("body").asText()).isEqualTo("just some text");
    }

    @Test
    void emptySecretValuesInFormBodiesAndQueriesStayEmpty() throws Exception {
        JsonNode form = run("{\"body\":\"a=1&token=&password=p\"}");
        assertThat(form.get("body").asText()).isEqualTo("a=1&token=&password=" + MASK);

        JsonNode url = run("{\"url\":\"http://h/x?token=&page=1\"}");
        assertThat(url.get("url").asText()).isEqualTo("http://h/x?token=&page=1");
    }

    @Test
    void addressLikeKeysAreNeverSecrets() {
        assertThat(RequestDraftSanitizer.isSensitiveKey("redirectUri")).isFalse();
        assertThat(RequestDraftSanitizer.isSensitiveKey("tokenUrl")).isFalse();
        assertThat(RequestDraftSanitizer.isSensitiveKey("tokenUri")).isFalse();
        assertThat(RequestDraftSanitizer.isSensitiveKey(null)).isFalse();
        assertThat(RequestDraftSanitizer.isSensitiveKey("accessToken")).isTrue();
    }
}
