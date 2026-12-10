package com.rs.gridservice.controller;

import com.rs.gridservice.service.OrphanCleanupService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminMaintenanceControllerTest {

    @Mock
    private OrphanCleanupService orphanCleanupService;
    @InjectMocks
    private AdminMaintenanceController controller;

    @Test
    void sweepOrphansDelegatesAndReturnsCounts() {
        Map<String, Long> counts = Map.of("page", 2L);
        when(orphanCleanupService.sweep(true)).thenReturn(counts);

        ResponseEntity<Map<String, Long>> response = controller.sweepOrphans(true);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isSameAs(counts);
    }
}
