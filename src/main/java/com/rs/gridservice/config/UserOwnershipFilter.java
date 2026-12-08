package com.rs.gridservice.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rs.gridservice.exception.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Istemcinin gonderdigi "userId"yi (sorgu parametresi VE JSON govdesindeki userId) JWT'nin "sub" (Keycloak
 * kullanici id'si) degeriyle eslestirir. Servislerin sahiplik kontrolu (Project.userId == userId) userId'ye
 * guveniyordu; istemci baska birinin id'sini yazarak o kisinin proje/env/page/auth (token) verisine
 * ulasabiliyordu. Bu filtre tek noktada tum "/api/v1/projects|envs|pages|test-runs" uclarini kapatir:
 *  - userId parametresi varsa ve sub'dan farkliysa 403 (ApiError govdesiyle),
 *  - JSON govdede userId varsa ve sub'dan farkliysa 403,
 *  - userId parametresi YOKSA sub'dan doldurulur (yeni uclar userId'yi hic istemez).
 * Sadece Bearer JWT dogrulandiktan sonra calisir; kimliksiz istek burada dokunulmadan gecer (401'i
 * guvenlik zinciri uretir). "rs-grid.security.enabled=false" iken zincire hic eklenmez.
 */
public class UserOwnershipFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(UserOwnershipFilter.class);

    static final String USER_ID = "userId";
    /** Govde okuma siniri: koleksiyon/taslak payload'lari 200 KB'tir; bunun ustu zaten reddedilecek buyuklukte. */
    static final int MAX_BODY_BYTES = 5_000_000;
    private static final List<String> PROTECTED_PREFIXES =
            List.of("/api/v1/projects", "/api/v1/envs", "/api/v1/pages", "/api/v1/test-runs");

    private static final org.springframework.web.util.UrlPathHelper URL_PATH_HELPER = new org.springframework.web.util.UrlPathHelper();

    private final ObjectMapper objectMapper;

    public UserOwnershipFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Ham URI DEGIL, cozulmus/normallestirilmis yol: "/api/v1/%70rojects" Spring MVC'de /projects ile eslesir ama ham
        // karsilastirmada onek tutmaz -- filtre atlanir ve baskasinin userId'siyle erisilirdi.
        String path = URL_PATH_HELPER.getPathWithinApplication(request);
        for (String prefix : PROTECTED_PREFIXES) {
            if (path.equals(prefix) || path.startsWith(prefix + "/")) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            chain.doFilter(request, response);
            return;
        }
        String sub = jwtAuth.getToken().getSubject();
        if (sub == null || sub.isBlank()) {
            reject(response, HttpServletResponse.SC_FORBIDDEN, "Forbidden", "Token'da kullanici kimligi yok");
            return;
        }

        String[] claimed = request.getParameterValues(USER_ID);
        if (claimed != null) {
            for (String value : claimed) {
                if (!sub.equals(value)) {
                    log.warn("userId parametresi oturumla uyusmuyor: {} {}", request.getMethod(), request.getRequestURI());
                    reject(response, HttpServletResponse.SC_FORBIDDEN, "Forbidden", "userId oturumla uyusmuyor");
                    return;
                }
            }
        }

        byte[] body = null;
        if (hasJsonBody(request)) {
            body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
            if (body.length > MAX_BODY_BYTES) {
                reject(response, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "Payload Too Large", "Istek govdesi cok buyuk");
                return;
            }
            String bodyUserId = bodyUserId(body);
            if (bodyUserId != null && !sub.equals(bodyUserId)) {
                log.warn("Govdedeki userId oturumla uyusmuyor: {} {}", request.getMethod(), request.getRequestURI());
                reject(response, HttpServletResponse.SC_FORBIDDEN, "Forbidden", "userId oturumla uyusmuyor");
                return;
            }
        }

        chain.doFilter(new OwnedRequest(request, body, claimed == null ? sub : null), response);
    }

    private static boolean hasJsonBody(HttpServletRequest request) {
        String method = request.getMethod();
        if (!("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method))) {
            return false;
        }
        String contentType = request.getContentType();
        return contentType != null && contentType.toLowerCase().contains("json");
    }

    /** Govde bir JSON nesnesiyse ve "userId" metin alani varsa onu doner; aksi halde (gecersiz JSON dahil) null. */
    private String bodyUserId(byte[] body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            if (root != null && root.isObject()) {
                JsonNode node = root.get(USER_ID);
                if (node != null && !node.isNull()) {
                    return node.asText();
                }
            }
        } catch (IOException e) {
            // Gecersiz JSON'u kontrolor 400 ile reddeder; burada bir sey yapmaya gerek yok.
        }
        return null;
    }

    private void reject(HttpServletResponse response, int status, String error, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), new ApiError(status, error, message));
    }

    /** Govdeyi (okunduysa) tekrar okunabilir kilar ve gerekirse eksik userId parametresini sub'dan ekler. */
    private static final class OwnedRequest extends HttpServletRequestWrapper {

        private final byte[] body;
        private final String injectedUserId;

        OwnedRequest(HttpServletRequest request, byte[] body, String injectedUserId) {
            super(request);
            this.body = body;
            this.injectedUserId = injectedUserId;
        }

        @Override
        public String getParameter(String name) {
            if (injectedUserId != null && USER_ID.equals(name)) {
                return injectedUserId;
            }
            return super.getParameter(name);
        }

        @Override
        public String[] getParameterValues(String name) {
            if (injectedUserId != null && USER_ID.equals(name)) {
                return new String[] {injectedUserId};
            }
            return super.getParameterValues(name);
        }

        @Override
        public Map<String, String[]> getParameterMap() {
            Map<String, String[]> map = new LinkedHashMap<>(super.getParameterMap());
            if (injectedUserId != null) {
                map.put(USER_ID, new String[] {injectedUserId});
            }
            return Collections.unmodifiableMap(map);
        }

        @Override
        public Enumeration<String> getParameterNames() {
            return Collections.enumeration(getParameterMap().keySet());
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (body == null) {
                return super.getInputStream();
            }
            ByteArrayInputStream in = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return in.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public int read() {
                    return in.read();
                }

                @Override
                public int read(byte[] b, int off, int len) {
                    return in.read(b, off, len);
                }
            };
        }

        @Override
        public BufferedReader getReader() throws IOException {
            if (body == null) {
                return super.getReader();
            }
            String encoding = getCharacterEncoding() == null ? StandardCharsets.UTF_8.name() : getCharacterEncoding();
            return new BufferedReader(new InputStreamReader(getInputStream(), encoding));
        }
    }
}
