package com.medicare.backend.features.booking.dto.response;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class DoctorBookingCapacityResponse {
    int morningRemaining;
    int afternoonRemaining;
    int capacityPerShift;
}
