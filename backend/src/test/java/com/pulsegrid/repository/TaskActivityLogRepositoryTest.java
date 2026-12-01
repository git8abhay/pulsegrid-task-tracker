package com.pulsegrid.repository;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class TaskActivityLogRepositoryTest {

    @Test
    void exposesOnlyAppendAndTimelineReadMethods() {
        Set<String> declaredMethods = Arrays.stream(TaskActivityLogRepository.class.getMethods())
                .map(Method::getName)
                .collect(Collectors.toSet());

        assertThat(declaredMethods).containsExactlyInAnyOrder(
                "save",
                "findByTaskIdOrderByCreatedAtAsc"
        );
    }
}
