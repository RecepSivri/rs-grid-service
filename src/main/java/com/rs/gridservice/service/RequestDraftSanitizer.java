package com.rs.gridservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.rs.gridservice.exception.InvalidCollectionException;
import org.springframework.stereotype.Component;

import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Taslak payload'unu veritabanina yazmadan ONCE gizli degerlerden arindirir. Strateji: gizli sayilan ANAHTARLARIN
 * (Authorization, Cookie, X-API-Key, *token*, *secret*, *password* ...) degerleri maskelenir; "{{degisken}}"
 * basvurulari oldugu gibi kalir (gercek deger zaten orada degil); URL sorgusundaki gizli parametreler maskelenir.
 * Anahtar/deger ciftleri dizisindeki ({key|name, value}) satirlar da anahtar adina gore maskelenir.
 */
@Component
public class RequestDraftSanitizer {

    public static final String MASK = "********";
    private static final Pattern VAR_ONLY = Pattern.compile("^\\s*(?:(?:Bearer|Basic|Token)\\s+)?\\{\\{[^{}]+}}\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern QUERY_SECRET = Pattern.compile(
            "([?&#](?:[^=&#]*(?:token|secret|password|passwd|apikey|api_key|api-key|key|auth|signature|session|sig)[^=&#]*)=)([^&#]*)",
            Pattern.CASE_INSENSITIVE);
    /** Govde urlencoded ise (a=1&token=x): ilk parametre de yakalansin diye bas da kabul edilir. */
    private static final Pattern FORM_SECRET = Pattern.compile(
            "(^|&)((?:[^=&]*(?:token|secret|password|passwd|apikey|api_key|api-key|key|auth|signature|session)[^=&]*)=)([^&]*)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern USERINFO = Pattern.compile("(://[^/@\\s:]+:)([^@/\\s]+)(@)");
    /** Adres/uc nokta alanlari: gizli SAYILMAZ (orn. tokenUrl bir adrestir, deger degil) ama sorgusu maskelenir. */
    private static final Set<String> URL_KEYS = Set.of("url", "path", "uri", "tokenurl", "authurl", "endpoint");
    private static final Set<String> SENSITIVE_EXACT = Set.of(
            "authorization", "proxy-authorization", "cookie", "set-cookie", "x-api-key", "api-key", "apikey",
            "x-auth-token", "x-csrf-token", "x-xsrf-token", "bearer", "jwt", "pwd");
    private static final String[] SENSITIVE_PARTS = {"token", "secret", "password", "passwd", "credential", "privatekey", "private_key",
            "apikey", "api_key", "api-key", "accesskey", "access_key", "subscription-key", "signature", "session"};
    /** "key" ya da "name" tek basina ALAN ADI (anahtar/deger satirinin etiketi) -- degeri gizli degildir. */
    private static final Set<String> NEVER_SENSITIVE = Set.of("key", "name", "keyname", "keyin", "key_in", "tokenurl", "authurl", "keytype");

    private final ObjectMapper objectMapper;

    public RequestDraftSanitizer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** @return maskelenmis, yeniden serilestirilmis JSON; gecersiz JSON ya da nesne olmayan kok 400 (InvalidCollectionException). */
    public String sanitize(String payloadJson) {
        JsonNode root;
        try {
            root = objectMapper.readTree(payloadJson);
        } catch (JsonProcessingException e) {
            throw new InvalidCollectionException("Taslak govdesi gecerli bir JSON degil");
        }
        if (!root.isObject()) {
            throw new InvalidCollectionException("Taslak govdesi bir JSON nesnesi olmali");
        }
        walk(root, 0);
        return root.toString();
    }

    public static boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String k = key.toLowerCase(Locale.ROOT).trim();
        if (NEVER_SENSITIVE.contains(k) || k.endsWith("url") || k.endsWith("uri")) {
            return false;
        }
        if (SENSITIVE_EXACT.contains(k)) {
            return true;
        }
        for (String part : SENSITIVE_PARTS) {
            if (k.contains(part)) {
                return true;
            }
        }
        return false;
    }

    private void walk(JsonNode node, int depth) {
        if (depth > 40) {
            throw new InvalidCollectionException("Taslak govdesi cok derin");
        }
        if (node.isObject()) {
            ObjectNode obj = (ObjectNode) node;
            // {key|name: "Authorization", value: "..."} satiri: anahtar adina gore "value" maskelenir.
            String pairKey = textOf(obj.get("key"));
            if (pairKey == null) {
                pairKey = textOf(obj.get("name"));
            }
            if (pairKey != null && isSensitiveKey(pairKey) && obj.has("value")) {
                obj.set("value", maskedOrKept(obj.get("value")));
            }
            Iterator<Map.Entry<String, JsonNode>> it = obj.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> e = it.next();
                JsonNode child = e.getValue();
                if (isSensitiveKey(e.getKey())) {
                    if (child.isTextual()) {
                        e.setValue(maskedOrKept(child));
                    } else if (child.isNumber() || child.isBoolean()) {
                        e.setValue(maskedOrKept(child));
                    } else if (child.isObject() || child.isArray()) {
                        maskAll(child);
                    }
                } else if (child.isTextual() && URL_KEYS.contains(e.getKey().toLowerCase(Locale.ROOT))) {
                    e.setValue(objectMapper.getNodeFactory().textNode(maskQuery(child.asText())));
                } else if (child.isTextual() && "body".equalsIgnoreCase(e.getKey())) {
                    e.setValue(objectMapper.getNodeFactory().textNode(maskBody(child.asText())));
                } else {
                    walk(child, depth + 1);
                }
            }
        } else if (node.isArray()) {
            for (JsonNode child : (ArrayNode) node) {
                walk(child, depth + 1);
            }
        }
    }

