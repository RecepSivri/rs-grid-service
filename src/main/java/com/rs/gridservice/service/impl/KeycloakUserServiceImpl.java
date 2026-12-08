package com.rs.gridservice.service.impl;

import com.rs.gridservice.config.KeycloakProperties;
import com.rs.gridservice.dto.Permission;
import com.rs.gridservice.dto.UserCreateRequest;
import com.rs.gridservice.dto.UserResponse;
import com.rs.gridservice.dto.UserUpdateRequest;
import com.rs.gridservice.exception.KeycloakOperationException;
import com.rs.gridservice.exception.ResourceNotFoundException;
import com.rs.gridservice.exception.UserAlreadyExistsException;
import com.rs.gridservice.service.UserService;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.core.Response;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.keycloak.admin.client.CreatedResponseUtil;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.UserResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Keycloak Admin REST API'sini (keycloak-admin-client uzerinden) wrap eden
 * kullanici yonetim servisi implementasyonu.
 *
 * Butun operasyonlar, application.yml -> rs-grid.keycloak.realm altinda
 * tanimli realm uzerinde calisir.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KeycloakUserServiceImpl implements UserService {

    private final Keycloak keycloakAdminClient;
    private final KeycloakProperties keycloakProperties;
    private final com.rs.gridservice.service.ProjectCascadeService projectCascadeService;

    private UsersResource usersResource() {
        return keycloakAdminClient.realm(keycloakProperties.getRealm()).users();
    }

    @Override
    public UserResponse addUser(UserCreateRequest request) {
        UserRepresentation representation = new UserRepresentation();
        representation.setUsername(request.getUsername());
        representation.setEmail(request.getEmail());
        representation.setFirstName(request.getFirstName());
        representation.setLastName(request.getLastName());
        representation.setEnabled(Boolean.TRUE.equals(request.getEnabled()) || request.getEnabled() == null);

        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            CredentialRepresentation credential = new CredentialRepresentation();
            credential.setType(CredentialRepresentation.PASSWORD);
            credential.setValue(request.getPassword());
            credential.setTemporary(request.getTemporaryPassword() == null || request.getTemporaryPassword());
            representation.setCredentials(Collections.singletonList(credential));
        }

        try (Response response = usersResource().create(representation)) {
            if (response.getStatus() == 201) {
                String userId = CreatedResponseUtil.getCreatedId(response);
                syncAdminRole(userId, Boolean.TRUE.equals(request.getAdmin()), true);
                syncPermissionRoles(userId, request.getPermissions(), true);
                log.info("Keycloak kullanicisi olusturuldu: username={}, id={}, admin={}",
                        request.getUsername(), userId, request.getAdmin());
                return getUser(userId);
            }
            if (response.getStatus() == 409) {
                throw new UserAlreadyExistsException(
                        "'" + request.getUsername() + "' kullanici adi (veya email) zaten kullaniliyor");
            }
            throw new KeycloakOperationException(
                    "Kullanici olusturulamadi, Keycloak status=" + response.getStatus(), null);
        } catch (ProcessingException e) {
            throw new KeycloakOperationException("Keycloak'a baglanilamadi", e);
        }
    }

    @Override
    public UserResponse getUser(String userId) {
        try {
            UserRepresentation representation = usersResource().get(userId).toRepresentation();
            return toResponse(representation);
        } catch (NotFoundException e) {
            throw new ResourceNotFoundException("Kullanici bulunamadi: id=" + userId);
        } catch (ProcessingException e) {
            throw new KeycloakOperationException("Keycloak'a baglanilamadi", e);
        }
    }

    @Override
    public List<UserResponse> getAllUsers(int first, int max, String search) {
        try {
            List<UserRepresentation> representations = (search == null || search.isBlank())
                    ? usersResource().list(first, max)
                    : usersResource().search(search, first, max);

            return representations.stream()
                    .map(this::toResponse)
                    .toList();
        } catch (ProcessingException e) {
            throw new KeycloakOperationException("Keycloak'a baglanilamadi", e);
        }
    }

    @Override
    public UserResponse editUser(String userId, UserUpdateRequest request) {
        UserResource userResource = usersResource().get(userId);
        UserRepresentation representation;
        try {
            representation = userResource.toRepresentation();
        } catch (NotFoundException e) {
            throw new ResourceNotFoundException("Kullanici bulunamadi: id=" + userId);
        }

        if (request.getEmail() != null) {
            representation.setEmail(request.getEmail());
        }
        if (request.getFirstName() != null) {
            representation.setFirstName(request.getFirstName());
        }
        if (request.getLastName() != null) {
            representation.setLastName(request.getLastName());
        }
        if (request.getEnabled() != null) {
            representation.setEnabled(request.getEnabled());
        }

        try {
            userResource.update(representation);

            if (request.getPassword() != null && !request.getPassword().isBlank()) {
                CredentialRepresentation credential = new CredentialRepresentation();
                credential.setType(CredentialRepresentation.PASSWORD);
                credential.setValue(request.getPassword());
                credential.setTemporary(request.getTemporaryPassword() == null || request.getTemporaryPassword());
                userResource.resetPassword(credential);
            }

            if (request.getAdmin() != null) {
                syncAdminRole(userId, request.getAdmin(), false);
            }
            if (request.getPermissions() != null) {
                syncPermissionRoles(userId, request.getPermissions(), false);
            }

            log.info("Keycloak kullanicisi guncellendi: id={}", userId);
            return getUser(userId);
        } catch (NotFoundException e) {
            throw new ResourceNotFoundException("Kullanici bulunamadi: id=" + userId);
        } catch (ClientErrorException e) {
            throw new KeycloakOperationException(
                    "Kullanici guncellenemedi, Keycloak status=" + e.getResponse().getStatus(), e);
        } catch (ProcessingException e) {
            throw new KeycloakOperationException("Keycloak'a baglanilamadi", e);
        }
    }

    @Override
    public void deleteUser(String userId) {
        // Once kullanicinin VAR oldugu dogrulanir (yanlis id ile baskasinin verisi silinmesin / 404 donerken veri gitmesin),
        // sonra YEREL veri (projeler ve tum alt kayitlari, env, taslaklar) tek islemde silinir, EN SON Keycloak kullanicisi.
        // Keycloak silmesi hata verirse kullanici durur ama verisizdir; tekrar denemek guvenli.
        try {
            usersResource().get(userId).toRepresentation();
        } catch (NotFoundException e) {
            throw new ResourceNotFoundException("Kullanici bulunamadi: id=" + userId);
        } catch (ClientErrorException e) {
            throw new KeycloakOperationException(
                    "Kullanici okunamadi, Keycloak status=" + e.getResponse().getStatus(), e);
        } catch (ProcessingException e) {
            throw new KeycloakOperationException("Keycloak'a baglanilamadi", e);
        }
        projectCascadeService.purgeUser(userId);
        try {
            usersResource().get(userId).remove();
            log.info("Keycloak kullanicisi silindi: id={}", userId);
        } catch (NotFoundException e) {
            throw new ResourceNotFoundException("Kullanici bulunamadi: id=" + userId);
        } catch (ClientErrorException e) {
            throw new KeycloakOperationException(
                    "Kullanici silinemedi, Keycloak status=" + e.getResponse().getStatus(), e);
        } catch (ProcessingException e) {
            throw new KeycloakOperationException("Keycloak'a baglanilamadi", e);
        }
    }

    private UserResponse toResponse(UserRepresentation representation) {
        return UserResponse.builder()
                .id(representation.getId())
                .username(representation.getUsername())
                .email(representation.getEmail())
                .firstName(representation.getFirstName())
                .lastName(representation.getLastName())
                .enabled(representation.isEnabled())
                .emailVerified(representation.isEmailVerified())
                .createdTimestamp(representation.getCreatedTimestamp())
                .admin(resolveAdmin(representation.getId()))
                .permissions(resolvePermissions(representation.getId()))
                .build();
    }

    private static final String ADMIN_ROLE_NAME = "admin";

    private boolean hasAdminRole(List<RoleRepresentation> roles) {
        return roles.stream().anyMatch(r -> ADMIN_ROLE_NAME.equals(r.getName()));
    }

    /** Kullanicinin "admin" realm rolune sahip olup olmadigini dondurur. */
    private boolean resolveAdmin(String userId) {
        return hasAdminRole(usersResource().get(userId).roles().realmLevel().listAll());
    }

    /** Kullanicinin "admin" realm rolunu TAM OLARAK "desiredAdmin"e esitler (atar/kaldirir) --
     * zaten istenen durumdaysa HICBIR Keycloak cagrisi yapmadan hemen doner. "deleteUserOnMissingRole"
     * sadece addUser'dan (yeni olusturulan kullaniciyi, syncPermissionRoles ile AYNI kuralla,
     * yari-olusmus birakmamak icin) true gecilir -- editUser'da zaten var olan bir kullaniciyi silmeyiz. */
    private void syncAdminRole(String userId, boolean desiredAdmin, boolean deleteUserOnMissingRole) {
        List<RoleRepresentation> current = usersResource().get(userId).roles().realmLevel().listAll();
        boolean currentlyAdmin = hasAdminRole(current);
        if (desiredAdmin == currentlyAdmin) {
            return;
        }
        if (desiredAdmin) {
            RoleRepresentation role;
            try {
                role = keycloakAdminClient.realm(keycloakProperties.getRealm())
                        .roles().get(ADMIN_ROLE_NAME).toRepresentation();
            } catch (NotFoundException e) {
                if (deleteUserOnMissingRole) {
                    usersResource().get(userId).remove();
                }
                throw new KeycloakOperationException(
                        "'" + ADMIN_ROLE_NAME + "' realm rolu Keycloak'ta bulunamadi. "
                                + "Once Keycloak'ta bu rolu olusturmaniz gerekiyor (Realm roles -> Create role)."
                                + (deleteUserOnMissingRole ? " Kullanici olusturulmadi." : ""), e);
            }
            usersResource().get(userId).roles().realmLevel().add(Collections.singletonList(role));
        } else {
            // currentlyAdmin true ise bu rol "current" icinde olmak ZORUNDA (hasAdminRole ayni
            // listeden turetildi), orElseThrow() sadece Optional'i RoleRepresentation'a cevirir.
            RoleRepresentation currentAdminRole = current.stream()
                    .filter(r -> ADMIN_ROLE_NAME.equals(r.getName()))
                    .findFirst()
                    .orElseThrow();
            usersResource().get(userId).roles().realmLevel().remove(Collections.singletonList(currentAdminRole));
        }
    }

    /** Kullanicinin sahip oldugu project-management/test-management realm rollerini dondurur
     * ("admin" rolu bu kumeye dahil edilmez, bkz. Permission.fromRoleNameOrNull). */
    private Set<Permission> resolvePermissions(String userId) {
        List<RoleRepresentation> roles = usersResource().get(userId).roles().realmLevel().listAll();
        return roles.stream()
                .map(RoleRepresentation::getName)
                .map(Permission::fromRoleNameOrNull)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    /** Kullanicinin project-management/test-management rollerini TAM OLARAK "desired" kumesine
     * esitler (eksikleri ekler, fazlalari kaldirir). "deleteUserOnMissingRole" sadece addUser'dan
     * (yeni olusturulan kullaniciyi, syncAdminRole ile AYNI kuralla, yari-olusmus birakmamak
     * icin) true gecilir -- editUser'da zaten var olan bir kullaniciyi silmeyiz. */
    private void syncPermissionRoles(String userId, Set<Permission> desired, boolean deleteUserOnMissingRole) {
        Set<Permission> target = desired == null ? Set.of() : desired;
        List<RoleRepresentation> current = usersResource().get(userId).roles().realmLevel().listAll();
        Set<Permission> currentPermissions = current.stream()
                .map(RoleRepresentation::getName)
                .map(Permission::fromRoleNameOrNull)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());

        List<RoleRepresentation> toAdd = new ArrayList<>();
        for (Permission permission : target) {
            if (currentPermissions.contains(permission)) {
                continue;
            }
            try {
                toAdd.add(keycloakAdminClient.realm(keycloakProperties.getRealm())
                        .roles().get(permission.roleName()).toRepresentation());
            } catch (NotFoundException e) {
                if (deleteUserOnMissingRole) {
                    usersResource().get(userId).remove();
                }
                throw new KeycloakOperationException(
                        "'" + permission.roleName() + "' realm rolu Keycloak'ta bulunamadi. "
                                + "Once Keycloak'ta bu rolu olusturmaniz gerekiyor (Realm roles -> Create role)."
                                + (deleteUserOnMissingRole ? " Kullanici olusturulmadi." : ""), e);
            }
        }
        if (!toAdd.isEmpty()) {
            usersResource().get(userId).roles().realmLevel().add(toAdd);
        }

        List<RoleRepresentation> toRemove = current.stream()
                .filter(r -> {
                    Permission permission = Permission.fromRoleNameOrNull(r.getName());
                    return permission != null && !target.contains(permission);
                })
                .toList();
        if (!toRemove.isEmpty()) {
            usersResource().get(userId).roles().realmLevel().remove(toRemove);
        }
    }
}
