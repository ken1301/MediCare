package com.medicare.backend.features.careagent.agent.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.careagent.agent.AgentToolName;
import com.medicare.backend.features.careagent.draft.ActionDraftService;
import com.medicare.backend.features.careagent.draft.ActionDraftType;
import com.medicare.backend.features.careagent.dto.ActionDraftResponse;
import com.medicare.backend.features.careagent.dto.CreateActionDraftRequest;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Prepares the reviewed prescription again with another start date. Medicines never come from the model. */
@Component
@RequiredArgsConstructor
class MedicationDraftTool implements AgentTool {

    private static final int MAX_DAYS_AHEAD = 30;

    private final ActionDraftService drafts;
    private final CreatedDrafts createdDrafts;
    private final ObjectMapper objectMapper;

    @Override
    public AgentToolName name() {
        return AgentToolName.PREPARE_MEDICATION_DRAFT;
    }

    @Override
    public Set<AiChatDataCategory> requires() {
        return Set.of(AiChatDataCategory.MEDICATION_SCHEDULE);
    }

    @Override
    public boolean needsPrescription() {
        return true;
    }

    @Override
    public AgentToolResult run(AgentToolContext context, AgentArguments arguments) {
        arguments.allowOnly("startDate");
        LocalDate today = AgentDates.today();
        LocalDate startDate = arguments.date("startDate", today, today.plusDays(MAX_DAYS_AHEAD));
        if (context.prescriptionDraftId() == null) {
            return PrescriptionCheckTool.NO_PRESCRIPTION;
        }
        ActionDraftResponse prescription = drafts.get(context.prescriptionDraftId());
        switch (prescription.status()) {
            case CONFIRMED:
                return PrescriptionCheckTool.ALREADY_SAVED;
            case CANCELLED, EXPIRED:
                return PrescriptionCheckTool.NO_PRESCRIPTION;
            case PENDING:
                break;
        }

        ActionDraftResponse draft = drafts.create(context.profileId(), context.familyId(),
                new CreateActionDraftRequest(ActionDraftType.MEDICATION_BATCH,
                        createdDrafts.earlier(context, ActionDraftType.MEDICATION_BATCH),
                        moved(prescription.medications(), startDate), null));
        context.createdDraftIds().add(draft.id());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("prepared", true);
        data.put("type", ActionDraftType.MEDICATION_BATCH.name());
        data.put("medicineCount", draft.medications().size());
        data.put("startDate", startDate.toString());
        data.put("warnings", draft.check().items().stream()
                .flatMap(item -> item.findings().stream()).map(finding -> finding.code().name())
                .distinct().sorted().toList());
        return AgentToolResult.of(data, "Mình đã soạn sẵn lịch cho " + draft.medications().size()
                + " thuốc trong đơn, bắt đầu từ " + AgentDates.spoken(startDate)
                + "."
                // No detail: this tool may run without consent to read allergies.
                + (PrescriptionCheckTool.needsAttention(draft.check())
                        ? " Bản nháp có cảnh báo hoặc phần chưa đối chiếu được, hãy đọc kỹ." : "")
                + " Bạn xem rồi bấm xác nhận thì app mới lưu.", List.of());
    }

    /** All medicines move by the same number of days, so one that starts later still starts later. */
    private List<CreateMedicationRequest> moved(List<CreateMedicationRequest> medicines, LocalDate startDate) {
        long days = medicines.stream().map(CreateMedicationRequest::getStartDate).filter(Objects::nonNull)
                .min(LocalDate::compareTo)
                .map(earliest -> ChronoUnit.DAYS.between(earliest, startDate)).orElse(0L);
        return medicines.stream().map(medicine -> {
            CreateMedicationRequest copy = objectMapper.convertValue(medicine, CreateMedicationRequest.class);
            copy.setStartDate(medicine.getStartDate() == null ? startDate : medicine.getStartDate().plusDays(days));
            copy.setEndDate(medicine.getEndDate() == null ? null : medicine.getEndDate().plusDays(days));
            return copy;
        }).toList();
    }
}
