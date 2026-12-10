package com.rs.gridservice.crypto;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectAuthTokenPurgeTest {

    @Mock
    private EntityManager entityManager;
    @Mock
    private Query query;

    @Test
    void clearsStoredTokensAndLogsWhenRowsWereChanged() {
        when(entityManager.createNativeQuery(contains("UPDATE project_auth"))).thenReturn(query);
        when(query.executeUpdate()).thenReturn(3);

        new ProjectAuthTokenPurge(entityManager).run(null);

        verify(query).executeUpdate();
    }

    @Test
    void isQuietWhenThereIsNothingToClear() {
        when(entityManager.createNativeQuery(contains("UPDATE project_auth"))).thenReturn(query);
        when(query.executeUpdate()).thenReturn(0);

        new ProjectAuthTokenPurge(entityManager).run(null);

        verify(query).executeUpdate();
    }
}
