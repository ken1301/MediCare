package com.medicare.backend.features.careagent.agent.tool;

import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.booking.dto.response.DoctorBookingCapacityResponse;
import com.medicare.backend.features.doctorverification.dto.response.DoctorSummaryResponse;
import com.medicare.backend.features.booking.service.BookingService;
import com.medicare.backend.features.careagent.agent.AgentToolName;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class DoctorSlotsTool implements AgentTool {

    static final int MAX_DAYS_AHEAD = 59;
    private static final int MAX_RANGE_DAYS = 14;
    private static final int MAX_DOCTORS = 5;
    private static final int MAX_DOCTORS_CHECKED = 20;
    private static final int MAX_SHIFTS = 5;
    private static final int MAX_SPECIALTIES = 30;
    private static final Set<String> FILLER_WORDS = Set.of("khoa", "chuyen", "bac", "si", "bs");

    private static final Pattern LEADING_TITLES = Pattern.compile(
            "^(?:" + AgentText.TITLE + ")+", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private final BookingService bookings;

    @Override
    public AgentToolName name() {
        return AgentToolName.FIND_DOCTOR_SLOTS;
    }

    @Override
    public Set<AiChatDataCategory> requires() {
        return Set.of(AiChatDataCategory.DOCTOR_AVAILABILITY);
    }

    @Override
    public AgentToolResult run(AgentToolContext context, AgentArguments arguments) {
        arguments.allowOnly("specialty", "fromDate", "toDate");
        LocalDate today = AgentDates.today();
        LocalDate latest = today.plusDays(MAX_DAYS_AHEAD);
        LocalDate from = arguments.date("fromDate", today.plusDays(1), latest);
        LocalDate lastInRange = from.plusDays(MAX_RANGE_DAYS - 1L);
        LocalDate to = arguments.date("toDate", from, lastInRange.isAfter(latest) ? latest : lastInRange);
        Set<String> wanted = words(arguments.optionalText("specialty").orElse(""));

        List<DoctorSummaryResponse> all = bookings.getAvailableDoctors();
        List<DoctorSummaryResponse> matching =
                all.stream().filter(doctor -> matches(wanted, words(doctor.getSpecialty())))
                        // Doctors already talked about keep their place, so "the first doctor" stays the same one.
                        .sorted(Comparator.comparingInt(doctor -> {
                            int known = context.doctors().ids().indexOf(doctor.getId());
                            return known < 0 ? Integer.MAX_VALUE : known;
                        })).toList();

        List<Map<String, Object>> rows = new ArrayList<>();
        List<String> spoken = new ArrayList<>();
        for (DoctorSummaryResponse doctor : matching.subList(0, Math.min(matching.size(), MAX_DOCTORS_CHECKED))) {
            if (rows.size() == MAX_DOCTORS) {
                break;
            }
            List<Map<String, Object>> shifts = openShifts(doctor.getId(), from, to);
            if (shifts.isEmpty()) {
                continue;
            }
            String ref = context.doctors().refFor(doctor.getId());
            String facility = withoutName(doctor.getHospitalName(), doctor.getFullName());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("doctorRef", ref);
            row.put("specialty", doctor.getSpecialty());
            row.put("facility", facility);
            row.put("openShifts", shifts);
            rows.add(row);
            spoken.add(ref + " (" + doctor.getSpecialty() + ", " + facility + ") còn chỗ " + spoken(shifts));
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fromDate", from.toString());
        data.put("toDate", to.toString());
        data.put("doctors", rows);
        data.put("truncated", matching.size() > rows.size());
        if (matching.isEmpty()) {
            data.put("availableSpecialties", all.stream()
                    .map(DoctorSummaryResponse::getSpecialty)
                    .filter(specialty -> specialty != null && !specialty.isBlank())
                    .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new))
                    .stream().sorted().limit(MAX_SPECIALTIES).toList());
        }
        return AgentToolResult.of(data, rows.isEmpty()
                ? "Chưa tìm thấy bác sĩ còn chỗ từ " + AgentDates.spoken(from) + " đến " + AgentDates.spoken(to) + "."
                : "Bác sĩ còn chỗ: " + String.join("; ", spoken) + ".", List.of());
    }

    private List<Map<String, Object>> openShifts(Long doctorId, LocalDate from, LocalDate to) {
        List<Map<String, Object>> shifts = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to) && shifts.size() < MAX_SHIFTS; date = date.plusDays(1)) {
            DoctorBookingCapacityResponse capacity;
            try {
                capacity = bookings.getDoctorCapacity(doctorId, date);
            } catch (AccessDeniedException noLongerEligible) {
                return List.of();
            }
            if (capacity.getMorningRemaining() > 0) {
                shifts.add(shift(date, "MORNING"));
            }
            if (capacity.getAfternoonRemaining() > 0 && shifts.size() < MAX_SHIFTS) {
                shifts.add(shift(date, "AFTERNOON"));
            }
        }
        return shifts;
    }

    /** "sáng và chiều 07/01/2027, sáng 08/01/2027" */
    private static String spoken(List<Map<String, Object>> shifts) {
        Map<String, String> byDate = new LinkedHashMap<>();
        for (Map<String, Object> shift : shifts) {
            byDate.merge((String) shift.get("date"), "MORNING".equals(shift.get("shift")) ? "sáng" : "chiều",
                    (morning, afternoon) -> morning + " và " + afternoon);
        }
        return byDate.entrySet().stream()
                .map(day -> day.getValue() + " " + AgentDates.spoken(LocalDate.parse(day.getKey())))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static Map<String, Object> shift(LocalDate date, String shift) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("date", date.toString());
        row.put("weekday", AgentDates.weekday(date));
        row.put("shift", shift);
        return row;
    }

    /** Some doctors register a practice under their own name. */
    private static String withoutName(String facility, String doctorName) {
        if (facility == null || doctorName == null || doctorName.isBlank()) {
            return facility;
        }
        String bare = LEADING_TITLES.matcher(doctorName.trim()).replaceFirst("");
        return Pattern.compile(Pattern.quote(bare.isBlank() ? doctorName.trim() : bare), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                .matcher(facility).replaceAll("riêng").trim();
    }

    private static boolean matches(Set<String> wanted, Set<String> specialty) {
        return wanted.isEmpty()
                || (!specialty.isEmpty() && (specialty.containsAll(wanted) || wanted.containsAll(specialty)));
    }

    private static Set<String> words(String text) {
        Set<String> words = new LinkedHashSet<>();
        if (text != null) {
            for (String word : AgentText.fold(text)
                    // Without accents "đa khoa" minus "khoa" would be the "da" of "da liễu".
                    .replaceAll("\\bda khoa\\b", "dakhoa").split("[^a-z0-9]+")) {
                if (!word.isEmpty() && !FILLER_WORDS.contains(word)) {
                    words.add(word);
                }
            }
        }
        return words;
    }
}
