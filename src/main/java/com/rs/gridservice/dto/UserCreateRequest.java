package com.rs.gridservice.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

import java.util.Set;

/**
 * Yeni bir Keycloak kullanicisi olustururken kullanilan request body.
 */
@Getter
@Setter
public class UserCreateRequest {

    @NotBlank(message = "username bos olamaz")
    private String username;

    @Email(message = "gecerli bir email giriniz")
    private String email;

    @NotBlank(message = "firstName bos olamaz")
    private String firstName;

    @NotBlank(message = "lastName bos olamaz")
    private String lastName;

    /** Kullanici olusturulduktan sonra aktif olsun mu? Varsayilan true. */
    private Boolean enabled = true;

    /**
     * Opsiyonel: verilirse kullaniciya bu sifre atanir.
     * Bos birakilirsa kullanici sifresiz olusturulur (orn. sadece SSO/federation ile giris).
     */
    private String password;

    /** true ise kullanici ilk girişte sifresini degistirmek zorunda kalir. */
    private Boolean temporaryPassword = true;

    /** Admin mi? Varsayilan false -- "admin" realm rolu olarak atanir. Belirtilmezse
     * (ya da false ise) kullanici normal bir kullanici olarak olusturulur. */
    private Boolean admin = false;

    /** Opsiyonel ek yetkiler (admin'den bagimsiz): project-management / test-management.
     * Belirtilmezse kullanici hic birine sahip olmadan olusturulur. */
    private Set<Permission> permissions = Set.of();
}
