package com.medicare.backend.features.careagent.agent.tool;

import com.medicare.backend.features.careagent.agent.tool.AgentToolResult.MedicineDose;
import com.medicare.backend.features.medication.enums.MedicineUnit;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Amount of one dose as the app writes it: the written dose first, else the counted one ("2,5 ml"). */
final class DoseText {

    private DoseText() {
    }

    static String of(String written, BigDecimal quantity, MedicineUnit unit) {
        return written != null && !written.isBlank() ? written.trim() : counted(quantity, unit);
    }

    /** Both forms are true, so the answer may repeat either. */
    static List<MedicineDose> known(String medicine, String written, BigDecimal quantity, MedicineUnit unit) {
        List<MedicineDose> doses = new ArrayList<>();
        if (written != null && !written.isBlank()) {
            doses.add(new MedicineDose(medicine, written.trim()));
        }
        String counted = counted(quantity, unit);
        if (counted != null) {
            doses.add(new MedicineDose(medicine, counted));
        }
        if (doses.isEmpty()) {
            // Named without an amount, so an amount said about it can only be wrong.
            doses.add(new MedicineDose(medicine, null));
        }
        return doses;
    }

    private static String counted(BigDecimal quantity, MedicineUnit unit) {
        if (quantity == null || unit == null || unit == MedicineUnit.OTHER) {
            return null;
        }
        return quantity.stripTrailingZeros().toPlainString().replace('.', ',') + " " + switch (unit) {
            case TABLET -> "viên";
            case CAPSULE -> "viên nang";
            case ML -> "ml";
            case MG -> "mg";
            case G -> "g";
            case DROP -> "giọt";
            case PUFF -> "nhát xịt";
            case SACHET -> "gói";
            case PIECE -> "miếng";
            case VIAL -> "lọ";
            case AMPOULE -> "ống thuốc";
            case TUBE -> "tuýp";
            case SPRAY -> "lần xịt";
            case PATCH -> "miếng dán";
            case BOTTLE -> "chai";
            case DOSE -> "liều";
            case OTHER -> throw new IllegalStateException("OTHER has no label");
        };
    }
}
