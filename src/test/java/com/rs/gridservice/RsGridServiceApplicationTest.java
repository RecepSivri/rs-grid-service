package com.rs.gridservice;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.SpringApplication;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;

/** main() yalnizca Spring'e devreder; gercek context (DB + Keycloak) ayaga kaldirmadan, devrin dogru sinif ve
 * argumanlarla yapildigini dogrular. */
class RsGridServiceApplicationTest {

    @Test
    void mainDelegatesToSpringApplicationWithItsOwnClassAndArguments() {
        String[] args = {"--server.port=0"};
        try (MockedStatic<SpringApplication> spring = mockStatic(SpringApplication.class)) {
            RsGridServiceApplication.main(args);

            spring.verify(() -> SpringApplication.run(RsGridServiceApplication.class, args));
        }
    }

    @Test
    void canBeInstantiatedAsConfigurationClass() {
        assertNotNull(new RsGridServiceApplication());
    }
}
