package com.medicare.backend.features.careagent.agent.tool;

import java.text.Normalizer;
import java.util.Locale;

/** Accent- and case-insensitive form of Vietnamese text. */
public final class AgentText {

    private AgentText() {
    }

    public static String fold(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");
    }
}
