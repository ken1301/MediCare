package com.medicare.backend.features.careagent.agent.tool;

import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.service.AiChatInputSanitizer;
import com.medicare.backend.features.careagent.agent.AgentToolName;
import com.medicare.backend.features.careagent.agent.tool.AgentToolResult.MedicineDose;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MedicationScheduleTool implements AgentTool {

    private static final int DAYS_AROUND_TODAY = 14;
    static final int MAX_ROWS = 60;

    private final MedicationLogRepository logs;
    private final MedicationRepository medications;
    private final AiChatInputSanitizer sanitizer;

    @Override
    public AgentToolName name() {
        return AgentToolName.GET_MEDICATION_SCHEDULE;
    }

    @Override
    public Set<AiChatDataCategory> requires() {
        return Set.of(AiChatDataCategory.MEDICATION_SCHEDULE);
    }

    @Override
    public AgentToolResult run(AgentToolContext context, AgentArguments arguments) {
        arguments.allowOnly("date");
        LocalDate today = AgentDates.today();
        LocalDate date = arguments.date("date", today.minusDays(DAYS_AROUND_TODAY), today.plusDays(DAYS_AROUND_TODAY));
        // From today on this matches the app's schedule; a past day may include a course that has ended.
        Set<MedicationStatus> statuses = date.isBefore(today)
                ? Set.of(MedicationStatus.ACTIVE, MedicationStatus.COMPLETED)
                : Set.of(MedicationStatus.ACTIVE);
        List<MedicationLog> found = logs.findAllByProfileIdAndMedicationStatusInAndScheduledTimeBetween(
                context.profileId(), statuses,
                date.atStartOfDay(AgentDates.ZONE).toInstant(),
                date.plusDays(1).atStartOfDay(AgentDates.ZONE).toInstant());
        boolean showStatus = context.categories().contains(AiChatDataCategory.MEDICATION_LOG);
        Instant now = Instant.now();

        List<Map<String, Object>> rows = new ArrayList<>();
        List<String> spoken = new ArrayList<>();
        List<MedicineDose> doses = new ArrayList<>();
        for (MedicationLog log : found.subList(0, Math.min(found.size(), MAX_ROWS))) {
            Medication medicine = log.getMedication();
            String time = log.getScheduledTime().atZone(AgentDates.ZONE).format(AgentDates.TIME);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("time", time);
            String said = describe(medicine, row, doses);
            String status = status(log, now);
            if (showStatus) {
                row.put("status", status);
            }
            rows.add(row);
            spoken.add(time + " " + said + (showStatus ? " (" + spokenStatus(status) + ")" : ""));
        }

        // These have no times, so they never appear among the day's doses.
        List<Medication> whenNeeded = medications.findByHealthProfileId(context.profileId()).stream()
                .filter(medicine -> medicine.getFrequency() == MedicationFrequency.AS_NEEDED
                        && statuses.contains(medicine.getStatus())
                        && !medicine.getStartDate().isAfter(date)
                        && (medicine.getEndDate() == null || !medicine.getEndDate().isBefore(date)))
                .sorted(Comparator.comparing(Medication::getId))
                .toList();
        List<Map<String, Object>> asNeeded = new ArrayList<>();
        List<String> spokenAsNeeded = new ArrayList<>();
        for (Medication medicine : whenNeeded.subList(0, Math.min(whenNeeded.size(), MAX_ROWS))) {
            Map<String, Object> row = new LinkedHashMap<>();
            spokenAsNeeded.add(describe(medicine, row, doses));
            asNeeded.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("date", date.toString());
        data.put("weekday", AgentDates.weekday(date));
        data.put("doses", rows);
        data.put("asNeeded", asNeeded);
        data.put("truncated", found.size() > MAX_ROWS || whenNeeded.size() > MAX_ROWS);
        String summary = rows.isEmpty()
                ? "Lịch ngày " + AgentDates.spoken(date) + " chưa có liều thuốc nào"
                        + (asNeeded.isEmpty() ? "." : " theo giờ.")
                : "Lịch thuốc ngày " + AgentDates.spoken(date) + ": " + String.join("; ", spoken) + ".";
        if (!asNeeded.isEmpty()) {
            summary += " Thuốc chỉ uống khi cần: " + String.join("; ", spokenAsNeeded) + ".";
        }
        return AgentToolResult.of(data, summary, doses);
    }

    /** Adds the name and dose to the row and to the known doses; returns them as words. */
    private String describe(Medication medicine, Map<String, Object> row, List<MedicineDose> doses) {
        String name = sanitizer.sanitize(medicine.getMedicineName()).text();
        String written = sanitizer.sanitize(medicine.getDosage()).text();
        String dose = DoseText.of(written, medicine.getDoseQuantity(), medicine.getDoseUnit());
        row.put("medicine", name);
        if (dose != null) {
            row.put("dose", dose);
        }
        doses.addAll(DoseText.known(name, written, medicine.getDoseQuantity(), medicine.getDoseUnit()));
        return name + (dose == null ? "" : " " + dose);
    }

    private static String status(MedicationLog log, Instant now) {
        if (log.getStatus() == MedicationLogStatus.TAKEN || log.getStatus() == MedicationLogStatus.SKIPPED) {
            return log.getStatus().name();
        }
        // An overdue dose stays PENDING in the data; nobody knows whether it was taken.
        return log.getStatus() == MedicationLogStatus.PENDING && log.getScheduledTime().isAfter(now)
                ? "UPCOMING" : "NOT_RECORDED";
    }

    private static String spokenStatus(String status) {
        return switch (status) {
            case "TAKEN" -> "đã ghi nhận uống";
            case "SKIPPED" -> "đã đánh dấu bỏ qua";
            case "UPCOMING" -> "chưa đến giờ";
            default -> "chưa ghi nhận";
        };
    }
}
