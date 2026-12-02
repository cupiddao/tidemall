package com.tidemall.order.infra;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JpaOrderRepositoryTest {

    @Test
    void likeContainsLowercasesAndEscapesWildcards() {
        assertThat(JpaOrderRepository.likeContains(" TM%_! ")).isEqualTo("%tm!%!_!!%");
    }

    @Test
    void likeContainsTreatsNullAndBlankAsMatchAll() {
        assertThat(JpaOrderRepository.likeContains(null)).isEqualTo("%%");
        assertThat(JpaOrderRepository.likeContains("   ")).isEqualTo("%%");
    }
}
