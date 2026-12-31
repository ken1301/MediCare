package com.medicare.backend.features.careagent.agent.tool;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Stand-in names ("doctor_1") for real doctors; the same doctor keeps the same one for a whole session. */
public class DoctorRefs {

    private static final Pattern REF = Pattern.compile("doctor_(\\d{1,4})");

    private final List<Long> ids;

    public DoctorRefs(List<Long> known) {
        this.ids = new ArrayList<>(known);
    }

    public String refFor(Long doctorId) {
        int index = ids.indexOf(doctorId);
        if (index < 0) {
            ids.add(doctorId);
            index = ids.size() - 1;
        }
        return "doctor_" + (index + 1);
    }

    public Optional<Long> idOf(String ref) {
        Matcher matcher = ref == null ? null : REF.matcher(ref);
        if (matcher == null || !matcher.matches()) {
            return Optional.empty();
        }
        int number = Integer.parseInt(matcher.group(1));
        return number < 1 || number > ids.size() ? Optional.empty() : Optional.of(ids.get(number - 1));
    }

    public List<Long> ids() {
        return List.copyOf(ids);
    }
}
