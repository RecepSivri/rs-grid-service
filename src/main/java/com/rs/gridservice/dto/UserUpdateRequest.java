package com.rs.gridservice.dto;

import jakarta.validation.constraints.Email;
import lombok.Getter;
import lombok.Setter;

import java.util.Set;

/**
 * Mevcut bir kullaniciyi guncellerken kullanilan request body.
 * Alanlar opsiyoneldir; null gonderilen alanlar degistirilmez (partial update).
 */
@Getter
@Setter
public class UserUpdateRequest {

    @Email(message = "gecerli bir email giriniz")
    private String email;

    private String firstName;

    private String lastName;

    private Boolean enabled;

    /** Verilirse kullanicinin sifresi bu deger ile resetlenir. */
    private String password;

    private Boolean temporaryPassword;

    /** Verilirse kullanicinin admin rolu bu degere esitlenir (true: atanir, false: kaldirilir).
     * null birakilirsa mevcut admin durumu degismez. */
    private Boolean admin;

    /** Verilirse kullanicinin yetkileri TAM OLARAK bu kumeye esitlenir (kumede olmayanlar
     * kaldirilir, bos kume [] ikisini de kaldirir). null birakilirsa mevcut yetkiler degismez. */
    private Set<Permission> permissions;
}
