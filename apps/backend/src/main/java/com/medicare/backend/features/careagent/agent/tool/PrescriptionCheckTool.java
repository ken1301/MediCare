package com.medicare.backend.features.careagent.agent.tool;

import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.service.AiChatInputSanitizer;
import com.medicare.backend.features.careagent.agent.AgentToolName;
import com.medicare.backend.features.careagent.agent.tool.AgentToolResult.MedicineDose;
import com.medicare.backend.features.careagent.check.CheckFinding;
import com.medicare.backend.features.careagent.check.CheckFindingCode;
import com.medicare.backend.features.careagent.check.CheckItem;
import com.medicare.backend.features.careagent.check.PrescriptionCheckResult;
import com.medicare.backend.features.careagent.draft.ActionDraftService;
import com.medicare.backend.features.careagent.dto.ActionDraftResponse;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
        Set<String> allergic = new LinkedHashSet<>();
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
            row.put("findings", item.findings().stream()
                    .map(finding -> finding(finding, name)).toList());
            rows.add(row);
            if (item.findings().stream().anyMatch(finding -> finding.code() == CheckFindingCode.ALLERGY_MATCH)) {
                allergic.add(name);
            }
            flagged += item.findings().isEmpty() ? 0 : 1;
            doses.addAll(DoseText.known(name, written, medicine.getDoseQuantity(), medicine.getDoseUnit()));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("medicines", rows);
        data.put("allergyStatus", check.allergyStatus().name());
        // The note is free text the user wrote for themselves, so only its existence is reported.
        data.put("hasUncheckedAllergyNote", check.allergyNote() != null);
        data.put("uncheckedActiveMedicines", check.uncheckedActiveMedicines().stream().map(this::clean).toList());
        Stream.concat(check.uncheckedActiveMedicines().stream(), check.items().stream()
                        .flatMap(item -> item.findings().stream())
                        .flatMap(finding -> Stream.ofNullable(finding.otherMedicines()).flatMap(List::stream)))
                .distinct().forEach(name -> doses.add(new MedicineDose(clean(name), null)));

        List<String> notes = new ArrayList<>();
        if (!allergic.isEmpty()) {
            notes.add("Trùng với dị ứng đã khai: " + String.join(", ", allergic) + ".");
        }
        if (check.allergyStatus() == DrugAllergyStatus.NOT_DECLARED) {
            notes.add("Hồ sơ chưa khai dị ứng thuốc nên phần dị ứng chưa đối chiếu được.");
        }
        if (check.allergyNote() != null) {
            notes.add("Ghi chú dị ứng tự viết trong hồ sơ chưa được đối chiếu.");
        }
        if (!check.uncheckedActiveMedicines().isEmpty()) {
            notes.add("Chưa đối chiếu được với " + check.uncheckedActiveMedicines().size() + " thuốc đang dùng.");
        }
        String outcome = flagged > 0 ? flagged + " thuốc có điều cần lưu ý."
                : notes.isEmpty() ? "đối chiếu chưa thấy điều cần lưu ý." : "nhưng chưa đối chiếu được hết.";
        return AgentToolResult.of(data, "Đơn có " + rows.size() + " thuốc, " + outcome
                + notes.stream().map(note -> " " + note).collect(Collectors.joining())
                + " Hãy hỏi bác sĩ hoặc dược sĩ trước khi dùng.", doses);
    }

    /** Whether the user has something to read before confirming. */
    static boolean needsAttention(PrescriptionCheckResult check) {
        return check.items().stream().anyMatch(item -> !item.findings().isEmpty())
                || check.allergyStatus() == DrugAllergyStatus.NOT_DECLARED
                || check.allergyNote() != null
                || !check.uncheckedActiveMedicines().isEmpty();
    }

    private Map<String, Object> finding(CheckFinding finding, String medicine) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", finding.code().name());
        if (finding.ingredient() != null) {
            row.put("ingredient", finding.ingredient());
        }
        if (finding.allergyLabel() != null) {
            row.put("allergy", finding.allergyLabel());
        }
        if (finding.otherMedicines() != null && !finding.otherMedicines().isEmpty()) {
            List<String> others = finding.otherMedicines().stream().map(this::clean).toList();
            row.put("otherMedicines", others);
            if (finding.code() == CheckFindingCode.DUPLICATE_ACTIVE) {
                row.put("note", alreadyTaken(medicine, others, finding.ingredient()));
            }
        }
        return row;
    }

    /** "Trùng với chính Hapacol" helps nobody: the same medicine is simply already being taken. */
    private static String alreadyTaken(String medicine, List<String> others, String ingredient) {
        List<String> different = others.stream()
                .filter(other -> !AgentText.fold(other).trim().equals(AgentText.fold(medicine).trim())).toList();
        List<String> notes = new ArrayList<>();
        if (different.size() < others.size()) {
            notes.add("Đang uống sẵn thuốc này.");
        }
        if (!different.isEmpty()) {
            notes.add("Đang uống " + String.join(", ", different)
                    + (ingredient == null ? "." : ", cùng hoạt chất " + ingredient + "."));
        }
        return String.join(" ", notes);
    }

    private String clean(String text) {
        return sanitizer.sanitize(text).text();
    }
}
