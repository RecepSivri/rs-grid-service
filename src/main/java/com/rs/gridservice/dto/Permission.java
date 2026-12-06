package com.rs.gridservice.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

/**
 * Kullaniciya "admin" rolunden BAGIMSIZ olarak ek verilebilen yetkiler. Keycloak'ta ayni
 * isimli bir realm rolune karsilik gelir (project-management / test-management /
 * user-management). "admin"in aksine TEK secim degildir -- bir kullanici bu ucunden
 * sifir, bir, iki ya da ucune birden sahip olabilir.
 *
 * - project-management: Proje/Ortam/Sayfa/Ekran Tasarimi API'lerini kullanabilir (bkz.
 *   SecurityConfig "/api/v1/projects/**", "/api/v1/envs/**", "/api/v1/pages/**").
 * - test-management: Regresyon suite + test calistirma API'lerini kullanabilir (bkz.
 *   SecurityConfig "/api/v1/projects/*{@literal /}regression-suite-items/**", "/api/v1/test-runs/**").
 * - user-management: Kullanici/Proje Tipi/Teknoloji/Veri Tipi yonetim API'lerini kullanabilir
 *   (bkz. SecurityConfig "/api/v1/users", "/api/v1/groups/**", "/api/v1/project-types/**",
 *   "/api/v1/technologies/**", "/api/v1/data-types/**").
 *
 * "admin" rolu HER ZAMAN ucunu de icerir (SecurityConfig'teki hasAnyRole("admin", ...) kurallari).
 */
public enum Permission {
    PROJECT_MANAGEMENT,
    TEST_MANAGEMENT,
    USER_MANAGEMENT;

    /** JSON'da kebab-case yazilir (orn. "project-management"), Keycloak rol adiyla birebir eslesir. */
    @JsonValue
    public String toJson() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    @JsonCreator
    public static Permission fromJson(String value) {
        return Permission.valueOf(value.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
    }

    public String roleName() {
        return toJson();
    }

    /** fromJson'un aksine bilinmeyen/eslesmeyen rol adlarinda (orn. "admin", "web", "desktop")
     * istisna FIRLATMAZ, null doner -- bir kullanicinin TUM realm rollerini tarayip sadece
     * Permission'a karsilik gelenleri ayiklarken kullanilir (bkz. KeycloakUserServiceImpl). */
    public static Permission fromRoleNameOrNull(String roleName) {
        for (Permission p : values()) {
            if (p.roleName().equals(roleName)) {
                return p;
            }
        }
        return null;
    }
}
