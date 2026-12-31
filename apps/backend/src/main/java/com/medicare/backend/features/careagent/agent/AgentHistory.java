package com.medicare.backend.features.careagent.agent;

import com.medicare.backend.features.aichat.dto.request.ChatV2GatewayRequest;
import com.medicare.backend.features.aichat.dto.request.ChatV2HistoryTurn;
import com.medicare.backend.features.aichat.entity.AiChatMessage;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.careagent.agent.tool.AgentText;
import com.medicare.backend.features.careagent.agent.tool.DoctorRefs;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** The user reads doctor names and the model reads "doctor_1"; this is where one becomes the other. */
@Component
@RequiredArgsConstructor
public class AgentHistory {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String TITLE = AgentText.TITLE;
    private static final Pattern LEADING_TITLES = Pattern.compile("^(?:" + TITLE + ")+", FLAGS);
    private static final Pattern REF = Pattern.compile("((?:" + TITLE + ")*)\\b(doctor_\\d+)\\b", FLAGS);

    private final AiChatMessageRepository messages;
    private final UserRepository users;

    /** Earlier turns of the session, oldest first, without doctor names. */
    public List<ChatV2HistoryTurn> turns(Long sessionId, DoctorRefs doctors) {
        List<AiChatMessage> newestFirst = messages.findTop12BySessionIdOrderByCreatedAtDescIdDesc(sessionId);
        Map<String, String> names = names(doctors);
        List<ChatV2HistoryTurn> turns = new ArrayList<>(newestFirst.size());
        for (int index = newestFirst.size() - 1; index >= 0; index--) {
            AiChatMessage message = newestFirst.get(index);
            if (message.getContent() == null || message.getContent().isBlank()) {
                continue;
            }
            // Names are hidden before cutting, so half a name can never be left at the end.
            String content = hide(message.getContent(), names);
            if (content.length() > ChatV2GatewayRequest.MAX_HISTORY_CONTENT) {
                content = content.substring(0, ChatV2GatewayRequest.MAX_HISTORY_CONTENT);
            }
            turns.add(new ChatV2HistoryTurn("USER".equals(message.getRole()) ? "user" : "assistant", content));
        }
        return List.copyOf(turns);
    }

    public String hideDoctors(String text, DoctorRefs doctors) {
        return hide(text, names(doctors));
    }

    public String showDoctors(String text, DoctorRefs doctors) {
        Map<String, String> names = names(doctors);
        return REF.matcher(text).replaceAll(match -> {
            String name = names.get(match.group(2).toLowerCase(java.util.Locale.ROOT));
            String title = match.group(1);
            boolean sentenceStart = match.start() == 0
                    || !title.isEmpty() && Character.isUpperCase(title.charAt(0));
            String shown;
            if (name == null) {
                shown = (sentenceStart ? "Bác" : "bác") + " sĩ này";
            } else if (LEADING_TITLES.matcher(name).find()) {
                shown = name;
            } else {
                shown = (title.isEmpty() ? (sentenceStart ? "Bác" : "bác") + " sĩ " : title) + name;
            }
            return Matcher.quoteReplacement(shown);
        });
    }

    private Map<String, String> names(DoctorRefs doctors) {
        Map<String, String> names = new LinkedHashMap<>();
        if (doctors.ids().isEmpty()) {
            return names;
        }
        for (User doctor : users.findAllById(doctors.ids())) {
            if (doctor.getFullName() != null && !doctor.getFullName().isBlank()) {
                names.put(doctors.refFor(doctor.getId()), normalize(doctor.getFullName().trim()));
            }
        }
        return names;
    }

    private static String hide(String text, Map<String, String> names) {
        String result = normalize(text);
        // Longest first, so "Nguyễn An" does not cut "Nguyễn An Bình" in two.
        List<Map.Entry<String, String>> ordered = names.entrySet().stream()
                .sorted((left, right) -> right.getValue().length() - left.getValue().length()).toList();
        for (Map.Entry<String, String> entry : ordered) {
            String bare = LEADING_TITLES.matcher(entry.getValue()).replaceFirst("");
            String[] words = (bare.isBlank() ? entry.getValue() : bare).split("\\s+");
            StringBuilder name = new StringBuilder();
            for (String word : words) {
                name.append(name.isEmpty() ? "" : "\\s+").append(Pattern.quote(word));
            }
            result = Pattern.compile("(?<![\\p{L}\\p{N}_])(?:" + TITLE + ")*" + name + "(?![\\p{L}\\p{N}_])", FLAGS)
                    .matcher(result).replaceAll(entry.getKey());
        }
        return result;
    }

    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFC);
    }
}
