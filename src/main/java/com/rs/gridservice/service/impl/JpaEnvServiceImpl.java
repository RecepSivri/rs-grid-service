package com.rs.gridservice.service.impl;

import com.rs.gridservice.dto.EnvCreateRequest;
import com.rs.gridservice.dto.EnvResponse;
import com.rs.gridservice.dto.EnvUpdateRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.rs.gridservice.entity.EnvEntity;
import com.rs.gridservice.exception.InvalidCollectionException;
import com.rs.gridservice.exception.ResourceNotFoundException;
import com.rs.gridservice.repository.EnvRepository;
import com.rs.gridservice.service.EnvService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Env CRUD islemlerini kendi veritabanimizdaki "env" tablosuna karsi
 * gerceklestiren servis implementasyonu.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JpaEnvServiceImpl implements EnvService {

    /** Degisken adi: yalnizca "{{ad}}" yer tutucusunun taniyabilecegi karakterler (bkz. frontend shared/interpolate.ts). */
    private static final Pattern VARIABLE_KEY = Pattern.compile("^(?!__proto__$)[A-Za-z0-9_.\\-]{1,100}$");
    static final int MAX_VARIABLES = 200;
    static final int MAX_VARIABLE_VALUE_LENGTH = 10_000;
    /** Ham metin ust siniri (parse edilmeden ONCE): JSON kacisi karakter basina en cok 6 karakter tutar
     * (uXXXX bicimi) -> 200 x 10.000 x 6 + anahtar/bicim payi. */
    static final int MAX_VARIABLES_RAW_LENGTH = 12_500_000;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final EnvRepository envRepository;
    private final EntityManager entityManager;

    @Override
    public EnvResponse addEnv(EnvCreateRequest request) {
        EnvEntity entity = EnvEntity.builder()
                .id(UUID.randomUUID().toString())
                .name(request.getName())
                .url(request.getUrl())
                .userId(request.getUserId())
                .variables(validateVariables(request.getVariables()))
                .build();

        envRepository.save(entity);
        log.info("Env olusturuldu: id={}, name={}, url={}, userId={}",
                entity.getId(), entity.getName(), entity.getUrl(), entity.getUserId());
        return toResponse(entity);
    }

    @Override
    public EnvResponse getEnv(String envId) {
        return envRepository.findById(envId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Env bulunamadi: id=" + envId));
    }

    @Override
    public List<EnvResponse> getAllEnvs(String userId, int first, int max, String search) {
        boolean hasSearch = search != null && !search.isBlank();
        String jpql = hasSearch
                ? "SELECT e FROM EnvEntity e WHERE e.userId = :userId "
                        + "AND LOWER(e.name) LIKE LOWER(CONCAT('%', :search, '%')) ORDER BY e.name"
                : "SELECT e FROM EnvEntity e WHERE e.userId = :userId ORDER BY e.name";

        TypedQuery<EnvEntity> query = entityManager.createQuery(jpql, EnvEntity.class)
                .setParameter("userId", userId)
                .setFirstResult(first)
                .setMaxResults(max);
        if (hasSearch) {
            query.setParameter("search", search);
        }

        return query.getResultList().stream().map(this::toResponse).toList();
    }

    @Override
    public EnvResponse editEnv(String envId, String userId, EnvUpdateRequest request) {
        EnvEntity entity = findOwnedEnv(envId, userId);

        if (request.getName() != null) {
            entity.setName(request.getName());
        }
        if (request.getUrl() != null) {
            entity.setUrl(request.getUrl());
        }
        if (request.getUserId() != null) {
            entity.setUserId(request.getUserId());
        }
        if (request.getVariables() != null) {
            entity.setVariables(validateVariables(request.getVariables()));
        }

        EnvEntity saved = envRepository.save(entity);
        log.info("Env guncellendi: id={}", envId);
        return toResponse(saved);
    }

    @Override
    public void deleteEnv(String envId, String userId) {
        EnvEntity entity = findOwnedEnv(envId, userId);
        envRepository.delete(entity);
        log.info("Env silindi: id={}", envId);
    }

    /** Kaydi bulur ve gercekten userId'ye ait oldugunu dogrular; degilse "bulunamadi" ile aynen davranir. */
    private EnvEntity findOwnedEnv(String envId, String userId) {
        return envRepository.findById(envId)
                .filter(entity -> entity.getUserId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Env bulunamadi: id=" + envId));
    }

    /**
     * Ortam degiskenleri metnini dogrular ve normalize eder: bos/bosluk -> null (degisken yok); aksi halde
     * [{"key","value"[,"secret"]}] bicimli bir JSON dizisi olmali, anahtarlar gecerli ve TEKIL, deger en cok
     * MAX_VARIABLE_VALUE_LENGTH karakter, en cok MAX_VARIABLES oge. Gecersizse InvalidCollectionException (400).
     */
    static String validateVariables(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        if (raw.length() > MAX_VARIABLES_RAW_LENGTH) {
            throw new InvalidCollectionException("variables cok uzun");
        }
        JsonNode root;
        try {
            root = JSON.readTree(raw);
        } catch (Exception e) {
            throw new InvalidCollectionException("variables gecerli bir JSON degil");
        }
        if (root == null || !root.isArray()) {
            throw new InvalidCollectionException("variables bir JSON dizisi olmali");
        }
        if (root.size() > MAX_VARIABLES) {
            throw new InvalidCollectionException("En fazla " + MAX_VARIABLES + " degisken tanimlanabilir");
        }
        Set<String> seen = new HashSet<>();
        // Yalnizca bilinen alanlar yeniden uretilir: fazladan (bilinmeyen) ozellikler depoya SIZMAZ, boylece
        // "200 x 10.000" siniri toplam boyut icin gercekten gecerli olur.
        ArrayNode normalized = JSON.createArrayNode();
        for (JsonNode item : root) {
            if (!item.isObject() || !item.path("key").isTextual() || !item.path("value").isTextual()) {
                throw new InvalidCollectionException("Her degisken {\"key\":\"...\",\"value\":\"...\"} bicimli olmali");
            }
            String key = item.get("key").asText();
            if (!VARIABLE_KEY.matcher(key).matches()) {
                throw new InvalidCollectionException("Gecersiz degisken adi: '" + key + "' (harf, rakam, _ . - kullanilabilir)");
            }
            if (!seen.add(key)) {
                throw new InvalidCollectionException("Degisken adi tekrar ediyor: '" + key + "'");
            }
            String value = item.get("value").asText();
            if (value.length() > MAX_VARIABLE_VALUE_LENGTH) {
                throw new InvalidCollectionException("'" + key + "' degiskeninin degeri cok uzun");
            }
            // PostgreSQL TEXT NUL (\u0000) kabul etmez -- 500 yerine acik bir 400 donelim.
            if (value.indexOf('\u0000') >= 0) {
                throw new InvalidCollectionException("'" + key + "' degiskeninin degeri gecersiz karakter iceriyor");
            }
            if (item.has("secret") && !item.get("secret").isBoolean()) {
                throw new InvalidCollectionException("'" + key + "' degiskeninde secret true/false olmali");
            }
            ObjectNode clean = normalized.addObject();
            clean.put("key", key);
            clean.put("value", value);
            if (item.has("secret")) {
                clean.put("secret", item.get("secret").asBoolean());
            }
        }
        return normalized.toString();
    }

    private EnvResponse toResponse(EnvEntity entity) {
        return EnvResponse.builder()
                .id(entity.getId())
                .name(entity.getName())
                .url(entity.getUrl())
                .userId(entity.getUserId())
                .variables(entity.getVariables())
                .build();
    }
}
