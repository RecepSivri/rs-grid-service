package com.rs.gridservice.service.impl;

import com.rs.gridservice.exception.InvalidCollectionException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** validateVariables: dizi ogelerinin sekil kontrolundeki her dal. */
class JpaEnvServiceImplVariablesGapsTest {

    @Test
    void rejectsItemThatIsNotAnObject() {
        assertThatThrownBy(() -> JpaEnvServiceImpl.validateVariables("[1]")).isInstanceOf(InvalidCollectionException.class);
    }

    @Test
    void rejectsNonTextKey() {
        assertThatThrownBy(() -> JpaEnvServiceImpl.validateVariables("[{\"key\":1,\"value\":\"x\"}]"))
                .isInstanceOf(InvalidCollectionException.class);
    }

    @Test
    void rejectsNonTextValue() {
        assertThatThrownBy(() -> JpaEnvServiceImpl.validateVariables("[{\"key\":\"a\",\"value\":1}]"))
                .isInstanceOf(InvalidCollectionException.class);
    }
}
