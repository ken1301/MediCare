package com.medicare.backend.features.booking.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.booking.dto.request.SendConsultationMessageRequest;
import com.medicare.backend.features.booking.dto.response.ConsultationMessageResponse;

import java.util.List;
import org.springframework.data.domain.Pageable;

public interface ConsultationMessageService {
    List<ConsultationMessageResponse> getMessages(Long threadId);
    PageResponse<ConsultationMessageResponse> getMessagesPage(Long threadId, Pageable pageable);
    ConsultationMessageResponse sendMessage(Long threadId, SendConsultationMessageRequest request);
}
