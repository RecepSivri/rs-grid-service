package com.rs.gridservice.service;

import com.rs.gridservice.exception.InvalidPagingConfigException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PagingConfigValidatorTest {

    private static final String SPRING = """
            {"version":1,"kind":"page","origin":"user","preset":"spring",
             "request":{"size":{"name":"size","in":"query","default":20},"page":{"name":"page","in":"query","base":0},"sendOnFirst":false},
             "response":{"rows":"/content","total":{"from":"body","path":"/totalElements"},"totalPages":"/totalPages"},
             "stop":{"shortPage":false,"maxPages":200}}""";

    private static void assertInvalid(String json, String fieldPart) {
        assertThatThrownBy(() -> PagingConfigValidator.normalize(json))
                .isInstanceOf(InvalidPagingConfigException.class)
                .hasMessageContaining(fieldPart);
    }

    @Test
    void blankMeansNoConfig() {
        assertThat(PagingConfigValidator.normalize(null)).isNull();
        assertThat(PagingConfigValidator.normalize("")).isNull();
        assertThat(PagingConfigValidator.normalize("   ")).isNull();
    }

    @Test
    void validConfigIsReturnedCompact() {
        String normalized = PagingConfigValidator.normalize(SPRING);
        assertThat(normalized).startsWith("{\"version\":1").doesNotContain("\n").contains("\"/totalElements\"");
    }

    @Test
    void acceptsNoneCursorOffsetLinkAndHeaderSources() {
        assertThat(PagingConfigValidator.normalize("{\"version\":1,\"kind\":\"none\",\"response\":{\"rows\":\"\"}}")).isNotNull();
        assertThat(PagingConfigValidator.normalize("""
                {"version":1,"kind":"cursor","request":{"size":{"name":"X-Size","in":"header","default":10,"max":100},
                 "cursor":{"name":"after","in":"query"},"sendOnFirst":true},
                 "response":{"rows":"/items","nextCursor":{"from":"header","name":"X-Next"},"hasMore":"/more"},"stop":{"shortPage":true,"maxPages":5}}""")).isNotNull();
        assertThat(PagingConfigValidator.normalize("""
                {"version":1,"kind":"offset","request":{"size":{"name":"limit","in":"query"},"offset":{"name":"offset","in":"query"}},
                 "response":{"rows":"/items","total":{"from":"body","path":"/total"}}}""")).isNotNull();
        assertThat(PagingConfigValidator.normalize("""
                {"version":1,"kind":"link","request":{"size":{"name":"_limit","in":"query"},"page":{"name":"_page","in":"query","base":1}},
                 "response":{"rows":"","total":{"from":"header","name":"X-Total-Count"},"totalPages":""}}""")).isNotNull();
    }

    @Test
    void rejectsMalformedAndOversizedPayloads() {
        assertInvalid("{not json", "gecerli bir JSON degil");
        assertInvalid("[1,2]", "bir JSON nesnesi");
        assertInvalid("\"x\"", "bir JSON nesnesi");
        assertInvalid("{\"a\":\"" + "x".repeat(PagingConfigValidator.MAX_BYTES) + "\"}", "bayt");
    }

    @Test
    void rejectsBadVersionKindAndSections() {
        assertInvalid(SPRING.replace("\"version\":1", "\"version\":2"), "version");
        assertInvalid(SPRING.replace("\"version\":1", "\"version\":\"1\""), "version");
        assertInvalid(SPRING.replace("\"kind\":\"page\"", "\"kind\":\"weird\""), "kind");
        assertInvalid(SPRING.replace("\"request\":{", "\"request\":5,\"x\":{"), "request");
        assertInvalid(SPRING.replace("\"stop\":{\"shortPage\":false,\"maxPages\":200}", "\"stop\":[]"), "stop");
    }

    @Test
    void requiresParametersByKind() {
        assertInvalid("{\"version\":1,\"kind\":\"page\",\"response\":{\"rows\":\"/x\"}}", "request.size");
        assertInvalid("{\"version\":1,\"kind\":\"page\",\"request\":{\"size\":{\"name\":\"s\",\"in\":\"query\"}},\"response\":{\"rows\":\"/x\"}}", "request.page");
        assertInvalid("{\"version\":1,\"kind\":\"offset\",\"request\":{\"size\":{\"name\":\"s\",\"in\":\"query\"}},\"response\":{\"rows\":\"/x\"}}", "request.offset");
        assertInvalid("{\"version\":1,\"kind\":\"cursor\",\"request\":{\"size\":{\"name\":\"s\",\"in\":\"query\"}},\"response\":{\"rows\":\"/x\"}}", "request.cursor");
        assertInvalid("""
                {"version":1,"kind":"cursor","request":{"size":{"name":"s","in":"query"},"cursor":{"name":"c","in":"query"}},"response":{"rows":"/x"}}""", "response.nextCursor");
        assertInvalid("{\"version\":1,\"kind\":\"none\"}", "response.rows");
    }

    @Test
    void validatesParameterNamesLocationsAndForbiddenHeaders() {
        assertInvalid(SPRING.replace("\"name\":\"page\"", "\"name\":\"bad name!\""), "request.page.name");
        assertInvalid(SPRING.replace("\"name\":\"page\",\"in\":\"query\"", "\"name\":\"page\",\"in\":\"body\""), "request.page.in");
        assertInvalid(SPRING.replace("\"name\":\"page\",\"in\":\"query\"", "\"name\":\"bad name\",\"in\":\"header\""), "header adi");
        for (String forbidden : new String[]{"Authorization", "cookie", "HOST", "Proxy-Authorization"}) {
            assertInvalid(SPRING.replace("\"name\":\"page\",\"in\":\"query\"", "\"name\":\"" + forbidden + "\",\"in\":\"header\""), "yazilamaz");
        }
        assertInvalid(SPRING.replace("\"page\":{\"name\"", "\"page\":7,\"x\":{\"name\""), "request.page");
    }

    @Test
    void validatesRangesAndFlags() {
        assertInvalid(SPRING.replace("\"default\":20", "\"default\":0"), "request.size.default");
        assertInvalid(SPRING.replace("\"default\":20", "\"default\":1001"), "request.size.default");
        assertInvalid(SPRING.replace("\"default\":20", "\"default\":20,\"max\":5000"), "request.size.max");
        assertInvalid(SPRING.replace("\"base\":0", "\"base\":2"), "request.page.base");
        assertInvalid(SPRING.replace("\"base\":0", "\"base\":\"0\""), "request.page.base");
        assertInvalid(SPRING.replace("\"sendOnFirst\":false", "\"sendOnFirst\":\"no\""), "sendOnFirst");
        assertInvalid(SPRING.replace("\"shortPage\":false", "\"shortPage\":\"x\""), "stop.shortPage");
        assertInvalid(SPRING.replace("\"maxPages\":200", "\"maxPages\":0"), "stop.maxPages");
        assertInvalid(SPRING.replace("\"maxPages\":200", "\"maxPages\":1001"), "stop.maxPages");
    }

    @Test
    void validatesResponsePointersAndSources() {
        assertInvalid(SPRING.replace("\"rows\":\"/content\"", "\"rows\":\"content\""), "response.rows");
        assertInvalid(SPRING.replace("\"rows\":\"/content\"", "\"rows\":5"), "response.rows");
        assertInvalid(SPRING.replace("\"rows\":\"/content\"", "\"x\":1"), "response.rows");
        assertInvalid(SPRING.replace("\"/totalPages\"", "\"bad\""), "response.totalPages");
        assertInvalid(SPRING.replace("\"path\":\"/totalElements\"", "\"path\":\"/__proto__\""), "response.total.path");
        assertInvalid(SPRING.replace("\"total\":{\"from\":\"body\",\"path\":\"/totalElements\"}", "\"total\":7"), "response.total");
        assertInvalid(SPRING.replace("\"from\":\"body\"", "\"from\":\"cookie\""), "response.total.from");
        assertInvalid(SPRING.replace("{\"from\":\"body\",\"path\":\"/totalElements\"}", "{\"from\":\"header\",\"name\":\"bad name\"}"), "response.total.name");
    }

    @Test
    void jsonPointerRules() {
        assertThat(PagingConfigValidator.validPointer("")).isTrue();
        assertThat(PagingConfigValidator.validPointer("/a/b~0/c~1d/0")).isTrue();
        assertThat(PagingConfigValidator.validPointer("/")).isTrue();
        assertThat(PagingConfigValidator.validPointer("a/b")).isFalse();
        assertThat(PagingConfigValidator.validPointer("/a~")).isFalse();
        assertThat(PagingConfigValidator.validPointer("/a~2")).isFalse();
        assertThat(PagingConfigValidator.validPointer("/" + "a".repeat(PagingConfigValidator.MAX_POINTER_LENGTH))).isFalse();
        assertThat(PagingConfigValidator.validPointer("/" + String.join("/", java.util.Collections.nCopies(17, "a")))).isFalse();
        assertThat(PagingConfigValidator.validPointer("/" + String.join("/", java.util.Collections.nCopies(16, "a")))).isTrue();
        assertThat(PagingConfigValidator.validPointer("/__proto__")).isFalse();
        assertThat(PagingConfigValidator.validPointer("/a/constructor")).isFalse();
        assertThat(PagingConfigValidator.validPointer("/prototype")).isFalse();
    }

    @Test
    void explicitNullSectionsAndOptionalFieldsBehaveLikeMissingOnes() {
        // null bolum = bos bolum: opsiyonel olanlar (stop, offset, total, totalPages, hasMore) sorunsuz gecer
        assertThat(PagingConfigValidator.normalize(SPRING.replace("\"stop\":{\"shortPage\":false,\"maxPages\":200}", "\"stop\":null"))).isNotNull();
        assertThat(PagingConfigValidator.normalize(SPRING.replace("\"sendOnFirst\":false", "\"sendOnFirst\":false,\"offset\":null"))).isNotNull();
        assertThat(PagingConfigValidator.normalize(SPRING.replace("\"total\":{\"from\":\"body\",\"path\":\"/totalElements\"}", "\"total\":null"))).isNotNull();
        assertThat(PagingConfigValidator.normalize(SPRING.replace("\"totalPages\":\"/totalPages\"", "\"totalPages\":null,\"hasMore\":null"))).isNotNull();
        // ama zorunlu olanlar null ile atlatilamaz
        assertInvalid(SPRING.replace("\"request\":{", "\"request\":null,\"x\":{"), "request.size");
        assertInvalid("{\"version\":1,\"kind\":\"cursor\",\"request\":{\"size\":{\"name\":\"n\",\"in\":\"query\"},\"cursor\":{\"name\":\"c\",\"in\":\"query\"}},"
                + "\"response\":{\"rows\":\"/x\",\"nextCursor\":null}}", "response.nextCursor");
    }

    @Test
    void rejectsNonIntegerRangesAndNonTextualPointers() {
        assertInvalid(SPRING.replace("\"default\":20", "\"default\":\"20\""), "request.size.default");
        assertInvalid(SPRING.replace("\"default\":20", "\"default\":2.5"), "request.size.default");
        assertInvalid(SPRING.replace("\"maxPages\":200", "\"maxPages\":\"x\""), "stop.maxPages");
        assertInvalid(SPRING.replace("\"totalPages\":\"/totalPages\"", "\"totalPages\":5"), "response.totalPages");
        assertInvalid(SPRING.replace("\"totalPages\":\"/totalPages\"", "\"totalPages\":\"yok\""), "response.totalPages");
    }
}
