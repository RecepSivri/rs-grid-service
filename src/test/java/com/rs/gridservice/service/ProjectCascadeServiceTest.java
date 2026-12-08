package com.rs.gridservice.service;

import com.rs.gridservice.entity.ProjectEntity;
import com.rs.gridservice.repository.CollectionItemRepository;
import com.rs.gridservice.repository.EnvRepository;
import com.rs.gridservice.repository.PageFieldRepository;
import com.rs.gridservice.repository.PageRepository;
import com.rs.gridservice.repository.ProjectAuthRepository;
import com.rs.gridservice.repository.ProjectRepository;
import com.rs.gridservice.repository.RegressionSuiteItemRepository;
import com.rs.gridservice.repository.RequestDraftRepository;
import com.rs.gridservice.repository.TestRunItemRepository;
import com.rs.gridservice.repository.TestRunRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectCascadeServiceTest {

    @Mock private ProjectRepository projectRepository;
    @Mock private PageRepository pageRepository;
    @Mock private PageFieldRepository pageFieldRepository;
    @Mock private CollectionItemRepository collectionItemRepository;
    @Mock private ProjectAuthRepository projectAuthRepository;
    @Mock private RegressionSuiteItemRepository regressionSuiteItemRepository;
    @Mock private TestRunRepository testRunRepository;
    @Mock private TestRunItemRepository testRunItemRepository;
    @Mock private RequestDraftRepository requestDraftRepository;
    @Mock private EnvRepository envRepository;

    @InjectMocks
    private ProjectCascadeService service;

    @Test
    void purgeProjectDeletesChildrenBeforeProject() {
        when(pageRepository.findIdsByProjectId("p1")).thenReturn(List.of("a", "b"));
        service.purgeProject("p1");

        InOrder o = inOrder(testRunItemRepository, testRunRepository, regressionSuiteItemRepository,
                pageFieldRepository, requestDraftRepository, pageRepository, collectionItemRepository,
                projectAuthRepository, projectRepository);
        o.verify(testRunItemRepository).deleteAllByProjectId("p1");
        o.verify(testRunRepository).deleteAllByProjectId("p1");
        o.verify(regressionSuiteItemRepository).deleteAllByProjectId("p1");
        o.verify(pageFieldRepository).deleteAllByPageIdIn(List.of("a", "b"));
        o.verify(requestDraftRepository).deleteAllByProjectId("p1");
        o.verify(pageRepository).deleteAllByProjectId("p1");
        o.verify(collectionItemRepository).deleteAllByProjectId("p1");
        o.verify(projectAuthRepository).deleteAllByProjectId("p1");
        o.verify(projectRepository).deleteByIdBulk("p1");
    }

    @Test
    void purgeProjectSkipsFieldDeleteWhenNoPagesAndAuthMissing() {
        when(pageRepository.findIdsByProjectId("p1")).thenReturn(List.of());

        service.purgeProject("p1");

        verify(pageFieldRepository, never()).deleteAllByPageIdIn(any());
        verify(projectRepository).deleteByIdBulk("p1");
    }

    @Test
    void purgeUserRemovesProjectsStrayPagesEnvsAndDrafts() {
        ProjectEntity project = new ProjectEntity();
        project.setId("p1");
        when(projectRepository.findByUserId("u1")).thenReturn(List.of(project));
        when(pageRepository.findIdsByProjectId("p1")).thenReturn(List.of());
        when(pageRepository.findIdsByUserId("u1")).thenReturn(List.of("x"));

        service.purgeUser("u1");

        verify(projectRepository).deleteByIdBulk("p1");
        verify(pageFieldRepository).deleteAllByPageIdIn(List.of("x"));
        verify(pageRepository).deleteAllByUserId("u1");
        verify(envRepository).deleteAllByUserId("u1");
        verify(requestDraftRepository).deleteAllByUserId("u1");
        verify(projectRepository).deleteAllByUserId("u1");
    }

    @Test
    void purgeUserWithNothingStillClearsEnvsAndDrafts() {
        when(projectRepository.findByUserId("u1")).thenReturn(List.of());
        when(pageRepository.findIdsByUserId("u1")).thenReturn(List.of());

        service.purgeUser("u1");

        verify(pageRepository, never()).deleteAllByUserId(any());
        verify(envRepository).deleteAllByUserId("u1");
        verify(requestDraftRepository).deleteAllByUserId("u1");
    }
}
