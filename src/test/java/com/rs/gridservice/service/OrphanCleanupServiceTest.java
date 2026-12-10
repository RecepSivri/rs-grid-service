package com.rs.gridservice.service;

import com.rs.gridservice.repository.CollectionItemRepository;
import com.rs.gridservice.repository.PageFieldRepository;
import com.rs.gridservice.repository.PageRepository;
import com.rs.gridservice.repository.ProjectAuthRepository;
import com.rs.gridservice.repository.RegressionSuiteItemRepository;
import com.rs.gridservice.repository.RequestDraftRepository;
import com.rs.gridservice.repository.TestRunItemRepository;
import com.rs.gridservice.repository.TestRunRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrphanCleanupServiceTest {

    @Mock
    private PageRepository pageRepository;
    @Mock
    private PageFieldRepository pageFieldRepository;
    @Mock
    private CollectionItemRepository collectionItemRepository;
    @Mock
    private ProjectAuthRepository projectAuthRepository;
    @Mock
    private RegressionSuiteItemRepository regressionSuiteItemRepository;
    @Mock
    private TestRunRepository testRunRepository;
    @Mock
    private TestRunItemRepository testRunItemRepository;
    @Mock
    private RequestDraftRepository requestDraftRepository;
    @InjectMocks
    private OrphanCleanupService service;

    @Test
    void dryRunOnlyCounts() {
        when(pageRepository.countOrphaned()).thenReturn(1L);
        when(pageFieldRepository.countOrphaned()).thenReturn(2L);
        when(collectionItemRepository.countOrphaned()).thenReturn(3L);
        when(projectAuthRepository.countOrphaned()).thenReturn(4L);
        when(regressionSuiteItemRepository.countOrphaned()).thenReturn(5L);
        when(testRunRepository.countOrphaned()).thenReturn(6L);
        when(testRunItemRepository.countOrphaned()).thenReturn(7L);
        when(requestDraftRepository.countOrphanedByProject()).thenReturn(8L);
        when(requestDraftRepository.countOrphanedByPage()).thenReturn(9L);

        Map<String, Long> result = service.sweep(true);

        assertThat(result).containsEntry("page", 1L).containsEntry("page_field", 2L)
                .containsEntry("collection_item", 3L).containsEntry("project_auth", 4L)
                .containsEntry("regression_suite_item", 5L).containsEntry("test_run", 6L)
                .containsEntry("test_run_item", 7L).containsEntry("request_draft", 17L);
        verify(pageRepository, never()).deleteOrphaned();
    }

    @Test
    void realRunDeletesAndReportsDeletedCounts() {
        when(testRunItemRepository.deleteOrphaned()).thenReturn(1, 2);
        when(testRunRepository.deleteOrphaned()).thenReturn(3);
        when(regressionSuiteItemRepository.deleteOrphaned()).thenReturn(4);
        when(requestDraftRepository.deleteOrphanedByProject()).thenReturn(5);
        when(requestDraftRepository.deleteOrphanedByPage()).thenReturn(6);
        when(collectionItemRepository.deleteOrphaned()).thenReturn(7);
        when(projectAuthRepository.deleteOrphaned()).thenReturn(8);
        when(pageRepository.deleteOrphaned()).thenReturn(9);
        when(pageFieldRepository.deleteOrphaned()).thenReturn(10);

        Map<String, Long> result = service.sweep(false);

        assertThat(result).containsEntry("test_run_item", 1L).containsEntry("test_run", 3L)
                .containsEntry("test_run_item_after", 2L).containsEntry("regression_suite_item", 4L)
                .containsEntry("request_draft", 11L).containsEntry("collection_item", 7L)
                .containsEntry("project_auth", 8L).containsEntry("page", 9L).containsEntry("page_field", 10L);
        verify(pageRepository, never()).countOrphaned();
    }
}
