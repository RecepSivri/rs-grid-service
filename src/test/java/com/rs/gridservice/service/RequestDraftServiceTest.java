package com.rs.gridservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rs.gridservice.dto.RequestDraftResponse;
import com.rs.gridservice.dto.RequestDraftUpsertRequest;
import com.rs.gridservice.entity.PageEntity;
import com.rs.gridservice.entity.ProjectEntity;
import com.rs.gridservice.entity.RequestDraftEntity;
import com.rs.gridservice.exception.DraftConflictException;
import com.rs.gridservice.exception.InvalidCollectionException;
import com.rs.gridservice.exception.ResourceNotFoundException;
import com.rs.gridservice.repository.PageRepository;
import com.rs.gridservice.repository.ProjectRepository;
import com.rs.gridservice.repository.RequestDraftRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RequestDraftServiceTest {

    @Mock private RequestDraftRepository drafts;
    @Mock private ProjectRepository projects;
    @Mock private PageRepository pages;

    private RequestDraftService service;

    @BeforeEach
    void setUp() {
        service = new RequestDraftService(drafts, projects, pages, new RequestDraftSanitizer(new ObjectMapper()));
    }

    private void ownedProject() {
        ProjectEntity p = new ProjectEntity();
        p.setId("p1");
        p.setUserId("u1");
        when(projects.findById("p1")).thenReturn(Optional.of(p));
    }

    private RequestDraftUpsertRequest req(String type, String key, String payload, Long version) {
        return new RequestDraftUpsertRequest(type, key, payload, version);
    }

    @Test
    void listRejectsForeignProject() {
        ProjectEntity p = new ProjectEntity();
        p.setUserId("other");
        when(projects.findById("p1")).thenReturn(Optional.of(p));
        assertThatThrownBy(() -> service.list("p1", "u1")).isInstanceOf(ResourceNotFoundException.class);
        verify(drafts, never()).findByProjectIdAndUserId(any(), any());
    }

    @Test
    void createMasksSecretsBeforeSaving() {
        ownedProject();
        when(drafts.findByUserIdAndProjectIdAndOwnerTypeAndOwnerKey("u1", "p1", "CONSOLE_TAB", "default")).thenReturn(Optional.empty());
        when(drafts.countByProjectIdAndUserId("p1", "u1")).thenReturn(0L);
        when(drafts.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        RequestDraftResponse out = service.upsert("p1", "u1",
                req("console_tab", "default", "{\"auth\":{\"token\":\"real-secret\"}}", null));

        ArgumentCaptor<RequestDraftEntity> cap = ArgumentCaptor.forClass(RequestDraftEntity.class);
        verify(drafts).saveAndFlush(cap.capture());
        assertThat(cap.getValue().getPayload()).doesNotContain("real-secret").contains(RequestDraftSanitizer.MASK);
        assertThat(cap.getValue().getUserId()).isEqualTo("u1");
        assertThat(out.getOwnerType()).isEqualTo("CONSOLE_TAB");
    }

    @Test
    void updateWithMatchingVersionSucceedsAndMismatchConflicts() {
        ownedProject();
        RequestDraftEntity existing = RequestDraftEntity.builder().id("d1").userId("u1").projectId("p1")
                .ownerType("CONSOLE_TAB").ownerKey("k").payload("{}").version(3L).build();
        when(drafts.findByUserIdAndProjectIdAndOwnerTypeAndOwnerKey("u1", "p1", "CONSOLE_TAB", "k")).thenReturn(Optional.of(existing));
        when(drafts.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        service.upsert("p1", "u1", req("CONSOLE_TAB", "k", "{\"a\":1}", 3L));
        assertThat(existing.getPayload()).isEqualTo("{\"a\":1}");

        assertThatThrownBy(() -> service.upsert("p1", "u1", req("CONSOLE_TAB", "k", "{}", 2L)))
                .isInstanceOf(DraftConflictException.class);
    }

    @Test
    void createWithVersionButNoRowConflicts() {
        ownedProject();
        when(drafts.findByUserIdAndProjectIdAndOwnerTypeAndOwnerKey(any(), any(), any(), any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.upsert("p1", "u1", req("CONSOLE_TAB", "k", "{}", 1L)))
                .isInstanceOf(DraftConflictException.class);
    }

    @Test
    void enforcesLimits() {
        ownedProject();
        when(drafts.findByUserIdAndProjectIdAndOwnerTypeAndOwnerKey(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(drafts.countByProjectIdAndUserId("p1", "u1")).thenReturn(50L);
        assertThatThrownBy(() -> service.upsert("p1", "u1", req("CONSOLE_TAB", "k", "{}", null)))
                .isInstanceOf(InvalidCollectionException.class);
        String huge = "{\"a\":\"" + "x".repeat(RequestDraftService.MAX_PAYLOAD_CHARS) + "\"}";
        assertThatThrownBy(() -> service.upsert("p1", "u1", req("CONSOLE_TAB", "k", huge, null)))
                .isInstanceOf(InvalidCollectionException.class);
        assertThatThrownBy(() -> service.upsert("p1", "u1", req("BOGUS", "k", "{}", null)))
                .isInstanceOf(InvalidCollectionException.class);
        assertThatThrownBy(() -> service.upsert("p1", "u1", req("CONSOLE_TAB", "   ", "{}", null)))
                .isInstanceOf(InvalidCollectionException.class);
    }

    @Test
    void pageOwnerMustBelongToProjectAndUser() {
        ownedProject();
        PageEntity foreign = new PageEntity();
        foreign.setProjectId("other-project");
        foreign.setUserId("u1");
        when(pages.findById("pg")).thenReturn(Optional.of(foreign));
        assertThatThrownBy(() -> service.upsert("p1", "u1", req("PAGE", "pg", "{}", null)))
                .isInstanceOf(ResourceNotFoundException.class);
        when(pages.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.upsert("p1", "u1", req("PAGE", "missing", "{}", null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteRemovesOnlyOwnRow() {
        ownedProject();
        RequestDraftEntity existing = RequestDraftEntity.builder().id("d1").build();
        when(drafts.findByUserIdAndProjectIdAndOwnerTypeAndOwnerKey("u1", "p1", "PAGE", "pg")).thenReturn(Optional.of(existing));
        service.delete("p1", "u1", "page", "pg");
        verify(drafts).delete(existing);
    }

    @Test
    void listReturnsMappedRows() {
        ownedProject();
        when(drafts.findByProjectIdAndUserId("p1", "u1")).thenReturn(List.of(
                RequestDraftEntity.builder().id("d1").projectId("p1").ownerType("PAGE").ownerKey("pg").payload("{}").version(0L).build()));
        assertThat(service.list("p1", "u1")).hasSize(1);
    }
}
