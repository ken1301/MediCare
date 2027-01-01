package com.medicare.backend.features.careagent.agent.tool;

import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.booking.dto.response.DoctorBookingCapacityResponse;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.service.BookingService;
import com.medicare.backend.features.careagent.agent.AgentToolName;
import com.medicare.backend.features.careagent.draft.ActionDraftService;
import com.medicare.backend.features.careagent.draft.ActionDraftType;
import com.medicare.backend.features.careagent.dto.ActionDraftResponse;
import com.medicare.backend.features.careagent.dto.BookingSuggestion;
import com.medicare.backend.features.careagent.dto.CreateActionDraftRequest;
import com.medicare.backend.features.careagent.dto.FollowUpDraft;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class BookingDraftTool implements AgentTool {

    private enum Shift {
        MORNING,
        AFTERNOON
    }

    private final BookingService bookings;
    private final ActionDraftService drafts;
    private final CreatedDrafts createdDrafts;

    @Override
    public AgentToolName name() {
        return AgentToolName.PREPARE_BOOKING_DRAFT;
    }

    @Override
    public Set<AiChatDataCategory> requires() {
        return Set.of(AiChatDataCategory.DOCTOR_AVAILABILITY);
    }

    @Override
    public AgentToolResult run(AgentToolContext context, AgentArguments arguments) {
        arguments.allowOnly("doctorRef", "visitType", "date", "shift");
        String ref = arguments.optionalText("doctorRef").orElse("");
        Long doctorId = context.doctors().idOf(ref).orElseThrow(() -> new InvalidToolArgumentsException(
                "doctorRef phải là mã lấy từ find_doctor_slots, ví dụ doctor_1."));
        BookingRequestType type = arguments.choice("visitType",
                Set.of(BookingRequestType.OFFLINE_CLINIC, BookingRequestType.ONLINE_CHAT));

        LocalDate date = null;
        Shift shift = null;
        if (type == BookingRequestType.OFFLINE_CLINIC) {
            LocalDate today = AgentDates.today();
            date = arguments.date("date", today.plusDays(1), today.plusDays(DoctorSlotsTool.MAX_DAYS_AHEAD));
            shift = arguments.choice("shift", Set.of(Shift.values()));
        }
        if (bookings.getAvailableDoctors().stream().noneMatch(doctor -> doctor.getId().equals(doctorId))) {
            return unavailable("Bác sĩ này hiện không nhận khám. Hãy tìm bác sĩ khác.");
        }
        if (shift != null) {
            DoctorBookingCapacityResponse capacity = bookings.getDoctorCapacity(doctorId, date);
            if ((shift == Shift.MORNING ? capacity.getMorningRemaining() : capacity.getAfternoonRemaining()) <= 0) {
                return unavailable("Buổi này đã hết chỗ. Hãy chọn buổi khác.");
            }
        }

        ActionDraftResponse draft = drafts.create(context.profileId(), context.familyId(),
                new CreateActionDraftRequest(ActionDraftType.FOLLOW_UP_BOOKING,
                        createdDrafts.earlier(context, ActionDraftType.FOLLOW_UP_BOOKING), null,
                        new FollowUpDraft(null, date, new BookingSuggestion(
                                doctorId, type, date, shift == null ? null : shift.name()))));
        context.createdDraftIds().add(draft.id());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("prepared", true);
        data.put("type", ActionDraftType.FOLLOW_UP_BOOKING.name());
        data.put("doctorRef", ref);
        data.put("visitType", type.name());
        if (shift != null) {
            data.put("date", date.toString());
            data.put("weekday", AgentDates.weekday(date));
            data.put("shift", shift.name());
        }
        return AgentToolResult.of(data, "Mình đã soạn sẵn phiếu "
                + (shift == null ? "tư vấn qua chat với " + ref
                        : "khám với " + ref + ", " + (shift == Shift.MORNING ? "sáng " : "chiều ")
                                + AgentDates.weekday(date) + " " + AgentDates.spoken(date))
                + ". Bạn xem rồi bấm xác nhận thì app mới gửi.", List.of());
    }

    private static AgentToolResult unavailable(String hint) {
        return AgentToolResult.error(AgentToolResult.NOT_AVAILABLE, hint);
    }
}
