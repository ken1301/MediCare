package com.medicare.backend.features.community.controller;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.chat.repository.GroupChatMessageRepository;
import com.medicare.backend.features.community.repository.ArticleCommentRepository;
import com.medicare.backend.features.community.repository.GroupPostCommentRepository;
import com.medicare.backend.features.community.repository.GroupPostLikeRepository;
import com.medicare.backend.features.community.repository.GroupPostRepository;
import com.medicare.backend.features.community.repository.ReportTicketRepository;
import com.medicare.backend.features.community.service.CommunityKnowledgeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class AdminModerationControllerTest {

    @Mock private ReportTicketRepository reportTicketRepository;
    @Mock private GroupPostRepository groupPostRepository;
    @Mock private ArticleCommentRepository articleCommentRepository;
    @Mock private GroupChatMessageRepository groupChatMessageRepository;
    @Mock private CommunityKnowledgeService communityKnowledgeService;
    @Mock private GroupPostCommentRepository groupPostCommentRepository;
    @Mock private GroupPostLikeRepository groupPostLikeRepository;

    @InjectMocks
    private AdminModerationController controller;

    @Test
    void getReports_rejectsNegativePage() {
        assertThatThrownBy(() -> controller.getReports("PENDING", -1, 20))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(reportTicketRepository);
    }

    @Test
    void getReports_rejectsZeroOrOversizedPage() {
        assertThatThrownBy(() -> controller.getReports("PENDING", 0, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> controller.getReports("PENDING", 0, 101))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(reportTicketRepository);
    }
}
