package com.medicare.backend.features.careagent.agent.tool;

import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.service.AiChatInputSanitizer;
import com.medicare.backend.features.careagent.agent.AgentToolName;
import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.careagent.agent.tool.AgentToolResult.MedicineDose;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class DoseHistoryTool implements AgentTool {

    private static final int MAX_DAYS = 14;

    private final MedicationLogRepository logs;
    private final AiChatInputSanitizer sanitizer;

    @Override
    public AgentToolName name() {
        return AgentToolName.GET_DOSE_HISTORY;
    }

    @Override
    public Set<AiChatDataCategory> requires() {
        return Set.of(AiChatDataCategory.MEDICATION_LOG);
    }

    @Override
    public AgentToolResult run(AgentToolContext context, AgentArguments arguments) {
        arguments.allowOnly("days");
        int days = arguments.integer("days", 1, MAX_DAYS);
        LocalDate today = AgentDates.today();
        LocalDate from = today.minusDays(days - 1L);
        List<MedicationLog> found = logs.findAllByProfileIdAndMedicationStatusInAndScheduledTimeBetween(
                context.profileId(), Set.of(MedicationStatus.ACTIVE, MedicationStatus.COMPLETED),
                from.atStartOfDay(AgentDates.ZONE).toInstant(), Instant.now());

        Map<Long, Count> counts = new LinkedHashMap<>();
        for (MedicationLog log : found) {
            Count count = counts.computeIfAbsent(log.getMedication().getId(),
                    id -> new Count(sanitizer.sanitize(log.getMedication().getMedicineName()).text()));
            switch (log.getStatus()) {
                case TAKEN -> count.taken++;
                case SKIPPED -> count.skipped++;
                case PENDING, MISSED -> count.notRecorded++;
            }
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        List<String> spoken = new ArrayList<>();
        counts.values().stream().limit(MedicationScheduleTool.MAX_ROWS).forEach(count -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("medicine", count.medicine);
            row.put("taken", count.taken);
            row.put("skipped", count.skipped);
            row.put("notRecorded", count.notRecorded);
            rows.add(row);
            spoken.add(count.medicine + ": đã ghi nhận uống " + count.taken + " lần, chưa ghi nhận "
                    + count.notRecorded + " lần" + (count.skipped == 0 ? "" : ", bỏ qua " + count.skipped + " lần"));
        });
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fromDate", from.toString());
        data.put("toDate", today.toString());
        data.put("medicines", rows);
        data.put("truncated", counts.size() > MedicationScheduleTool.MAX_ROWS);
        String period = "Từ " + AgentDates.spoken(from) + " đến nay";
        return AgentToolResult.of(data, rows.isEmpty()
                ? period + " chưa có liều thuốc nào trong lịch."
                : period + ", " + String.join("; ", spoken) + ".",
                // Names only: an amount said about them was never returned here.
                counts.values().stream().map(count -> new MedicineDose(count.medicine, null)).toList());
    }

    private static final class Count {
        private final String medicine;
        private int taken;
        private int skipped;
        private int notRecorded;

        private Count(String medicine) {
            this.medicine = medicine;
        }
    }
}
