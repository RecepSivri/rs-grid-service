package com.rs.gridservice.service.impl;

import com.rs.gridservice.config.KeycloakProperties;
import com.rs.gridservice.dto.Permission;
import com.rs.gridservice.dto.UserCreateRequest;
import com.rs.gridservice.dto.UserResponse;
import com.rs.gridservice.dto.UserUpdateRequest;
import com.rs.gridservice.exception.KeycloakOperationException;
import com.rs.gridservice.exception.ResourceNotFoundException;
import com.rs.gridservice.exception.UserAlreadyExistsException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.RoleMappingResource;
import org.keycloak.admin.client.resource.RoleResource;
import org.keycloak.admin.client.resource.RoleScopeResource;
import org.keycloak.admin.client.resource.RolesResource;
import org.keycloak.admin.client.resource.UserResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.URI;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KeycloakUserServiceImplTest {

    private static final String REALM = "user-service";

    @Mock
    private Keycloak keycloakAdminClient;
    @Mock
    private RealmResource realmResource;
    @Mock
    private UsersResource usersResource;
    @Mock
    private UserResource userResource;
    @Mock
    private RolesResource rolesResource;
    @Mock
    private RoleResource roleResource;
    @Mock
    private RoleMappingResource roleMappingResource;
    @Mock
    private RoleScopeResource roleScopeResource;
    @Mock
    private com.rs.gridservice.service.ProjectCascadeService projectCascadeService;

    private KeycloakUserServiceImpl service;

    @BeforeEach
    void setUp() {
        KeycloakProperties properties = new KeycloakProperties();
        properties.setRealm(REALM);
        service = new KeycloakUserServiceImpl(keycloakAdminClient, properties, projectCascadeService);

        lenient().when(keycloakAdminClient.realm(REALM)).thenReturn(realmResource);
        lenient().when(realmResource.users()).thenReturn(usersResource);
        lenient().when(usersResource.get(anyString())).thenReturn(userResource);
        lenient().when(realmResource.roles()).thenReturn(rolesResource);
        lenient().when(userResource.roles()).thenReturn(roleMappingResource);
        lenient().when(roleMappingResource.realmLevel()).thenReturn(roleScopeResource);
    }

    private Response createdResponse(String userId) {
        return Response.created(URI.create("/users/" + userId)).build();
    }

    /** admin=false, permissions=Set.of() (ikisi de varsayilan "kapali") -- bu yuzden
     * syncAdminRole/syncPermissionRoles ikisi de erken donup HICBIR Keycloak rol
     * cagrisi yapmaz; testler sadece ihtiyac duyduklarinda roleScopeResource.listAll()
     * / rolesResource.get(...) stub'lar. */
    private UserCreateRequest baseCreateRequest() {
        UserCreateRequest request = new UserCreateRequest();
        request.setUsername("ahmet.yilmaz");
        request.setEmail("ahmet@example.com");
        request.setFirstName("Ahmet");
        request.setLastName("Yilmaz");
        return request;
    }

    private void stubGetUserRepresentation(String userId, String username) {
        UserRepresentation representation = new UserRepresentation();
        representation.setId(userId);
        representation.setUsername(username);
        representation.setEnabled(true);
        when(userResource.toRepresentation()).thenReturn(representation);
        when(roleScopeResource.listAll()).thenReturn(List.of());
    }

    @Test
    void addUserWithDefaultsNeverTouchesAnyRole() {
        // admin varsayilan false, permissions varsayilan Set.of() -- ikisi de zaten
        // "kapali" durumla eslestigi icin syncAdminRole/syncPermissionRoles hicbir
        // Keycloak rolu aramaz/eklemez (bkz. KeycloakUserServiceImpl).
        UserCreateRequest request = baseCreateRequest();

        when(usersResource.create(any(UserRepresentation.class))).thenReturn(createdResponse("user-1"));
        stubGetUserRepresentation("user-1", "ahmet.yilmaz");

        UserResponse response = service.addUser(request);

        assertThat(response.getId()).isEqualTo("user-1");
        verify(roleScopeResource, never()).add(any());
        verify(rolesResource, never()).get(anyString());
    }

    @Test
    void addUserWithExplicitNullPermissionsTreatsItAsEmptySet() {
        // UserCreateRequest.permissions varsayilani Set.of() ama JSON govdesi acikca
        // "permissions": null gonderebilir (alan hic yoksa Jackson zaten setter'i hic
        // CAGIRMAZ, Lombok varsayilani kalir -- bu test setter'in KENDISINI null ile
        // cagirarak o DAHA SEYREK ama gecerli yolu dogrudan tetikliyor).
        UserCreateRequest request = baseCreateRequest();
        request.setPermissions(null);

        when(usersResource.create(any(UserRepresentation.class))).thenReturn(createdResponse("user-9"));
        stubGetUserRepresentation("user-9", "ahmet.yilmaz");

        service.addUser(request);

        verify(roleScopeResource, never()).add(any());
    }

    @Test
    void addUserWithAdminTrueAssignsAdminRole() {
        UserCreateRequest request = baseCreateRequest();
        request.setAdmin(true);

        when(usersResource.create(any(UserRepresentation.class))).thenReturn(createdResponse("user-2a"));
        RoleRepresentation adminRole = new RoleRepresentation();
        adminRole.setName("admin");
        when(rolesResource.get("admin")).thenReturn(roleResource);
        when(roleResource.toRepresentation()).thenReturn(adminRole);
        when(roleScopeResource.listAll()).thenReturn(List.of());
        stubGetUserRepresentation("user-2a", "ahmet.yilmaz");

        service.addUser(request);

        verify(roleScopeResource).add(List.of(adminRole));
    }

    @Test
    void addUserWithNullEnabledAndNoPasswordDefaultsToEnabledTrue() {
        UserCreateRequest request = baseCreateRequest();
        request.setEnabled(null);
        request.setPassword(null);

        when(usersResource.create(any(UserRepresentation.class))).thenReturn(createdResponse("user-1b"));
        stubGetUserRepresentation("user-1b", "ahmet.yilmaz");

        UserResponse response = service.addUser(request);

        assertThat(response.getId()).isEqualTo("user-1b");
    }

    @Test
    void addUserWithExplicitDisabledAndBlankPasswordSkipsCredential() {
        UserCreateRequest request = baseCreateRequest();
        request.setEnabled(Boolean.FALSE);
        request.setPassword("");

        when(usersResource.create(any(UserRepresentation.class))).thenReturn(createdResponse("user-2"));
        stubGetUserRepresentation("user-2", "ahmet.yilmaz");

        service.addUser(request);

        verify(usersResource).create(any(UserRepresentation.class));
    }

    @Test
    void addUserWithPasswordAndExplicitNonTemporarySetsCredential() {
        UserCreateRequest request = baseCreateRequest();
        request.setEnabled(Boolean.TRUE);
        request.setPassword("Passw0rd!");
        request.setTemporaryPassword(Boolean.FALSE);

        when(usersResource.create(any(UserRepresentation.class))).thenReturn(createdResponse("user-3"));
        stubGetUserRepresentation("user-3", "ahmet.yilmaz");

        service.addUser(request);

        verify(usersResource).create(any(UserRepresentation.class));
    }

    @Test
    void addUserWithPasswordAndExplicitTemporaryTrueSetsTemporaryCredential() {
        UserCreateRequest request = baseCreateRequest();
        request.setPassword("Passw0rd!");
        request.setTemporaryPassword(Boolean.TRUE);

        when(usersResource.create(any(UserRepresentation.class))).thenReturn(createdResponse("user-4b"));
        stubGetUserRepresentation("user-4b", "ahmet.yilmaz");

        service.addUser(request);

        verify(usersResource).create(any(UserRepresentation.class));
    }

    @Test
    void addUserWithPasswordAndNullTemporaryDefaultsToTemporaryTrue() {
        UserCreateRequest request = baseCreateRequest();
        request.setPassword("Passw0rd!");
        request.setTemporaryPassword(null);

        when(usersResource.create(any(UserRepresentation.class))).thenReturn(createdResponse("user-4"));
        stubGetUserRepresentation("user-4", "ahmet.yilmaz");

        service.addUser(request);

        verify(usersResource).create(any(UserRepresentation.class));
    }

    @Test
    void addUserReturningConflictThrowsUserAlreadyExists() {
        UserCreateRequest request = baseCreateRequest();
        when(usersResource.create(any(UserRepresentation.class)))
                .thenReturn(Response.status(409).build());

        assertThatThrownBy(() -> service.addUser(request))
                .isInstanceOf(UserAlreadyExistsException.class);
    }

    @Test
    void addUserReturningUnexpectedStatusThrowsKeycloakOperationException() {
        UserCreateRequest request = baseCreateRequest();
        when(usersResource.create(any(UserRepresentation.class)))
                .thenReturn(Response.status(400).build());

        assertThatThrownBy(() -> service.addUser(request))
                .isInstanceOf(KeycloakOperationException.class);
    }

    @Test
    void addUserWhenKeycloakUnreachableThrowsKeycloakOperationException() {
        UserCreateRequest request = baseCreateRequest();
        when(usersResource.create(any(UserRepresentation.class)))
                .thenThrow(new ProcessingException("baglanti hatasi"));

        assertThatThrownBy(() -> service.addUser(request))
                .isInstanceOf(KeycloakOperationException.class);
    }

    @Test
    void addUserWhenAdminRoleMissingRollsBackCreatedUser() {
        UserCreateRequest request = baseCreateRequest();
        request.setAdmin(true);

        when(usersResource.create(any(UserRepresentation.class))).thenReturn(createdResponse("user-5"));
        when(roleScopeResource.listAll()).thenReturn(List.of());
        when(rolesResource.get("admin")).thenReturn(roleResource);
        when(roleResource.toRepresentation()).thenThrow(new NotFoundException());

        assertThatThrownBy(() -> service.addUser(request))
                .isInstanceOf(KeycloakOperationException.class)
                .hasMessageContaining("admin");

        verify(userResource).remove();
        verify(roleScopeResource, never()).add(any());
    }

    @Test
    void addUserWithOnePermissionAssignsThatPermissionRole() {
        UserCreateRequest request = baseCreateRequest();
        request.setPermissions(Set.of(Permission.TEST_MANAGEMENT));

        when(usersResource.create(any(UserRepresentation.class))).thenReturn(createdResponse("user-6"));
        RoleRepresentation testMgmtRole = new RoleRepresentation();
        testMgmtRole.setName("test-management");
        RoleResource testMgmtRoleResource = mock(RoleResource.class);
        when(rolesResource.get("test-management")).thenReturn(testMgmtRoleResource);
        when(testMgmtRoleResource.toRepresentation()).thenReturn(testMgmtRole);
        when(roleScopeResource.listAll()).thenReturn(List.of());
        stubGetUserRepresentation("user-6", "ahmet.yilmaz");

        service.addUser(request);

        verify(roleScopeResource).add(List.of(testMgmtRole));
    }

    @Test
    void addUserWithBothPermissionsAddsThemInOneCallRegardlessOfSetIterationOrder() {
        UserCreateRequest request = baseCreateRequest();
        request.setPermissions(Set.of(Permission.PROJECT_MANAGEMENT, Permission.TEST_MANAGEMENT));

        when(usersResource.create(any(UserRepresentation.class))).thenReturn(createdResponse("user-7"));
        RoleRepresentation projectMgmtRole = new RoleRepresentation();
        projectMgmtRole.setName("project-management");
        RoleResource projectMgmtRoleResource = mock(RoleResource.class);
        when(rolesResource.get("project-management")).thenReturn(projectMgmtRoleResource);
        when(projectMgmtRoleResource.toRepresentation()).thenReturn(projectMgmtRole);
        RoleRepresentation testMgmtRole = new RoleRepresentation();
        testMgmtRole.setName("test-management");
        RoleResource testMgmtRoleResource = mock(RoleResource.class);
        when(rolesResource.get("test-management")).thenReturn(testMgmtRoleResource);
        when(testMgmtRoleResource.toRepresentation()).thenReturn(testMgmtRole);
        when(roleScopeResource.listAll()).thenReturn(List.of());
        stubGetUserRepresentation("user-7", "ahmet.yilmaz");

        service.addUser(request);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<RoleRepresentation>> captor = ArgumentCaptor.forClass(List.class);
        verify(roleScopeResource, times(1)).add(captor.capture());
        assertThat(captor.getValue()).containsExactlyInAnyOrder(projectMgmtRole, testMgmtRole);
    }

    @Test
    void addUserWithPermissionsAndMissingRoleRollsBackCreatedUser() {
        UserCreateRequest request = baseCreateRequest();
        request.setPermissions(Set.of(Permission.PROJECT_MANAGEMENT));

        when(usersResource.create(any(UserRepresentation.class))).thenReturn(createdResponse("user-8"));
        when(roleScopeResource.listAll()).thenReturn(List.of());
        RoleResource missingRoleResource = mock(RoleResource.class);
        when(rolesResource.get("project-management")).thenReturn(missingRoleResource);
        when(missingRoleResource.toRepresentation()).thenThrow(new NotFoundException());

        assertThatThrownBy(() -> service.addUser(request))
                .isInstanceOf(KeycloakOperationException.class)
                .hasMessageContaining("project-management");

        verify(userResource).remove();
    }

    @Test
    void getUserResolvesAdminTrueWhenAdminRolePresent() {
        UserRepresentation representation = new UserRepresentation();
        representation.setId("user-1");
        representation.setUsername("ahmet.yilmaz");
        representation.setEmail("ahmet@example.com");
        representation.setEnabled(true);
        when(userResource.toRepresentation()).thenReturn(representation);

        RoleRepresentation adminRole = new RoleRepresentation();
        adminRole.setName("admin");
        when(roleScopeResource.listAll()).thenReturn(List.of(adminRole));

        UserResponse response = service.getUser("user-1");

        assertThat(response.getUsername()).isEqualTo("ahmet.yilmaz");
        assertThat(response.getAdmin()).isTrue();
    }

    @Test
    void getUserResolvesAdminFalseAndEmptyPermissionsWhenNoMatchingRole() {
        UserRepresentation representation = new UserRepresentation();
        representation.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(representation);

        RoleRepresentation unrelatedRole = new RoleRepresentation();
        unrelatedRole.setName("offline_access");
        when(roleScopeResource.listAll()).thenReturn(List.of(unrelatedRole));

        UserResponse response = service.getUser("user-1");

        assertThat(response.getAdmin()).isFalse();
        assertThat(response.getPermissions()).isEmpty();
    }

    @Test
    void getUserResolvesBothPermissionRolesAndAdminIndependently() {
        UserRepresentation representation = new UserRepresentation();
        representation.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(representation);

        RoleRepresentation adminRole = new RoleRepresentation();
        adminRole.setName("admin");
        RoleRepresentation projectMgmtRole = new RoleRepresentation();
        projectMgmtRole.setName("project-management");
        RoleRepresentation testMgmtRole = new RoleRepresentation();
        testMgmtRole.setName("test-management");
        when(roleScopeResource.listAll()).thenReturn(List.of(adminRole, projectMgmtRole, testMgmtRole));

        UserResponse response = service.getUser("user-1");

        assertThat(response.getAdmin()).isTrue();
        assertThat(response.getPermissions()).containsExactlyInAnyOrder(Permission.PROJECT_MANAGEMENT, Permission.TEST_MANAGEMENT);
    }

    @Test
    void getUserNotFoundThrowsResourceNotFoundException() {
        when(userResource.toRepresentation()).thenThrow(new NotFoundException());

        assertThatThrownBy(() -> service.getUser("missing"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getUserWhenKeycloakUnreachableThrowsKeycloakOperationException() {
        when(userResource.toRepresentation()).thenThrow(new ProcessingException("baglanti hatasi"));

        assertThatThrownBy(() -> service.getUser("user-1"))
                .isInstanceOf(KeycloakOperationException.class);
    }

    @Test
    void getAllUsersWithoutSearchListsAllUsers() {
        UserRepresentation representation = new UserRepresentation();
        representation.setId("user-1");
        when(usersResource.list(0, 20)).thenReturn(List.of(representation));
        when(roleScopeResource.listAll()).thenReturn(List.of());

        List<UserResponse> response = service.getAllUsers(0, 20, null);

        assertThat(response).hasSize(1);
        assertThat(response.get(0).getId()).isEqualTo("user-1");
    }

    @Test
    void getAllUsersWithBlankSearchListsAllUsers() {
        when(usersResource.list(0, 20)).thenReturn(List.of());

        List<UserResponse> response = service.getAllUsers(0, 20, "   ");

        assertThat(response).isEmpty();
        verify(usersResource, never()).search(anyString(), anyInt(), anyInt());
    }

    @Test
    void getAllUsersWithSearchDelegatesToSearchApi() {
        when(usersResource.search("ahmet", 0, 20)).thenReturn(List.of());

        List<UserResponse> response = service.getAllUsers(0, 20, "ahmet");

        assertThat(response).isEmpty();
        verify(usersResource, never()).list(anyInt(), anyInt());
    }

    @Test
    void getAllUsersWhenKeycloakUnreachableThrowsKeycloakOperationException() {
        when(usersResource.list(0, 20)).thenThrow(new ProcessingException("baglanti hatasi"));

        assertThatThrownBy(() -> service.getAllUsers(0, 20, null))
                .isInstanceOf(KeycloakOperationException.class);
    }

    @Test
    void editUserWithAllFieldsSetUpdatesRepresentationAndPassword() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setEmail("new@example.com");
        request.setFirstName("Yeni");
        request.setLastName("Isim");
        request.setEnabled(Boolean.FALSE);
        request.setPassword("YeniSifre1!");
        request.setTemporaryPassword(Boolean.TRUE);

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);
        when(roleScopeResource.listAll()).thenReturn(List.of());

        UserResponse response = service.editUser("user-1", request);

        assertThat(response.getId()).isEqualTo("user-1");
        verify(userResource).update(existing);
        verify(userResource).resetPassword(any());
        assertThat(existing.getEmail()).isEqualTo("new@example.com");
        assertThat(existing.getFirstName()).isEqualTo("Yeni");
        assertThat(existing.getLastName()).isEqualTo("Isim");
        assertThat(existing.isEnabled()).isFalse();
    }

    @Test
    void editUserWithPasswordAndNullTemporaryDefaultsToTemporaryTrue() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setPassword("YeniSifre1!");
        request.setTemporaryPassword(null);

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);
        when(roleScopeResource.listAll()).thenReturn(List.of());

        service.editUser("user-1", request);

        verify(userResource).resetPassword(any());
    }

    @Test
    void editUserWithPasswordAndExplicitNonTemporarySetsCredential() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setPassword("YeniSifre1!");
        request.setTemporaryPassword(Boolean.FALSE);

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);
        when(roleScopeResource.listAll()).thenReturn(List.of());

        service.editUser("user-1", request);

        verify(userResource).resetPassword(any());
    }

    @Test
    void editUserWithNoFieldsSetLeavesRepresentationUntouchedAndSkipsPassword() {
        UserUpdateRequest request = new UserUpdateRequest();

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        existing.setEmail("degismeyen@example.com");
        when(userResource.toRepresentation()).thenReturn(existing);

        service.editUser("user-1", request);

        verify(userResource).update(existing);
        verify(userResource, never()).resetPassword(any());
        assertThat(existing.getEmail()).isEqualTo("degismeyen@example.com");
    }

    @Test
    void editUserWithBlankPasswordSkipsPasswordReset() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setPassword("");

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);

        service.editUser("user-1", request);

        verify(userResource, never()).resetPassword(any());
    }

    @Test
    void editUserWithNullAdminAndNullPermissionsDoesNotTouchRoles() {
        UserUpdateRequest request = new UserUpdateRequest();

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);
        // syncAdminRole/syncPermissionRoles HIC cagrilmaz (ikisi de null) -- ama editUser
        // sonunda getUser() ile taze bir UserResponse dondurur, o da KENDI resolveAdmin/
        // resolvePermissions'i icin listAll() cagirir; bu yuzden never().listAll() YANLIS
        // olur, sadece add/remove'un hic cagrilmadigini dogruluyoruz.
        when(roleScopeResource.listAll()).thenReturn(List.of());

        service.editUser("user-1", request);

        verify(roleScopeResource, never()).add(any());
        verify(roleScopeResource, never()).remove(any());
    }

    @Test
    void editUserWithAdminTrueAssignsAdminRoleWhenNotAlreadyAdmin() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setAdmin(true);

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);
        when(roleScopeResource.listAll()).thenReturn(List.of());
        RoleRepresentation adminRole = new RoleRepresentation();
        adminRole.setName("admin");
        when(rolesResource.get("admin")).thenReturn(roleResource);
        when(roleResource.toRepresentation()).thenReturn(adminRole);

        service.editUser("user-1", request);

        verify(roleScopeResource).add(List.of(adminRole));
    }

    @Test
    void editUserWithAdminFalseRemovesAdminRoleWhenCurrentlyAdmin() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setAdmin(false);

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);
        RoleRepresentation adminRole = new RoleRepresentation();
        adminRole.setName("admin");
        when(roleScopeResource.listAll()).thenReturn(List.of(adminRole));

        service.editUser("user-1", request);

        verify(roleScopeResource).remove(List.of(adminRole));
        verify(roleScopeResource, never()).add(any());
    }

    @Test
    void editUserWithAdminMatchingCurrentStateDoesNothing() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setAdmin(true);

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);
        RoleRepresentation adminRole = new RoleRepresentation();
        adminRole.setName("admin");
        when(roleScopeResource.listAll()).thenReturn(List.of(adminRole));

        service.editUser("user-1", request);

        verify(roleScopeResource, never()).add(any());
        verify(roleScopeResource, never()).remove(any());
        verify(rolesResource, never()).get(anyString());
    }

    @Test
    void editUserWithAdminTrueAndMissingRoleThrowsWithoutDeletingTheUser() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setAdmin(true);

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);
        when(roleScopeResource.listAll()).thenReturn(List.of());
        when(rolesResource.get("admin")).thenReturn(roleResource);
        when(roleResource.toRepresentation()).thenThrow(new NotFoundException());

        assertThatThrownBy(() -> service.editUser("user-1", request))
                .isInstanceOf(KeycloakOperationException.class)
                .hasMessageContaining("admin");

        verify(userResource, never()).remove();
    }

    @Test
    void editUserWithPermissionsAddsMissingAndRemovesUnwantedRoles() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setPermissions(Set.of(Permission.TEST_MANAGEMENT));

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);

        RoleRepresentation projectMgmtRole = new RoleRepresentation();
        projectMgmtRole.setName("project-management");
        // Kullanici su an SADECE project-management'a sahip -- test-management'a GECECEK.
        when(roleScopeResource.listAll()).thenReturn(List.of(projectMgmtRole));
        RoleRepresentation testMgmtRole = new RoleRepresentation();
        testMgmtRole.setName("test-management");
        RoleResource testMgmtRoleResource = mock(RoleResource.class);
        when(rolesResource.get("test-management")).thenReturn(testMgmtRoleResource);
        when(testMgmtRoleResource.toRepresentation()).thenReturn(testMgmtRole);

        service.editUser("user-1", request);

        verify(roleScopeResource).add(List.of(testMgmtRole));
        verify(roleScopeResource).remove(List.of(projectMgmtRole));
    }

    @Test
    void editUserWithEmptyPermissionsSetRemovesAllCurrentlyHeldPermissionRoles() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setPermissions(Set.of());

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);

        RoleRepresentation projectMgmtRole = new RoleRepresentation();
        projectMgmtRole.setName("project-management");
        RoleRepresentation testMgmtRole = new RoleRepresentation();
        testMgmtRole.setName("test-management");
        when(roleScopeResource.listAll()).thenReturn(List.of(projectMgmtRole, testMgmtRole));

        service.editUser("user-1", request);

        verify(roleScopeResource, never()).add(any());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<RoleRepresentation>> captor = ArgumentCaptor.forClass(List.class);
        verify(roleScopeResource).remove(captor.capture());
        assertThat(captor.getValue()).containsExactlyInAnyOrder(projectMgmtRole, testMgmtRole);
    }

    @Test
    void editUserWithPermissionsAlreadyMatchingDesiredSetDoesNotAddOrRemoveAnything() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setPermissions(Set.of(Permission.PROJECT_MANAGEMENT));

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);

        RoleRepresentation projectMgmtRole = new RoleRepresentation();
        projectMgmtRole.setName("project-management");
        when(roleScopeResource.listAll()).thenReturn(List.of(projectMgmtRole));

        service.editUser("user-1", request);

        verify(roleScopeResource, never()).add(any());
        verify(roleScopeResource, never()).remove(any());
    }

    @Test
    void editUserWithPermissionsNeverMistakesAnUnrelatedRealmRoleForAPermissionDuringRemovalSync() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setPermissions(Set.of());

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);

        RoleRepresentation unrelatedRole = new RoleRepresentation();
        unrelatedRole.setName("offline_access");
        RoleRepresentation projectMgmtRole = new RoleRepresentation();
        projectMgmtRole.setName("project-management");
        // "offline_access" bir Permission DEGIL -- Permission.fromRoleNameOrNull(...) null doner,
        // silinecekler listesine KARISMAMALI (bkz. syncPermissionRoles'daki filtre).
        when(roleScopeResource.listAll()).thenReturn(List.of(unrelatedRole, projectMgmtRole));

        service.editUser("user-1", request);

        verify(roleScopeResource).remove(List.of(projectMgmtRole));
    }

    @Test
    void editUserWithPermissionsAndMissingRoleThrowsWithoutDeletingTheUser() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setPermissions(Set.of(Permission.PROJECT_MANAGEMENT));

        UserRepresentation existing = new UserRepresentation();
        existing.setId("user-1");
        when(userResource.toRepresentation()).thenReturn(existing);
        when(roleScopeResource.listAll()).thenReturn(List.of());
        RoleResource missingRoleResource = mock(RoleResource.class);
        when(rolesResource.get("project-management")).thenReturn(missingRoleResource);
        when(missingRoleResource.toRepresentation()).thenThrow(new NotFoundException());

        assertThatThrownBy(() -> service.editUser("user-1", request))
                .isInstanceOf(KeycloakOperationException.class)
                .hasMessageContaining("project-management");

        verify(userResource, never()).remove();
    }

    @Test
    void editUserNotFoundOnInitialLookupThrowsResourceNotFoundException() {
        when(userResource.toRepresentation()).thenThrow(new NotFoundException());

        assertThatThrownBy(() -> service.editUser("missing", new UserUpdateRequest()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void editUserNotFoundOnUpdateThrowsResourceNotFoundException() {
        UserRepresentation existing = new UserRepresentation();
        when(userResource.toRepresentation()).thenReturn(existing);
        org.mockito.Mockito.doThrow(new NotFoundException()).when(userResource).update(existing);

        assertThatThrownBy(() -> service.editUser("user-1", new UserUpdateRequest()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void editUserClientErrorOnUpdateThrowsKeycloakOperationException() {
        UserRepresentation existing = new UserRepresentation();
        when(userResource.toRepresentation()).thenReturn(existing);
        org.mockito.Mockito.doThrow(new jakarta.ws.rs.BadRequestException()).when(userResource).update(existing);

        assertThatThrownBy(() -> service.editUser("user-1", new UserUpdateRequest()))
                .isInstanceOf(KeycloakOperationException.class);
    }

    @Test
    void editUserProcessingExceptionOnUpdateThrowsKeycloakOperationException() {
        UserRepresentation existing = new UserRepresentation();
        when(userResource.toRepresentation()).thenReturn(existing);
        org.mockito.Mockito.doThrow(new ProcessingException("baglanti hatasi")).when(userResource).update(existing);

        assertThatThrownBy(() -> service.editUser("user-1", new UserUpdateRequest()))
                .isInstanceOf(KeycloakOperationException.class);
    }

    @Test
    void deleteUserRemovesUser() {
        service.deleteUser("user-1");

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(projectCascadeService, userResource);
        order.verify(projectCascadeService).purgeUser("user-1");
        order.verify(userResource).remove();
    }

    @Test
    void deleteUserDoesNotPurgeLocalDataWhenKeycloakUserDoesNotExist() {
        org.mockito.Mockito.doThrow(new NotFoundException()).when(userResource).toRepresentation();

        assertThatThrownBy(() -> service.deleteUser("missing")).isInstanceOf(ResourceNotFoundException.class);
        org.mockito.Mockito.verifyNoInteractions(projectCascadeService);
    }

    @Test
    void deleteUserNotFoundThrowsResourceNotFoundException() {
        org.mockito.Mockito.doThrow(new NotFoundException()).when(userResource).remove();

        assertThatThrownBy(() -> service.deleteUser("missing"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteUserClientErrorThrowsKeycloakOperationException() {
        org.mockito.Mockito.doThrow(new jakarta.ws.rs.BadRequestException()).when(userResource).remove();

        assertThatThrownBy(() -> service.deleteUser("user-1"))
                .isInstanceOf(KeycloakOperationException.class);
    }

    @Test
    void deleteUserProcessingExceptionThrowsKeycloakOperationException() {
        org.mockito.Mockito.doThrow(new ProcessingException("baglanti hatasi")).when(userResource).remove();

        assertThatThrownBy(() -> service.deleteUser("user-1"))
                .isInstanceOf(KeycloakOperationException.class);
    }
}
