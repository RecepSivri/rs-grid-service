package com.rs.gridservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rs.gridservice.exception.InvalidCollectionException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestDraftSanitizerTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final RequestDraftSanitizer sanitizer = new RequestDraftSanitizer(mapper);

    private JsonNode run(String json) throws Exception {
        return mapper.readTree(sanitizer.sanitize(json));
    }

    @Test
    void masksSensitiveHeaderPairsButKeepsOthers() throws Exception {
        JsonNode out = run("{\"headers\":[{\"key\":\"Authorization\",\"value\":\"Bearer abc.def\"},{\"key\":\"Accept\",\"value\":\"json\"},{\"name\":\"X-Api-Key\",\"value\":\"k123\"}]}");
        assertThat(out.at("/headers/0/value").asText()).isEqualTo(RequestDraftSanitizer.MASK);
        assertThat(out.at("/headers/1/value").asText()).isEqualTo("json");
        assertThat(out.at("/headers/2/value").asText()).isEqualTo(RequestDraftSanitizer.MASK);
    }

    @Test
    void masksHeaderObjectKeysAndAuthBlock() throws Exception {
        JsonNode out = run("{\"headers\":{\"Cookie\":\"sid=1\",\"Accept\":\"x\"},\"auth\":{\"type\":\"bearer\",\"token\":\"secretvalue\",\"nested\":{\"password\":\"p\"}}}");
        assertThat(out.at("/headers/Cookie").asText()).isEqualTo(RequestDraftSanitizer.MASK);
        assertThat(out.at("/headers/Accept").asText()).isEqualTo("x");
        assertThat(out.at("/auth/token").asText()).isEqualTo(RequestDraftSanitizer.MASK);
        assertThat(out.at("/auth/nested/password").asText()).isEqualTo(RequestDraftSanitizer.MASK);
        assertThat(out.at("/auth/type").asText()).isEqualTo("bearer");
    }

    @Test
    void keepsVariableReferencesAndEmptyValues() throws Exception {
        JsonNode out = run("{\"auth\":{\"token\":\"{{accessToken}}\",\"password\":\"\"},\"headers\":[{\"key\":\"Authorization\",\"value\":\"Bearer {{tok}}\"}]}");
        assertThat(out.at("/auth/token").asText()).isEqualTo("{{accessToken}}");
        assertThat(out.at("/auth/password").asText()).isEmpty();
        assertThat(out.at("/headers/0/value").asText()).isEqualTo("Bearer {{tok}}");
    }

    @Test
    void masksSecretQueryParamsInUrl() throws Exception {
        JsonNode out = run("{\"url\":\"http://h/x?page=1&access_token=abc&api_key={{k}}&sig=zz\"}");
        assertThat(out.get("url").asText()).isEqualTo("http://h/x?page=1&access_token=" + RequestDraftSanitizer.MASK + "&api_key={{k}}&sig=" + RequestDraftSanitizer.MASK);
    }

    @Test
    void keepsOauthTokenUrlAndMasksQueryInPathAndUserinfo() throws Exception {
        JsonNode out = run("{\"auth\":{\"tokenUrl\":\"https://idp/token\",\"clientSecret\":\"s\"},\"path\":\"https://u:pw@h/x?access_token=abc#access_token=zz\"}");
        assertThat(out.at("/auth/tokenUrl").asText()).isEqualTo("https://idp/token");
        assertThat(out.at("/auth/clientSecret").asText()).isEqualTo(RequestDraftSanitizer.MASK);
        assertThat(out.get("path").asText()).isEqualTo("https://u:" + RequestDraftSanitizer.MASK + "@h/x?access_token=" + RequestDraftSanitizer.MASK + "#access_token=" + RequestDraftSanitizer.MASK);
    }

    @Test
    void masksApiKeyNamesAndNonTextSecretsButNotLabelFields() throws Exception {
        JsonNode out = run("{\"params\":[{\"key\":\"api_key\",\"value\":\"abc\"},{\"key\":\"page\",\"value\":\"1\"}],\"headers\":[{\"key\":\"Ocp-Apim-Subscription-Key\",\"value\":\"k\"}],\"auth\":{\"password\":123456}}");
        assertThat(out.at("/params/0/value").asText()).isEqualTo(RequestDraftSanitizer.MASK);
        assertThat(out.at("/params/0/key").asText()).isEqualTo("api_key");
        assertThat(out.at("/params/1/value").asText()).isEqualTo("1");
        assertThat(out.at("/headers/0/value").asText()).isEqualTo(RequestDraftSanitizer.MASK);
        assertThat(out.at("/auth/password").asText()).isEqualTo(RequestDraftSanitizer.MASK);
    }

    @Test
    void masksSecretsInsideJsonAndUrlencodedBodies() throws Exception {
        JsonNode json = run("{\"body\":\"{\\\"username\\\":\\\"ada\\\",\\\"password\\\":\\\"p\\\"}\"}");
        assertThat(json.get("body").asText()).contains("\"username\":\"ada\"").contains("\"password\":\"" + RequestDraftSanitizer.MASK + "\"");
        JsonNode form = run("{\"body\":\"grant_type=password&password=p&client_secret={{cs}}&a=1\"}");
        assertThat(form.get("body").asText()).isEqualTo("grant_type=password&password=" + RequestDraftSanitizer.MASK + "&client_secret={{cs}}&a=1");
        JsonNode plain = run("{\"body\":\"hello world\"}");
        assertThat(plain.get("body").asText()).isEqualTo("hello world");
    }

    @Test
    void rejectsInvalidOrNonObjectJson() {
        assertThatThrownBy(() -> sanitizer.sanitize("{bad")).isInstanceOf(InvalidCollectionException.class);
        assertThatThrownBy(() -> sanitizer.sanitize("[1]")).isInstanceOf(InvalidCollectionException.class);
    }

    @Test
    void sensitiveKeyDetection() {
        assertThat(RequestDraftSanitizer.isSensitiveKey("refresh_token")).isTrue();
        assertThat(RequestDraftSanitizer.isSensitiveKey("Client-Secret")).isTrue();
        assertThat(RequestDraftSanitizer.isSensitiveKey("Content-Type")).isFalse();
        assertThat(RequestDraftSanitizer.isSensitiveKey(null)).isFalse();
    }
}