    /** Gizli bir anahtarin altindaki tum metin yapraklari (degisken basvurusu olmayanlar) maskelenir. */
    private void maskAll(JsonNode node) {
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> it = node.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> e = it.next();
                if (e.getValue().isTextual()) {
                    e.setValue(maskedOrKept(e.getValue()));
                } else {
                    maskAll(e.getValue());
                }
            }
        } else if (node.isArray()) {
            ArrayNode arr = (ArrayNode) node;
            for (int i = 0; i < arr.size(); i++) {
                if (arr.get(i).isTextual()) {
                    arr.set(i, maskedOrKept(arr.get(i)));
                } else {
                    maskAll(arr.get(i));
                }
            }
        }
    }

    private JsonNode maskedOrKept(JsonNode value) {
        if (value.isNumber() || value.isBoolean()) {
            return objectMapper.getNodeFactory().textNode(MASK);
        }
        if (!value.isTextual()) {
            return value;
        }
        String text = value.asText();
        if (text.isEmpty() || VAR_ONLY.matcher(text).matches()) {
            return value;
        }
        return objectMapper.getNodeFactory().textNode(MASK);
    }

    /** Ham govde: JSON ise anahtar adina gore, urlencoded ise parametre adina gore maskelenir; baska bir bicim (XML, duz metin) oldugu gibi kalir. */
    private String maskBody(String body) {
        String trimmed = body.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                JsonNode node = objectMapper.readTree(trimmed);
                walk(node, 0);
                return node.toString();
            } catch (JsonProcessingException e) {
                return body;
            }
        }
        if (trimmed.contains("=") && !trimmed.contains("<")) {
            return FORM_SECRET.matcher(body).replaceAll(m -> {
                String v = m.group(3);
                String keep = v.isEmpty() || VAR_ONLY.matcher(v).matches() ? v : MASK;
                return java.util.regex.Matcher.quoteReplacement(m.group(1) + m.group(2) + keep);
            });
        }
        return body;
    }

    private String maskQuery(String url) {
        url = USERINFO.matcher(url).replaceAll(m -> java.util.regex.Matcher.quoteReplacement(m.group(1) + MASK + m.group(3)));
        return QUERY_SECRET.matcher(url).replaceAll(m -> {
            String v = m.group(2);
            String keep = v.isEmpty() || VAR_ONLY.matcher(v).matches() ? v : MASK;
            return java.util.regex.Matcher.quoteReplacement(m.group(1) + keep);
        });
    }

    private static String textOf(JsonNode n) {
        return n != null && n.isTextual() ? n.asText() : null;
    }
}
