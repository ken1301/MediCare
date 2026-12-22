import React, { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import type { ChatFeedbackRating, ChatFeedbackReason } from '../api/aiChat';
import { Glyph } from '../ui/Glyph';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

const REASONS: { reason: ChatFeedbackReason; label: string }[] = [
  { reason: 'WRONG_INFO', label: 'Sai thông tin' },
  { reason: 'NOT_RELEVANT', label: 'Không đúng ý' },
  { reason: 'HARD_TO_UNDERSTAND', label: 'Khó hiểu' },
  { reason: 'OTHER', label: 'Khác' },
];

/** Thumbs up or down under one assistant answer. A thumbs down may carry a reason. */
export function ChatFeedbackBar({
  messageId,
  colors,
  onSubmit,
}: {
  messageId: number;
  colors: MediCareColors;
  onSubmit: (
    rating: ChatFeedbackRating,
    reason?: ChatFeedbackReason,
  ) => Promise<void>;
}) {
  const [selected, setSelected] = useState<ChatFeedbackRating | null>(null);
  const [askingReason, setAskingReason] = useState(false);
  const [sending, setSending] = useState(false);
  const [failed, setFailed] = useState(false);

  async function send(rating: ChatFeedbackRating, reason?: ChatFeedbackReason) {
    const previous = selected;
    setSelected(rating);
    setAskingReason(false);
    setSending(true);
    setFailed(false);
    try {
      await onSubmit(rating, reason);
    } catch {
      setSelected(previous);
      setFailed(true);
    } finally {
      setSending(false);
    }
  }

  function thumb(
    rating: ChatFeedbackRating,
    icon: 'thumbUp' | 'thumbDown',
    label: string,
  ) {
    const isSelected = selected === rating;
    return (
      <Pressable
        key={rating}
        accessibilityRole="button"
        accessibilityLabel={label}
        accessibilityState={{ selected: isSelected, disabled: sending }}
        disabled={sending}
        onPress={() =>
          rating === 'UP' ? send('UP') : (setAskingReason(true), setFailed(false))
        }
        style={({ pressed }) => [
          styles.thumb,
          {
            borderColor: isSelected ? colors.primary : colors.outline,
            backgroundColor: isSelected ? colors.surfaceLow : 'transparent',
          },
          pressed && styles.pressed,
        ]}
      >
        <Glyph
          name={icon}
          color={isSelected ? colors.primary : colors.textSecondary}
          size={22}
        />
      </Pressable>
    );
  }

  return (
    <View style={styles.container} testID={`chat-feedback-${messageId}`}>
      <View style={styles.row}>
        {thumb('UP', 'thumbUp', 'Câu trả lời hữu ích')}
        {thumb('DOWN', 'thumbDown', 'Câu trả lời chưa tốt')}
        {failed ? (
          <Text
            accessibilityLiveRegion="polite"
            style={[styles.note, { color: colors.error }]}
          >
            Chưa gửi được đánh giá
          </Text>
        ) : null}
      </View>
      {askingReason ? (
        <View style={styles.reasons}>
          {REASONS.map(item => (
            <Pressable
              key={item.reason}
              accessibilityRole="button"
              accessibilityLabel={item.label}
              onPress={() => send('DOWN', item.reason)}
              style={({ pressed }) => [
                styles.reason,
                { borderColor: colors.outline },
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.reasonText, { color: colors.text }]}>
                {item.label}
              </Text>
            </Pressable>
          ))}
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Bỏ qua"
            onPress={() => send('DOWN')}
            style={({ pressed }) => [styles.reason, pressed && styles.pressed]}
          >
            <Text style={[styles.reasonText, { color: colors.primary }]}>
              Bỏ qua
            </Text>
          </Pressable>
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: { gap: spacing.xs, marginTop: spacing.xs },
  row: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.xs,
  },
  thumb: {
    minWidth: 48,
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
    borderRadius: radius.pill,
    borderWidth: 1,
  },
  note: { ...typography.bodySmall, flexShrink: 1 },
  reasons: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  reason: {
    minHeight: 48,
    justifyContent: 'center',
    borderRadius: radius.pill,
    borderWidth: 1,
    borderColor: 'transparent',
    paddingHorizontal: spacing.md,
  },
  reasonText: { ...typography.label },
  pressed: { opacity: 0.7 },
});
