package com.rs.gridservice.service.impl;

import com.rs.gridservice.config.KeycloakProperties;
import com.rs.gridservice.exception.KeycloakOperationException;
import com.rs.gridservice.service.ProjectCascadeService;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ProcessingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UserResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** deleteUser'in ILK Keycloak okumasindaki (silmeden once varlik kontrolu) hata dallari. */
@ExtendWith(MockitoExtension.class)
class KeycloakUserServiceImplDeleteGapsTest {

    private static final String REALM = "user-service";

    @Mock private Keycloak keycloakAdminClient;
    @Mock private RealmResource realmResource;
    @Mock private UsersResource usersResource;
    @Mock private UserResource userResource;
    @Mock private ProjectCascadeService projectCascadeService;

    private KeycloakUserServiceImpl service;

    @BeforeEach
    void setUp() {
        KeycloakProperties properties = new KeycloakProperties();
        properties.setRealm(REALM);
        service = new KeycloakUserServiceImpl(keycloakAdminClient, properties, projectCascadeService);
        lenient().when(keycloakAdminClient.realm(REALM)).thenReturn(realmResource);
        lenient().when(realmResource.users()).thenReturn(usersResource);
        lenient().when(usersResource.get(anyString())).thenReturn(userResource);
    }

    @Test
    void clientErrorWhileCheckingExistenceDoesNotPurgeLocalData() {
        doThrow(new BadRequestException()).when(userResource).toRepresentation();

        assertThatThrownBy(() -> service.deleteUser("user-1")).isInstanceOf(KeycloakOperationException.class);
        verifyNoInteractions(projectCascadeService);
    }

    @Test
    void connectionErrorWhileCheckingExistenceDoesNotPurgeLocalData() {
        when(userResource.toRepresentation()).thenThrow(new ProcessingException("baglanti hatasi"));

        assertThatThrownBy(() -> service.deleteUser("user-1")).isInstanceOf(KeycloakOperationException.class);
        verifyNoInteractions(projectCascadeService);
    }
}
