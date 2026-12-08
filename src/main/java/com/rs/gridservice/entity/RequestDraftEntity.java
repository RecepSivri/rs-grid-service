package com.rs.gridservice.entity;

import com.rs.gridservice.crypto.EncryptedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * "request_draft" tablosu: bir kullanicinin bir projedeki KAYDEDILMEMIS istek calisma durumu (konsol sekmesi ya da
 * bir Page'in gomulu konsolu): method/path/header/govde/auth ayari. Kaydedilmis istekler zaten collection_item'da
 * durdugu icin onlarin ikinci bir kopyasi BURADA tutulmaz. Sahip her zaman JWT'deki kullanicidir (user_id); satir
 * kullanici, proje ya da (PAGE sahipliyse) sayfa silinince silinir (bkz. ProjectCascadeService). Gizli degerler
 * payload'a yazilmadan ONCE maskelenir (bkz. RequestDraftSanitizer); yazilanlar ayrica sutun duzeyinde sifrelenir.
 * version: iyimser kilit -- iki tarayici sekmesi birbirinin taslagini sessizce ezmesin.
 */
@Entity
@Table(
        name = "request_draft",
        uniqueConstraints = @UniqueConstraint(name = "uq_request_draft_owner", columnNames = {"user_id", "project_id", "owner_type", "owner_key"}),
        indexes = {
                @Index(name = "idx_request_draft_project", columnList = "project_id"),
                @Index(name = "idx_request_draft_user", columnList = "user_id"),
                @Index(name = "idx_request_draft_owner", columnList = "owner_type,owner_key")
        })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RequestDraftEntity {

    public static final String OWNER_CONSOLE_TAB = "CONSOLE_TAB";
    public static final String OWNER_PAGE = "PAGE";

    @Id
    private String id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @Column(name = "project_id", nullable = false)
    private String projectId;

    /** CONSOLE_TAB (konsol/istek sekmesi) ya da PAGE (sayfanin gomulu konsolu). */
    @Column(name = "owner_type", nullable = false, length = 16)
    private String ownerType;

    /** PAGE icin sayfa id'si; CONSOLE_TAB icin istemcinin sekme anahtari ("default" = paylasilan konsol). */
    @Column(name = "owner_key", nullable = false, length = 200)
    private String ownerKey;

    /** Istemcinin sahip oldugu RequestSpec benzeri JSON; gizlileri maskelenmis, sutun duzeyinde sifrelenmis. */
    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "payload", columnDefinition = "text")
    private String payload;

    @Column(name = "updated_at", nullable = false)
    private long updatedAt;

    @Version
    private Long version;
}
