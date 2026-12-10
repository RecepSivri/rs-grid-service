package com.rs.gridservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rs.gridservice.exception.InvalidPagingConfigException;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Sayfanin uzak sayfalama sozlesmesini (JSON, frontend'deki PagingConfig) veritabanina yazmadan ONCE dogrular.
 * Sozlesme yalnizca VERIDIR: ifade/sablon icermez; yanit alanlari RFC 6901 JSON Pointer ile gosterilir.
 * Kurallar frontend (shared/pagingConfig.ts: validatePagingConfig) ile ayni tutulur.
 *
 * <p>Bos/null girdi "sozlesme yok" (otomatik algilama) anlamina gelir ve null doner.
 */
public final class PagingConfigValidator {

    public static final int MAX_BYTES = 4096;
    static final int MAX_POINTER_LENGTH = 256;
    static final int MAX_POINTER_DEPTH = 16;
    static final int MAX_PAGE_SIZE = 1000;
    static final int MAX_PAGES_LIMIT = 1000;

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> KINDS = Set.of("page", "offset", "cursor", "link", "none");
    private static final Set<String> FORBIDDEN_SEGMENTS = Set.of("__proto__", "constructor", "prototype");
    private static final Pattern PARAM_NAME = Pattern.compile("^[A-Za-z0-9_.\\[\\]-]{1,64}$");
    private static final Pattern HEADER_NAME = Pattern.compile("^[A-Za-z0-9-]{1,64}$");
    private static final Pattern FORBIDDEN_HEADER = Pattern.compile("^(authorization|cookie|host|proxy-.*)$", Pattern.CASE_INSENSITIVE);

    private PagingConfigValidator() {
    }

    /** Gecerliyse sikistirilmis (compact) JSON'u, bos girdide null'u doner; gecersizse InvalidPagingConfigException firlatir. */
    public static String normalize(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        if (json.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw bad("pagingConfig", "en fazla " + MAX_BYTES + " bayt olabilir");
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            throw bad("pagingConfig", "gecerli bir JSON degil");
        }
        if (root == null || !root.isObject()) {
            throw bad("pagingConfig", "bir JSON nesnesi olmali");
        }

        if (!root.path("version").isInt() || root.path("version").asInt() != 1) {
            throw bad("version", "1 olmali");
        }
        String kind = root.path("kind").asText("");
        if (!KINDS.contains(kind)) {
            throw bad("kind", "page, offset, cursor, link veya none olmali");
        }
        JsonNode request = objectOrEmpty(root, "request");
        JsonNode response = objectOrEmpty(root, "response");
        JsonNode stop = objectOrEmpty(root, "stop");

        boolean needsSize = !kind.equals("none");
        param(request, "size", needsSize);
        JsonNode size = request.path("size");
        if (size.isObject()) {
            if (size.has("default")) {
                intRange(size.get("default"), 1, MAX_PAGE_SIZE, "request.size.default");
            }
            if (size.has("max")) {
                intRange(size.get("max"), 1, MAX_PAGE_SIZE, "request.size.max");
            }
        }
        param(request, "page", kind.equals("page") || kind.equals("link"));
        JsonNode page = request.path("page");
        if (page.isObject() && !(page.path("base").isInt() && (page.get("base").asInt() == 0 || page.get("base").asInt() == 1))) {
            throw bad("request.page.base", "0 ya da 1 olmali");
        }
        param(request, "offset", kind.equals("offset"));
        param(request, "cursor", kind.equals("cursor"));
        if (request.has("sendOnFirst") && !request.get("sendOnFirst").isBoolean()) {
            throw bad("request.sendOnFirst", "true/false olmali");
        }

        if (!response.has("rows")) {
            throw bad("response.rows", "zorunlu");
        }
        pointer(response.get("rows"), "response.rows");
        optionalPointer(response, "totalPages");
        optionalPointer(response, "hasMore");
        source(response, "total", false);
        source(response, "nextCursor", kind.equals("cursor"));

        if (stop.has("shortPage") && !stop.get("shortPage").isBoolean()) {
            throw bad("stop.shortPage", "true/false olmali");
        }
        if (stop.has("maxPages")) {
            intRange(stop.get("maxPages"), 1, MAX_PAGES_LIMIT, "stop.maxPages");
        }
        return root.toString();
    }

    private static JsonNode objectOrEmpty(JsonNode parent, String key) {
        JsonNode node = parent.path(key);
        if (node.isMissingNode() || node.isNull()) {
            return MAPPER.createObjectNode();
        }
        if (!node.isObject()) {
            throw bad(key, "bir nesne olmali");
        }
        return node;
    }

    private static void param(JsonNode request, String key, boolean required) {
        JsonNode spec = request.path(key);
        String field = "request." + key;
        if (spec.isMissingNode() || spec.isNull()) {
            if (required) {
                throw bad(field, "zorunlu");
            }
            return;
        }
        if (!spec.isObject()) {
            throw bad(field, "bir nesne olmali");
        }
        String name = spec.path("name").asText("");
        String in = spec.path("in").asText("");
        if (in.equals("header")) {
            if (!HEADER_NAME.matcher(name).matches()) {
                throw bad(field + ".name", "gecersiz header adi");
            }
            if (FORBIDDEN_HEADER.matcher(name).matches()) {
                throw bad(field + ".name", "bu header sozlesmeyle yazilamaz");
            }
        } else if (in.equals("query")) {
            if (!PARAM_NAME.matcher(name).matches()) {
                throw bad(field + ".name", "gecersiz parametre adi");
            }
        } else {
            throw bad(field + ".in", "query ya da header olmali");
        }
    }

    private static void intRange(JsonNode node, int min, int max, String field) {
        if (!node.isInt() || node.asInt() < min || node.asInt() > max) {
            throw bad(field, min + " ile " + max + " arasinda tam sayi olmali");
        }
    }

    private static void optionalPointer(JsonNode parent, String key) {
        JsonNode node = parent.path(key);
        if (node.isMissingNode() || node.isNull() || (node.isTextual() && node.asText().isEmpty())) {
            return;
        }
        pointer(node, "response." + key);
    }

    private static void source(JsonNode response, String key, boolean required) {
        JsonNode src = response.path(key);
        String field = "response." + key;
        if (src.isMissingNode() || src.isNull()) {
            if (required) {
                throw bad(field, "zorunlu");
            }
            return;
        }
        if (!src.isObject()) {
            throw bad(field, "bir nesne olmali");
        }
        String from = src.path("from").asText("");
        if (from.equals("header")) {
            if (!HEADER_NAME.matcher(src.path("name").asText("")).matches()) {
                throw bad(field + ".name", "gecersiz header adi");
            }
        } else if (from.equals("body")) {
            pointer(src.path("path"), field + ".path");
        } else {
            throw bad(field + ".from", "body ya da header olmali");
        }
    }

    private static void pointer(JsonNode node, String field) {
        if (!node.isTextual() || !validPointer(node.asText())) {
            throw bad(field, "gecerli bir JSON Pointer olmali (ornek: /meta/total)");
        }
    }

    static boolean validPointer(String pointer) {
        if (pointer.length() > MAX_POINTER_LENGTH) {
            return false;
        }
        if (pointer.isEmpty()) {
            return true;
        }
        if (pointer.charAt(0) != '/') {
            return false;
        }
        String[] segments = pointer.substring(1).split("/", -1);
        if (segments.length > MAX_POINTER_DEPTH) {
            return false;
        }
        for (String segment : segments) {
            for (int i = 0; i < segment.length(); i++) {
                if (segment.charAt(i) == '~' && (i + 1 >= segment.length() || (segment.charAt(i + 1) != '0' && segment.charAt(i + 1) != '1'))) {
                    return false;
                }
            }
            String decoded = segment.replace("~1", "/").replace("~0", "~");
            if (FORBIDDEN_SEGMENTS.contains(decoded)) {
                return false;
            }
        }
        return true;
    }

    private static InvalidPagingConfigException bad(String field, String message) {
        return new InvalidPagingConfigException("Sayfalama ayari gecersiz: " + field + " " + message);
    }
}
