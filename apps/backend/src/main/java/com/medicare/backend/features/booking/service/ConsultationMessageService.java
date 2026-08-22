package com.medicare.backend.features.booking.service;

import com.medicare.backend.features.booking.dto.request.SendConsultationMessageRequest;
import com.medicare.backend.features.booking.dto.response.ConsultationMessageResponse;

import java.util.List;

public interface ConsultationMessageService {
    List<ConsultationMessageResponse> getMessages(Long threadId);
    ConsultationMessageResponse sendMessage(Long threadId, SendConsultationMessageRequest request);
}
