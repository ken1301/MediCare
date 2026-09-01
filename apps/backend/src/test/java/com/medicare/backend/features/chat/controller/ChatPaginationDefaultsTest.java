package com.medicare.backend.features.chat.controller;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class ChatPaginationDefaultsTest {

    @Test
    void familyMessagesUseCreatedAtAndIdAsDeterministicDefaultSort() throws NoSuchMethodException {
        PageableDefault pageableDefault = findPageableDefault(ChatController.class, "getMessages");

        assertThat(Arrays.asList(pageableDefault.sort()))
                .containsExactly("createdAt", "id");
        assertThat(pageableDefault.direction()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void groupMessagesUseCreatedAtAndIdAsDeterministicDefaultSort() throws NoSuchMethodException {
        PageableDefault pageableDefault = findPageableDefault(GroupChatController.class, "getGroupMessages");

        assertThat(Arrays.asList(pageableDefault.sort()))
                .containsExactly("createdAt", "id");
        assertThat(pageableDefault.direction()).isEqualTo(Sort.Direction.DESC);
    }

    private static PageableDefault findPageableDefault(Class<?> controllerType, String methodName)
            throws NoSuchMethodException {
        return Arrays.stream(getMethod(controllerType, methodName).getParameterAnnotations())
                .flatMap(Arrays::stream)
                .filter(PageableDefault.class::isInstance)
                .map(PageableDefault.class::cast)
                .findFirst()
                .orElseThrow(NoSuchMethodException::new);
    }

    private static Method getMethod(Class<?> controllerType, String methodName) throws NoSuchMethodException {
        return Arrays.stream(controllerType.getDeclaredMethods())
                .filter(method -> method.getName().equals(methodName))
                .findFirst()
                .orElseThrow(NoSuchMethodException::new);
    }
}