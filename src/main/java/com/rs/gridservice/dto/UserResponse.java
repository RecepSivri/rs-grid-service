package com.rs.gridservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Set;

/**
 * Keycloak UserRepresentation'in disariya acilan sadelestirilmis hali.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserResponse {

    private String id;
    private String username;
    private String email;
    private String firstName;
    private String lastName;
    private Boolean enabled;
    private Boolean emailVerified;
    private Long createdTimestamp;
    /** "admin" realm rolune sahip mi -- kullanicinin TEK yetki-tipi alani, Permission'dan BAGIMSIZ. */
    private Boolean admin;
    /** project-management/test-management realm rollerinden hangilerine sahip oldugu -- admin'den
     * bagimsiz, sifir/bir/iki olabilir. */
    private Set<Permission> permissions;
}
