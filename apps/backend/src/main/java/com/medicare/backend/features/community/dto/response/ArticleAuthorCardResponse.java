package com.medicare.backend.features.community.dto.response;

import lombok.Builder;
import lombok.Data;

/**
 * What the app shows when someone taps an article or post author. Only doctors
 * and admins expose professional details; a USER author shows the name only.
 */
@Data
@Builder
public class ArticleAuthorCardResponse {
    private Long userId;
    private String fullName;
    private String avatarUrl;
    private String role;
    private String specialty;
    private String hospitalName;
    private boolean verifiedDoctor;
    /** True when the author is a doctor whose credentials still allow consultations. */
    private boolean acceptingBookings;
    private long articleCount;
    private Long privateGroupId;
    private Long specialtyGroupId;
    /** Whether the current viewer may send a booking request to this author. */
    private boolean canBook;
}
