package com.rs.gridservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rs.gridservice.dto.RequestDraftUpsertRequest;
import com.rs.gridservice.entity.PageEntity;
import com.rs.gridservice.entity.ProjectEntity;
import com.rs.gridservice.exception.DraftConflictException;
import com.rs.gridservice.exception.InvalidCollectionException;
import com.rs.gridservice.exception.ResourceNotFoundException;
import com.rs.gridservice.repository.PageRepository;
import com.rs.gridservice.repository.ProjectRepository;
import com.rs.gridservice.repository.RequestDraftRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** RequestDraftServiceTest'in kapsamadigi dallar: sayfa sahipligi (kullanici), yaris kosulu, bos ownerType/ownerKey. */
@ExtendWith(MockitoExtension.class)
class RequestDraftServiceGapsTest {

    @Mock private RequestDraftRepository drafts;
    @Mock private ProjectRepository projects;
    @Mock private PageRepository pages;

    private RequestDraftService service;

    @BeforeEach
    void setUp() {
        service = new RequestDraftService(drafts, projects, pages, new RequestDraftSanitizer(new ObjectMapper()));
        ProjectEntity p = new ProjectEntity();
        p.setId("p1");
        p.setUserId("u1");
        when(projects.findById("p1")).thenReturn(Optional.of(p));
    }

    private static RequestDraftUpsertRequest req(String type, String key) {
        return new RequestDraftUpsertRequest(type, key, "{}", null);
    }

    @Test
    void pageOfAnotherUserInSameProjectIsRejected() {
        PageEntity page = new PageEntity();
        page.setProjectId("p1");
        page.setUserId("someone-else");
        when(pages.findById("pg")).thenReturn(Optional.of(page));

        assertThatThrownBy(() -> service.upsert("p1", "u1", req("PAGE", "pg")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void ownedPageIsAccepted() {
        PageEntity page = new PageEntity();
        page.setProjectId("p1");
        page.setUserId("u1");
        when(pages.findById("pg")).thenReturn(Optional.of(page));
        when(drafts.findByUserIdAndProjectIdAndOwnerTypeAndOwnerKey("u1", "p1", "PAGE", "pg")).thenReturn(Optional.empty());
        when(drafts.countByProjectIdAndUserId("p1", "u1")).thenReturn(0L);
        when(drafts.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.upsert("p1", "u1", req("PAGE", "pg")).getOwnerKey()).isEqualTo("pg");
    }

    @Test
    void concurrentCreateSurfacesAsConflict() {
        when(drafts.findByUserIdAndProjectIdAndOwnerTypeAndOwnerKey("u1", "p1", "CONSOLE_TAB", "k")).thenReturn(Optional.empty());
        when(drafts.countByProjectIdAndUserId("p1", "u1")).thenReturn(0L);
        when(drafts.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("unique"));

        assertThatThrownBy(() -> service.upsert("p1", "u1", req("CONSOLE_TAB", "k")))
                .isInstanceOf(DraftConflictException.class);
    }

    @Test
    void nullOwnerTypeIsRejected() {
        assertThatThrownBy(() -> service.delete("p1", "u1", null, "k"))
                .isInstanceOf(InvalidCollectionException.class);
    }

    @Test
    void deleteWithNullOwnerKeyLooksUpEmptyKeyAndDoesNothing() {
        when(drafts.findByUserIdAndProjectIdAndOwnerTypeAndOwnerKey("u1", "p1", "CONSOLE_TAB", "")).thenReturn(Optional.empty());

        service.delete("p1", "u1", "console_tab", null);

        org.mockito.Mockito.verify(drafts, org.mockito.Mockito.never()).delete(any());
    }
}
