package com.rs.gridservice.config;

import com.rs.gridservice.dto.GroupResponse;
import com.rs.gridservice.dto.ProjectResponse;
import com.rs.gridservice.service.AuthService;
import com.rs.gridservice.service.EnvService;
import com.rs.gridservice.service.GroupService;
import com.rs.gridservice.service.ProjectService;
import com.rs.gridservice.service.ProjectTypeService;
import com.rs.gridservice.service.RegressionSuiteItemService;
import com.rs.gridservice.service.TechnologyService;
import com.rs.gridservice.service.TestRunService;
import com.rs.gridservice.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * SecurityConfig'in "rs-grid.security.enabled=true" (varsayilan) haldeki gercek davranisini
 * gercek bir HTTP sunucusuna karsi (RANDOM_PORT) dogrular: 401/403/200 durumlari, AccessDeniedHandler'in
 * ürettigi JSON govde, ve "project-management" ile "test-management" izinlerinin BIRBIRINDEN BAGIMSIZ
 * calistigi (biri olmadan digerinin yeterli OLMADIGI) durumlar.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecurityConfigEnabledIntegrationTest {

    @DynamicPropertySource
    static void h2Properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:security-enabled-test;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @MockBean
    private JwtDecoder jwtDecoder;
    @MockBean
    private AuthService authService;
    @MockBean
    private UserService userService;
    @MockBean
    private GroupService groupService;
    @MockBean
    private ProjectService projectService;
    @MockBean
    private TechnologyService technologyService;
    @MockBean
    private ProjectTypeService projectTypeService;
    @MockBean
    private EnvService envService;
    @MockBean
    private com.rs.gridservice.service.PageService pageService;
    @MockBean
    private RegressionSuiteItemService regressionSuiteItemService;
    @MockBean
    private TestRunService testRunService;

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private Jwt jwtWithRealmRoles(String token, List<String> roles) {
        return Jwt.withTokenValue(token)
                .header("alg", "none")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .claim("sub", "user-1")
                .claim("realm_access", Map.of("roles", roles))
                .build();
    }

    @Test
    void loginEndpointIsPubliclyAccessibleWithoutToken() {
        String body = "{\"username\":\"recepsivri\",\"password\":\"Rs78349401?\"}";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> response = restTemplate.postForEntity(url("/api/v1/auth/login"),
                new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void protectedEndpointWithoutTokenReturnsUnauthorized() {
        ResponseEntity<String> response = restTemplate.getForEntity(url("/api/v1/users"), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void protectedEndpointWithValidTokenAndNoSpecialRoleIsAuthorized() {
        when(userService.getAllUsers(0, 50, null)).thenReturn(List.of());
        when(jwtDecoder.decode("plain-user-token")).thenReturn(jwtWithRealmRoles("plain-user-token", List.of("offline_access")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("plain-user-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/users"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void groupsEndpointWithoutAdminRoleReturnsForbiddenWithApiErrorBody() {
        when(jwtDecoder.decode("non-admin-token")).thenReturn(jwtWithRealmRoles("non-admin-token", List.of("offline_access")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("non-admin-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/groups"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void groupsEndpointWithAdminRoleIsAuthorized() {
        when(groupService.getAllGroups(0, 50, null)).thenReturn(List.of(GroupResponse.builder().id("g-1").build()));
        when(jwtDecoder.decode("admin-token")).thenReturn(jwtWithRealmRoles("admin-token", List.of("admin")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("admin-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/groups"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void projectsReadWithoutRequiredRoleReturnsForbidden() {
        when(jwtDecoder.decode("plain-user-token")).thenReturn(jwtWithRealmRoles("plain-user-token", List.of("offline_access")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("plain-user-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/projects?userId=user-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void projectsReadWithTestManagementRoleOnlyReturnsForbidden() {
        // project-management ve test-management birbirinden BAGIMSIZ: sadece test-management'a
        // sahip olmak proje CRUD'una erisim SAGLAMAZ (bkz. SecurityConfig.java).
        when(jwtDecoder.decode("test-mgmt-token")).thenReturn(jwtWithRealmRoles("test-mgmt-token", List.of("test-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("test-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/projects?userId=user-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void projectsReadWithProjectManagementRoleIsAuthorized() {
        when(projectService.getAllProjects("user-1", 0, 50, null)).thenReturn(List.of());
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("project-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/projects?userId=user-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void projectsWriteWithoutRequiredRoleReturnsForbidden() {
        when(jwtDecoder.decode("plain-user-token")).thenReturn(jwtWithRealmRoles("plain-user-token", List.of("offline_access")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("plain-user-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"name\":\"Grid Dashboard\",\"userId\":\"user-1\",\"technology\":\"React\",\"type\":\"web\"}";

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/projects"), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void projectsWriteWithProjectManagementRoleIsAuthorized() {
        ProjectResponse created = ProjectResponse.builder().id("project-1").name("Grid Dashboard")
                .userId("user-1").technology("React").type("web").build();
        when(projectService.addProject(any())).thenReturn(created);
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("project-mgmt-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"name\":\"Grid Dashboard\",\"userId\":\"user-1\",\"technology\":\"React\",\"type\":\"web\"}";

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/projects"), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void projectsWriteWithAdminRoleIsAuthorized() {
        ProjectResponse created = ProjectResponse.builder().id("project-1").name("Grid Dashboard")
                .userId("user-1").technology("React").type("web").build();
        when(projectService.addProject(any())).thenReturn(created);
        when(jwtDecoder.decode("admin-token")).thenReturn(jwtWithRealmRoles("admin-token", List.of("admin")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("admin-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"name\":\"Grid Dashboard\",\"userId\":\"user-1\",\"technology\":\"React\",\"type\":\"web\"}";

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/projects"), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void technologiesWriteWithoutAdminRoleReturnsForbidden() {
        when(jwtDecoder.decode("non-admin-token")).thenReturn(jwtWithRealmRoles("non-admin-token", List.of("offline_access")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("non-admin-token");
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/technologies"), HttpMethod.POST,
                new HttpEntity<>("{}", headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void technologiesReadWithoutAdminRoleReturnsForbidden() {
        when(jwtDecoder.decode("non-admin-token")).thenReturn(jwtWithRealmRoles("non-admin-token", List.of("offline_access")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("non-admin-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/technologies"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void technologiesGetAllWithProjectManagementRoleIsAuthorized() {
        when(technologyService.getAllTechnologies(0, 50, null)).thenReturn(List.of());
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("project-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/technologies"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void technologiesGetAllWithTestManagementRoleIsAuthorized() {
        // GET listesi HER IKI yeni role de acik (Ekran Tasarimi VE Test Yonetimi lookup icin kullanabilir).
        when(technologyService.getAllTechnologies(0, 50, null)).thenReturn(List.of());
        when(jwtDecoder.decode("test-mgmt-token")).thenReturn(jwtWithRealmRoles("test-mgmt-token", List.of("test-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("test-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/technologies"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void technologiesGetSingleWithProjectManagementRoleReturnsForbidden() {
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("project-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/technologies/tech-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void technologiesWriteWithProjectManagementRoleReturnsForbidden() {
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("project-mgmt-token");
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/technologies"), HttpMethod.POST,
                new HttpEntity<>("{}", headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void projectTypesWriteWithoutAdminRoleReturnsForbidden() {
        when(jwtDecoder.decode("non-admin-token")).thenReturn(jwtWithRealmRoles("non-admin-token", List.of("offline_access")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("non-admin-token");
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/project-types"), HttpMethod.POST,
                new HttpEntity<>("{}", headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void projectTypesReadWithoutAdminRoleReturnsForbidden() {
        when(jwtDecoder.decode("non-admin-token")).thenReturn(jwtWithRealmRoles("non-admin-token", List.of("offline_access")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("non-admin-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/project-types"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void envsReadWithoutRequiredRoleReturnsForbidden() {
        when(jwtDecoder.decode("plain-user-token")).thenReturn(jwtWithRealmRoles("plain-user-token", List.of("offline_access")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("plain-user-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/envs?userId=user-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void envsReadWithProjectManagementRoleIsAuthorized() {
        when(envService.getAllEnvs("user-1", 0, 50, null)).thenReturn(List.of());
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("project-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/envs?userId=user-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void envsReadWithoutUserIdUsesTokenSubject() {
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("project-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/envs"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        // UserOwnershipFilter eksik userId'yi token'in sub'indan ekler (bkz. UserOwnershipFilterTest.injectsUserIdFromSubjectWhenMissing).
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void envsWriteWithoutRequiredRoleReturnsForbidden() {
        when(jwtDecoder.decode("plain-user-token")).thenReturn(jwtWithRealmRoles("plain-user-token", List.of("offline_access")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("plain-user-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"name\":\"Local Dev\",\"url\":\"http://localhost:5500\",\"userId\":\"user-1\"}";

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/envs"), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void envsWriteWithProjectManagementRoleIsAuthorized() {
        com.rs.gridservice.dto.EnvResponse created = com.rs.gridservice.dto.EnvResponse.builder()
                .id("env-1").name("Local Dev").url("http://localhost:5500").userId("user-1").build();
        when(envService.addEnv(any())).thenReturn(created);
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("project-mgmt-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"name\":\"Local Dev\",\"url\":\"http://localhost:5500\",\"userId\":\"user-1\"}";

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/envs"), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void envsWriteWithAdminRoleIsAuthorized() {
        com.rs.gridservice.dto.EnvResponse created = com.rs.gridservice.dto.EnvResponse.builder()
                .id("env-1").name("Local Dev").url("http://localhost:5500").userId("user-1").build();
        when(envService.addEnv(any())).thenReturn(created);
        when(jwtDecoder.decode("admin-token")).thenReturn(jwtWithRealmRoles("admin-token", List.of("admin")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("admin-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"name\":\"Local Dev\",\"url\":\"http://localhost:5500\",\"userId\":\"user-1\"}";

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/envs"), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void pagesReadWithoutRequiredRoleReturnsForbidden() {
        when(jwtDecoder.decode("plain-user-token")).thenReturn(jwtWithRealmRoles("plain-user-token", List.of("offline_access")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("plain-user-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/pages?projectId=project-1&userId=user-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void pagesReadWithProjectManagementRoleIsAuthorized() {
        when(pageService.getAllPages("project-1", "user-1", 0, 50, null)).thenReturn(List.of());
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("project-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/pages?projectId=project-1&userId=user-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void pagesReadWithTestManagementRoleOnlyReturnsForbidden() {
        // Sayfalar project-management gerektirir -- test-management bunu KARSILAMAZ.
        when(jwtDecoder.decode("test-mgmt-token")).thenReturn(jwtWithRealmRoles("test-mgmt-token", List.of("test-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("test-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/pages?projectId=project-1&userId=user-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void pagesWriteWithoutRequiredRoleReturnsForbidden() {
        when(jwtDecoder.decode("plain-user-token")).thenReturn(jwtWithRealmRoles("plain-user-token", List.of("offline_access")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("plain-user-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"projectId\":\"project-1\",\"userId\":\"user-1\",\"name\":\"Kullanicilar\"}";

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/pages"), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void pagesWriteWithProjectManagementRoleIsAuthorized() {
        com.rs.gridservice.dto.PageResponse created = com.rs.gridservice.dto.PageResponse.builder()
                .id("page-1").projectId("project-1").userId("user-1").name("Kullanicilar").build();
        when(pageService.addPage(any())).thenReturn(created);
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("project-mgmt-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"projectId\":\"project-1\",\"userId\":\"user-1\",\"name\":\"Kullanicilar\"}";

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/pages"), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void pagesWriteWithAdminRoleIsAuthorized() {
        com.rs.gridservice.dto.PageResponse created = com.rs.gridservice.dto.PageResponse.builder()
                .id("page-1").projectId("project-1").userId("user-1").name("Kullanicilar").build();
        when(pageService.addPage(any())).thenReturn(created);
        when(jwtDecoder.decode("admin-token")).thenReturn(jwtWithRealmRoles("admin-token", List.of("admin")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("admin-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"projectId\":\"project-1\",\"userId\":\"user-1\",\"name\":\"Kullanicilar\"}";

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/pages"), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void regressionSuiteItemsReadWithProjectManagementRoleOnlyReturnsForbidden() {
        // Regresyon suite kurasyonu test-management gerektirir -- project-management bunu KARSILAMAZ,
        // genel "/api/v1/projects/**" kuralindan DAHA SPESIFIK oldugu icin (bkz. SecurityConfig.java).
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("project-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(
                url("/api/v1/projects/project-1/regression-suite-items?userId=user-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void regressionSuiteItemsReadWithTestManagementRoleIsAuthorized() {
        when(regressionSuiteItemService.getItems("project-1", "user-1")).thenReturn(List.of());
        when(jwtDecoder.decode("test-mgmt-token")).thenReturn(jwtWithRealmRoles("test-mgmt-token", List.of("test-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("test-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(
                url("/api/v1/projects/project-1/regression-suite-items?userId=user-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void testRunsReadWithProjectManagementRoleOnlyReturnsForbidden() {
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("project-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/test-runs?userId=user-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void testRunsReadWithTestManagementRoleIsAuthorized() {
        when(testRunService.getRunsForUser("user-1")).thenReturn(List.of());
        when(jwtDecoder.decode("test-mgmt-token")).thenReturn(jwtWithRealmRoles("test-mgmt-token", List.of("test-management")));

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("test-mgmt-token");

        ResponseEntity<String> response = restTemplate.exchange(url("/api/v1/test-runs?userId=user-1"), HttpMethod.GET,
                new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private ResponseEntity<String> postProxy(String bearerToken, String json) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (bearerToken != null) {
            headers.setBearerAuth(bearerToken);
        }
        return restTemplate.exchange(url("/api/v1/proxy"), HttpMethod.POST, new HttpEntity<>(json, headers), String.class);
    }

    @Test
    void proxyWithoutTokenReturnsUnauthorized() {
        ResponseEntity<String> response = postProxy(null, "{\"method\":\"GET\",\"url\":\"http://example.com/\"}");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void proxyWithoutRequiredRoleReturnsForbiddenWithApiErrorBody() {
        when(jwtDecoder.decode("plain-user-token")).thenReturn(jwtWithRealmRoles("plain-user-token", List.of("offline_access")));

        ResponseEntity<String> response = postProxy("plain-user-token", "{\"method\":\"GET\",\"url\":\"http://example.com/\"}");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("\"status\":403").contains("yetkiniz yok");
    }

    @Test
    void proxyWithProjectManagementRoleReachesTheControllerAndRejectsCloudMetadataTargets() {
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        ResponseEntity<String> response = postProxy("project-mgmt-token",
                "{\"method\":\"GET\",\"url\":\"http://169.254.169.254/latest/meta-data/\"}");

        // 403'u rol kontrolu degil, proxy'nin hedef politikasi uretiyor (govdede "yetkiniz yok" degil "metadata" gecer).
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("metadata").doesNotContain("yetkiniz yok");
    }

    @Test
    void proxyWithTestManagementRoleAlsoReachesTheController() {
        // Proxy hem project-management hem test-management'a acik (Test Yonetimi satir calistirma da kullanir).
        when(jwtDecoder.decode("test-mgmt-token")).thenReturn(jwtWithRealmRoles("test-mgmt-token", List.of("test-management")));

        ResponseEntity<String> response = postProxy("test-mgmt-token",
                "{\"method\":\"GET\",\"url\":\"http://169.254.169.254/latest/meta-data/\"}");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("metadata").doesNotContain("yetkiniz yok");
    }

    @Test
    void proxyRejectsInvalidRequestBodyWithBadRequest() {
        when(jwtDecoder.decode("project-mgmt-token")).thenReturn(jwtWithRealmRoles("project-mgmt-token", List.of("project-management")));

        ResponseEntity<String> response = postProxy("project-mgmt-token", "{\"method\":\"\",\"url\":\"http://example.com/\"}");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
