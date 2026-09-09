package com.medicare.backend.features.community;

import com.medicare.backend.features.community.repository.ChatGroupRepository;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.EntityGraph;

import java.lang.reflect.Method;
import java.util.Collection;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CommunityGroupFetchPlanContractTest {

    @Test
    void groupSearch_fetchesLeadDoctorForFilteringAndResponseMapping() throws NoSuchMethodException {
        assertFetchesLeadDoctor(
                ChatGroupRepository.class.getMethod(
                        "searchGroups", String.class, String.class));
    }

    @Test
    void specialtyGroupLookup_fetchesLeadDoctorForArticleMetadata() throws NoSuchMethodException {
        assertFetchesLeadDoctor(
                ChatGroupRepository.class.getMethod(
                        "findByIsPrivateFalseAndCategoryInIgnoreCase", Collection.class));
    }

    @Test
    void memberGroupLookup_fetchesLeadDoctorForResponseMapping() throws NoSuchMethodException {
        Method method = UserGroupMembershipRepository.class.getMethod(
                "findAllByUserIdWithGroupOrderByJoinedAtDesc", Long.class);
        EntityGraph graph = method.getAnnotation(EntityGraph.class);

        assertNotNull(graph, "Member group list must declare a nested lead-doctor fetch plan");
        assertArrayEquals(new String[]{"group.leadDoctor"}, graph.attributePaths());
    }

    @Test
    void versionedMemberGroupPage_fetchesNestedLeadDoctor() throws NoSuchMethodException {
        Method method = UserGroupMembershipRepository.class.getMethod(
                "searchByUserId", Long.class, String.class, org.springframework.data.domain.Pageable.class);
        EntityGraph graph = method.getAnnotation(EntityGraph.class);

        assertNotNull(graph);
        assertArrayEquals(new String[]{"group", "group.leadDoctor"}, graph.attributePaths());
    }

    @Test
    void versionedGroupMemberPage_fetchesUser() throws NoSuchMethodException {
        Method method = UserGroupMembershipRepository.class.getMethod(
                "searchMembersByGroupId", Long.class, String.class, org.springframework.data.domain.Pageable.class);
        EntityGraph graph = method.getAnnotation(EntityGraph.class);

        assertNotNull(graph);
        assertArrayEquals(new String[]{"user"}, graph.attributePaths());
    }

    private void assertFetchesLeadDoctor(Method method) {
        EntityGraph graph = method.getAnnotation(EntityGraph.class);

        assertNotNull(graph, "Group list must declare an explicit lead-doctor fetch plan");
        assertArrayEquals(new String[]{"leadDoctor"}, graph.attributePaths());
    }
}
