package com.rs.gridservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rs.gridservice.exception.ApiError;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * rs-grid-service'in kendi API'lerini (Keycloak'i wrap eden endpoint'leri) korur.
 *
 * Istekteki JWT, application.yml'deki
 * spring.security.oauth2.resourceserver.jwt.issuer-uri (Keycloak realm'i) ile dogrulanir.
 *
 * JWT'nin "realm_access.roles" claim'i {@link KeycloakRealmRoleConverter} ile Spring Security
 * authority'lerine ("ROLE_<rol>") cevrilir.
 *
 * Yetkilendirme kurallari:
 * - "/api/v1/groups/**", kullanici olusturma/guncelleme/silme (POST/PUT/DELETE "/api/v1/users/**")
 *   ve proje tipi/teknoloji/veri tipi'nin TUM metodlari (okuma dahil, "/api/v1/project-types/**",
 *   "/api/v1/technologies/**", "/api/v1/data-types/**") "admin" ya da "user-management" realm
 *   rolune sahip kullanicilar tarafindan cagrilabilir -- bunlar referans/lookup verisi + kullanici
 *   yonetimi, "Yonetim" menu grubunu olusturur (bkz. {@link com.rs.gridservice.dto.Permission}).
 *   Istisna: proje tipi/teknoloji/veri tipi listeleme (GET, getAll) ayrica "project-management" VEYA
 *   "test-management" rolune de acik -- bu ikisi Proje/Ekran Tasarimi akislarinda dropdown doldurmak
 *   icin bu listelere ihtiyac duyar, ama tek getirme/ekleme/guncelleme/silme yine "admin"/"user-management"'e
 *   ozel kalir.
 * - Proje, env, page ve page-field ("/api/v1/projects/**", "/api/v1/envs/**", "/api/v1/pages/**"):
 *   TUM metodlar (okuma dahil) sadece "admin" ya da "project-management" realm rolune sahip
 *   kullanicilar tarafindan cagrilabilir (bkz. {@link com.rs.gridservice.dto.Permission}). Ayrica
 *   sahiplik servis katmaninda userId eslesmesiyle zorunlu kilinir (bkz.
 *   JpaProjectServiceImpl/JpaEnvServiceImpl/JpaPageServiceImpl), yani bu role sahip bir kullanici
 *   bile sadece kendi kaydini duzenleyebilir/silebilir.
 * - Regresyon suite kurasyonu ("/api/v1/projects/{id}/regression-suite-items/**") ve test calistirma
 *   anlik goruntuleri ("/api/v1/test-runs/**"): "admin" ya da "test-management" -- genel proje
 *   kuralindan (bir ustteki madde) DAHA SPESIFIK oldugu icin regression-suite-items kurali
 *   "/api/v1/projects/**" kuralindan ONCE tanimlanmistir (authorizeHttpRequests ilk-eslesen-kazanir).
 *   Sahiplik yine servis katmaninda (JpaRegressionSuiteItemServiceImpl/JpaTestRunServiceImpl).
 * - Proxy ("/api/v1/proxy"): "admin", "project-management" ya da "test-management" -- hem Proje
 *   Yonetimi (Konsol'dan dogrudan istek) hem Test Yonetimi (satir calistirma) tarayici modunda bu
 *   proxy'yi kullanir (bkz. ProxyController).
 * - Kullanici okuma (GET "/api/v1/users/**") gecerli bir JWT'ye sahip herkese acik.
 * - Yetkisiz erisimlerde 403 doner.
 *
 * "rs-grid.security.enabled=false" yapilarak (sadece local gelistirme icin) kapatilabilir.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${rs-grid.security.enabled:true}")
    private boolean securityEnabled;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, ObjectMapper objectMapper) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        if (securityEnabled) {
            http.authorizeHttpRequests(auth -> auth
                            .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                            .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                            .requestMatchers("/api/v1/auth/**").permitAll()
                            .requestMatchers("/api/v1/groups/**").hasAnyRole("admin", "user-management")
                            // Bakim uclari (yetim kayit taramasi): yalniz admin.
                            .requestMatchers("/api/v1/admin/**").hasRole("admin")
                            // Kullanici olusturma/guncelleme/silme admin/user-management; okuma (GET) herkese acik.
                            .requestMatchers(HttpMethod.POST, "/api/v1/users").hasAnyRole("admin", "user-management")
                            .requestMatchers(HttpMethod.PUT, "/api/v1/users/**").hasAnyRole("admin", "user-management")
                            .requestMatchers(HttpMethod.DELETE, "/api/v1/users/**").hasAnyRole("admin", "user-management")
                            // Proje tipi: admin/user-management'e ozel (okuma dahil) -- referans/lookup
                            // verisi, normal kullanicinin gormesine gerek yok. GET listeleme istisnasi
                            // (project-management/test-management'in dropdown ihtiyaci) DAHA SPESIFIK
                            // oldugu icin genel "/api/v1/project-types/**" kuralindan ONCE tanimlanmali.
                            .requestMatchers(HttpMethod.GET, "/api/v1/project-types").hasAnyRole("admin", "user-management", "project-management", "test-management")
                            .requestMatchers("/api/v1/project-types", "/api/v1/project-types/**").hasAnyRole("admin", "user-management")
                            // Teknoloji listeleme (getAll) istisnasi: digerleri (tek getirme, ekleme,
                            // guncelleme, silme) admin/user-management'e ozel kalir. Daha spesifik oldugu
                            // icin genel "/api/v1/technologies/**" kuralindan ONCE tanimlanmali.
                            .requestMatchers(HttpMethod.GET, "/api/v1/technologies").hasAnyRole("admin", "user-management", "project-management", "test-management")
                            .requestMatchers("/api/v1/technologies", "/api/v1/technologies/**").hasAnyRole("admin", "user-management")
                            // Data type listeleme (getAll) istisnasi: Ekran Tasarimi'nda alan tipi secimi
                            // icin gerekir. Digerleri (ekleme/guncelleme/silme) admin/user-management'e ozel kalir.
                            .requestMatchers(HttpMethod.GET, "/api/v1/data-types").hasAnyRole("admin", "user-management", "project-management", "test-management")
                            .requestMatchers("/api/v1/data-types", "/api/v1/data-types/**").hasAnyRole("admin", "user-management")
                            // Regresyon suite kurasyonu: "/api/v1/projects/**" ile ESLESIR ama DAHA SPESIFIK
                            // oldugu icin o genel kuraldan ONCE tanimlanmali (authorizeHttpRequests ilk-eslesen-
                            // kazanir). project-management DEGIL, test-management gerektirir.
                            .requestMatchers("/api/v1/projects/*/regression-suite-items", "/api/v1/projects/*/regression-suite-items/**")
                            .hasAnyRole("admin", "test-management")
                            // Proje/env/page: admin veya project-management rolune sahip kullanicilar TUM CRUD
                            // islemlerini yapabilir; sahiplik kontrolu (userId eslesmesi) ayrica servis
                            // katmaninda uygulanir (bkz. JpaProjectServiceImpl/JpaEnvServiceImpl/JpaPageServiceImpl).
                            .requestMatchers("/api/v1/projects", "/api/v1/projects/**", "/api/v1/envs", "/api/v1/envs/**",
                                    "/api/v1/pages", "/api/v1/pages/**")
                            .hasAnyRole("admin", "project-management")
                            // Tarayici modunda hedef API'ye istek ileten proxy: hem Proje Yonetimi (Konsol) hem
                            // Test Yonetimi (satir calistirma) kullanir; hedef kisitlari (ozel ag/metadata
                            // engeli, boyut ve sure siniri) proxy.TargetPolicy'de.
                            .requestMatchers("/api/v1/proxy", "/api/v1/proxy/**").hasAnyRole("admin", "project-management", "test-management")
                            // Test calistirma anlik goruntuleri (Dashboard "Test Durumu" paneli): flat bir
                            // ust-duzey kaynak ("/api/v1/projects/**" altinda DEGIL, bkz. TestRunController
                            // javadoc) -- bu yuzden projects/envs/pages'in PAYLASTIGI kuraldan farkli olarak
                            // kendi satirini gerektiriyor. test-management gerektirir, sahiplik servis katmaninda.
                            .requestMatchers("/api/v1/test-runs", "/api/v1/test-runs/**").hasAnyRole("admin", "test-management")
                            .anyRequest().authenticated())
                    .oauth2ResourceServer(oauth2 -> oauth2
                            .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                            .accessDeniedHandler(accessDeniedHandler(objectMapper)))
                    // userId (sorgu + JSON govde) JWT sub'iyla eslesmeli; bkz. UserOwnershipFilter. Bean DEGIL, burada
                    // new'leniyor ki servlet kapsayicisina ikinci kez (zincir disinda) kaydedilmesin.
                    .addFilterAfter(new UserOwnershipFilter(objectMapper), BearerTokenAuthenticationFilter.class);
        } else {
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        }

        return http.build();
    }

    /**
     * Local gelistirme icin permissif CORS ayari: tarayicidan (file:// ile acilan bir HTML sayfasi
     * ya da herhangi bir localhost portundan servis edilen bir frontend) dogrudan bu API'ye
     * istek atilabilmesini saglar. Prod'da mutlaka spesifik origin'lerle degistirilmeli.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(List.of("*"));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
        return converter;
    }

    /** Yetkisiz (403) durumlarda da diger API hatalariyla ayni JSON formatinda (ApiError) yanit doner. */
    private AccessDeniedHandler accessDeniedHandler(ObjectMapper objectMapper) {
        return (request, response, ex) -> {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            ApiError body = new ApiError(HttpServletResponse.SC_FORBIDDEN, "Forbidden",
                    "Bu islemi yapmaya yetkiniz yok");
            objectMapper.writeValue(response.getWriter(), body);
        };
    }
}
