package com.rs.gridservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletInputStream;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** UserOwnershipFilterTest'in kapsamadigi dallar: bos sub, PATCH/icerik turu, parametre sarmalayici, govde akisi. */
class UserOwnershipFilterGapsTest {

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
    void rejectsBlankSubject() throws Exception {
        authenticateAs("   ");

        filter.doFilter(request("GET", "/api/v1/projects"), response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void checksPatchBodiesToo() throws Exception {
        filter.doFilter(jsonRequest("PATCH", "/api/v1/projects/p1", "{\"userId\":\"victim\"}"), response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void doesNotInspectBodiesWithoutJsonContentType() throws Exception {
        MockHttpServletRequest noType = request("POST", "/api/v1/projects");
        noType.setContent("{\"userId\":\"victim\"}".getBytes(StandardCharsets.UTF_8));
        filter.doFilter(noType, response, chain);
        assertThat(chain.getRequest()).isNotNull();

        chain = new MockFilterChain();
        MockHttpServletRequest text = request("POST", "/api/v1/projects");
        text.setContentType("text/plain");
        text.setContent("{\"userId\":\"victim\"}".getBytes(StandardCharsets.UTF_8));
        filter.doFilter(text, response, chain);
        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void acceptsJsonBodiesWithoutUserIdOrWithMatchingOne() throws Exception {
        filter.doFilter(jsonRequest("POST", "/api/v1/projects", "{\"name\":\"x\"}"), response, chain);
        assertThat(chain.getRequest()).isNotNull();

        chain = new MockFilterChain();
        filter.doFilter(jsonRequest("POST", "/api/v1/projects", ""), response, chain);
        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void doesNotInjectWhenCallerSentItsOwnUserId() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/projects");
        request.setParameter("userId", "user-1");
        request.setParameter("other", "v");

        filter.doFilter(request, response, chain);

        HttpServletRequest passed = (HttpServletRequest) chain.getRequest();
        assertThat(passed.getParameter("userId")).isEqualTo("user-1");
        assertThat(passed.getParameterValues("userId")).containsExactly("user-1");
        assertThat(passed.getParameterMap()).containsOnlyKeys("userId", "other");
    }

    @Test
    void injectedRequestStillDelegatesOtherParameters() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/projects");
        request.setParameter("other", "v");

        filter.doFilter(request, response, chain);

        HttpServletRequest passed = (HttpServletRequest) chain.getRequest();
        assertThat(passed.getParameter("other")).isEqualTo("v");
        assertThat(passed.getParameterValues("other")).containsExactly("v");
        assertThat(passed.getParameterMap()).containsKeys("userId", "other");
    }

    @Test
    void bodylessRequestsDelegateStreamsToTheOriginal() throws Exception {
        filter.doFilter(request("GET", "/api/v1/projects"), response, chain);
        HttpServletRequest passed = (HttpServletRequest) chain.getRequest();
        assertThat(passed.getInputStream().readAllBytes()).isEmpty();

        MockHttpServletResponse response2 = new MockHttpServletResponse();
        MockFilterChain chain2 = new MockFilterChain();
        filter.doFilter(request("GET", "/api/v1/projects"), response2, chain2);
        HttpServletRequest passed2 = (HttpServletRequest) chain2.getRequest();
        assertThat(passed2.getReader().readLine()).isNull();
    }

    @Test
    void replayedBodyStreamBehavesLikeAServletInputStream() throws Exception {
        filter.doFilter(jsonRequest("POST", "/api/v1/projects", "{\"a\":1}"), response, chain);

        HttpServletRequest passed = (HttpServletRequest) chain.getRequest();
        ServletInputStream in = passed.getInputStream();
        assertThat(in.isReady()).isTrue();
        assertThat(in.isFinished()).isFalse();
        assertThat(in.read()).isEqualTo('{');
        byte[] rest = new byte[16];
        int n = in.read(rest, 0, rest.length);
        assertThat(new String(rest, 0, n, StandardCharsets.UTF_8)).isEqualTo("\"a\":1}");
        assertThat(in.isFinished()).isTrue();
        assertThatThrownBy(() -> in.setReadListener(null)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void replayedBodyReaderHonoursDeclaredEncoding() throws Exception {
        MockHttpServletRequest request = jsonRequest("POST", "/api/v1/projects", "{\"n\":\"ş\"}");
        request.setCharacterEncoding("UTF-8");

        filter.doFilter(request, response, chain);

        HttpServletRequest passed = (HttpServletRequest) chain.getRequest();
        assertThat(passed.getReader().readLine()).isEqualTo("{\"n\":\"ş\"}");
    }
}
