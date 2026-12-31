package com.medicare.backend.features.careagent.agent.tool;

import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.service.AiChatInputSanitizer;
import com.medicare.backend.features.careagent.agent.AgentToolName;
import com.medicare.backend.features.careagent.agent.tool.AgentToolResult.MedicineDose;
import com.medicare.backend.features.careagent.check.CheckFinding;
import com.medicare.backend.features.careagent.check.CheckItem;
import com.medicare.backend.features.careagent.check.PrescriptionCheckResult;
import com.medicare.backend.features.careagent.draft.ActionDraftService;
import com.medicare.backend.features.careagent.dto.ActionDraftResponse;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class PrescriptionCheckTool implements AgentTool {

    static final AgentToolResult NO_PRESCRIPTION = AgentToolResult.error(AgentToolResult.NO_PRESCRIPTION,
            "Chưa có đơn thuốc nào đang chờ. Hướng dẫn người dùng quét đơn trước.");
    static final AgentToolResult ALREADY_SAVED = AgentToolResult.error(AgentToolResult.PRESCRIPTION_ALREADY_SAVED,
            "Đơn này đã được lưu vào lịch thuốc rồi.");

    private final ActionDraftService drafts;
    private final AiChatInputSanitizer sanitizer;

    @Override
    public AgentToolName name() {
        return AgentToolName.CHECK_PRESCRIPTION;
    }

    @Override
    public Set<AiChatDataCategory> requires() {
        return Set.of(AiChatDataCategory.MEDICATION_SCHEDULE, AiChatDataCategory.BASIC_HEALTH);
    }

    @Override
    public boolean needsPrescription() {
        return true;
    }

    @Override
    public AgentToolResult run(AgentToolContext context, AgentArguments arguments) {
        arguments.allowOnly();
        if (context.prescriptionDraftId() == null) {
            return NO_PRESCRIPTION;
        }
        ActionDraftResponse draft = drafts.get(context.prescriptionDraftId());
        switch (draft.status()) {
            case CONFIRMED:
                return ALREADY_SAVED;
            case CANCELLED, EXPIRED:
                return NO_PRESCRIPTION;
            case PENDING:
                break;
        }

        PrescriptionCheckResult check = draft.check();
        List<Map<String, Object>> rows = new ArrayList<>();
        List<MedicineDose> doses = new ArrayList<>();
        int flagged = 0;
        for (CheckItem item : check.items()) {
            CreateMedicationRequest medicine = draft.medications().get(item.index());
            String name = clean(item.medicineName());
            String written = clean(medicine.getDosage());
            String dose = DoseText.of(written, medicine.getDoseQuantity(), medicine.getDoseUnit());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("medicine", name);
            if (dose != null) {
                row.put("dose", dose);
            }
            row.put("findings", item.findings().stream().map(this::finding).toList());
            rows.add(row);
            flagged += item.findings().isEmpty() ? 0 : 1;
            doses.addAll(DoseText.known(name, written, medicine.getDoseQuantity(), medicine.getDoseUnit()));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("medicines", rows);
        data.put("allergyStatus", check.allergyStatus().name());
        // The note is free text the user wrote for themselves, so only its existence is reported.
        data.put("hasUncheckedAllergyNote", check.allergyNote() != null);
        data.put("uncheckedActiveMedicines", check.uncheckedActiveMedicines().stream().map(this::clean).toList());
        return AgentToolResult.of(data, "Đơn có " + rows.size() + " thuốc, "
                + (flagged == 0 ? "đối chiếu chưa thấy điều cần lưu ý." : flagged + " thuốc có điều cần lưu ý.")
                + " Hãy hỏi bác sĩ hoặc dược sĩ trước khi dùng.", doses);
    }

    private Map<String, Object> finding(CheckFinding finding) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", finding.code().name());
        if (finding.ingredient() != null) {
            row.put("ingredient", finding.ingredient());
        }
        if (finding.allergyLabel() != null) {
            row.put("allergy", finding.allergyLabel());
        }
        if (finding.otherMedicines() != null && !finding.otherMedicines().isEmpty()) {
            row.put("otherMedicines", finding.otherMedicines().stream().map(this::clean).toList());
        }
        return row;
    }

    private String clean(String text) {
        return sanitizer.sanitize(text).text();
    }
}
