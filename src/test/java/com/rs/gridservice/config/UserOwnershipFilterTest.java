package com.rs.gridservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class UserOwnershipFilterTest {

    private final UserOwnershipFilter filter = new UserOwnershipFilter(new ObjectMapper().findAndRegisterModules());
    private MockHttpServletResponse response;
    private MockFilterChain chain;

    @BeforeEach
    void setUp() {
        response = new MockHttpServletResponse();
        chain = new MockFilterChain();
        authenticateAs("user-1");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static void authenticateAs(String sub) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(sub)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }

    private static MockHttpServletRequest request(String method, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRequestURI(uri);
        return request;
    }

    private static MockHttpServletRequest jsonRequest(String method, String uri, String body) {
        MockHttpServletRequest request = request(method, uri);
        request.setContentType("application/json");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    @Test
    void rejectsQueryUserIdThatIsNotTheCallersSubject() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/projects/p1/auth");
        request.setParameter("userId", "victim");

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void percentEncodedPathCannotBypassTheFilter() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/%70rojects");
        request.setParameter("userId", "victim");

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void rejectsWhenAnyOfSeveralUserIdValuesDiffers() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/projects");
        request.addParameter("userId", "user-1");
        request.addParameter("userId", "victim");

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void passesWhenQueryUserIdMatches() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/projects");
        request.setParameter("userId", "user-1");

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void injectsUserIdFromSubjectWhenMissing() throws Exception {
        filter.doFilter(request("GET", "/api/v1/pages/p1"), response, chain);

        HttpServletRequest passed = (HttpServletRequest) chain.getRequest();
        assertThat(passed.getParameter("userId")).isEqualTo("user-1");
        assertThat(passed.getParameterValues("userId")).containsExactly("user-1");
        assertThat(passed.getParameterMap()).containsKey("userId");
        assertThat(java.util.Collections.list(passed.getParameterNames())).contains("userId");
    }

    @Test
    void rejectsJsonBodyUserIdThatDiffers() throws Exception {
        filter.doFilter(jsonRequest("POST", "/api/v1/projects", "{\"name\":\"x\",\"userId\":\"victim\"}"), response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void keepsBodyReadableAfterTheCheck() throws Exception {
        String body = "{\"name\":\"x\",\"userId\":\"user-1\"}";
        filter.doFilter(jsonRequest("PUT", "/api/v1/envs/e1", body), response, chain);

        HttpServletRequest passed = (HttpServletRequest) chain.getRequest();
        assertThat(new String(passed.getInputStream().readAllBytes(), StandardCharsets.UTF_8)).isEqualTo(body);
        assertThat(passed.getReader().readLine()).isEqualTo(body);
    }

    @Test
    void ignoresInvalidJsonAndBodiesWithoutUserId() throws Exception {
        filter.doFilter(jsonRequest("POST", "/api/v1/projects", "{not json"), response, chain);
        assertThat(chain.getRequest()).isNotNull();

        chain = new MockFilterChain();
        filter.doFilter(jsonRequest("POST", "/api/v1/projects", "[1,2]"), response, chain);
        assertThat(chain.getRequest()).isNotNull();

        chain = new MockFilterChain();
        filter.doFilter(jsonRequest("POST", "/api/v1/projects", "{\"userId\":null}"), response, chain);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void rejectsOversizedJsonBody() throws Exception {
        MockHttpServletRequest request = request("POST", "/api/v1/projects");
        request.setContentType("application/json");
        request.setContent(new byte[UserOwnershipFilter.MAX_BODY_BYTES + 1]);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(413);
    }

    @Test
    void doesNotTouchUnprotectedPathsOrUnauthenticatedRequests() throws Exception {
        MockHttpServletRequest other = request("GET", "/api/v1/users");
        other.setParameter("userId", "victim");
        filter.doFilter(other, response, chain);
        assertThat(chain.getRequest()).isNotNull();

        SecurityContextHolder.clearContext();
        chain = new MockFilterChain();
        MockHttpServletRequest anonymous = request("GET", "/api/v1/projects");
        anonymous.setParameter("userId", "victim");
        filter.doFilter(anonymous, response, chain);
        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void rejectsTokenWithoutSubject() throws Exception {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").claim("scope", "x")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));

        filter.doFilter(request("GET", "/api/v1/projects"), response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void matchesPrefixesExactlyNotBySubstring() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/projectsX");
        request.setParameter("userId", "victim");

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNotNull();
    }
}
