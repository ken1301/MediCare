import React, { useState } from 'react';
import {
  Keyboard,
  KeyboardAvoidingView,
  Modal,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { reportArticle, reportArticleComment } from '../api/articles';
import { reportCommunityComment, reportCommunityPost } from '../api/community';
import { ApiError } from '../api/http';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

const OTHER = '__other__';
const REASONS = [
  { label: 'Spam', value: 'Spam hoặc quảng cáo' },
  { label: 'Thông tin sai lệch', value: 'Thông tin sức khỏe sai lệch' },
  { label: 'Nội dung không phù hợp', value: 'Nội dung không phù hợp' },
  { label: 'Khác', value: OTHER },
];

export type ReportTarget = {
  type: 'post' | 'comment' | 'article' | 'articleComment';
  id: number;
};

const REPORTERS = {
  post: reportCommunityPost,
  comment: reportCommunityComment,
  article: reportArticle,
  articleComment: reportArticleComment,
} as const;

export function CommunityReportDialog({
  colors,
  target,
  accessToken,
  onClose,
}: {
  colors: MediCareColors;
  target: ReportTarget;
  accessToken: string;
  onClose: () => void;
}) {
  const [reason, setReason] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [sent, setSent] = useState(false);
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState('');
  const subject =
    target.type === 'post' || target.type === 'article'
      ? 'bài viết'
      : 'bình luận';
  const report = REPORTERS[target.type];
  const finalReason = reason === OTHER ? note.trim() : reason ? reason : '';
  const canSubmit = Boolean(finalReason) && finalReason.length <= 500;

  async function submit() {
    if (busy || !canSubmit || sent) return;
    Keyboard.dismiss();
    setBusy(true);
    setError(null);
    try {
      await report(accessToken, target.id, finalReason);
      setSent(true);
    } catch (cause) {
      setError(
        cause instanceof ApiError
          ? cause.message
          : `Không thể gửi báo cáo ${subject}.`,
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal
      visible
      transparent
      animationType="fade"
      onRequestClose={() => {
        if (!busy) onClose();
      }}
    >
      <KeyboardAvoidingView behavior="padding" style={styles.keyboard}>
        <SafeAreaView style={styles.backdrop}>
          <View
            accessibilityViewIsModal
            style={[styles.dialog, { backgroundColor: colors.surface }]}
          >
            <Text
              accessibilityRole="header"
              style={[styles.title, { color: colors.text }]}
            >
              Báo cáo {subject}
            </Text>
            {sent ? (
              <Text
                accessibilityLiveRegion="polite"
                style={[styles.body, { color: colors.success }]}
              >
                Đã gửi báo cáo {subject}.
              </Text>
            ) : (
              <ScrollView
                keyboardShouldPersistTaps="handled"
                style={styles.scroll}
                contentContainerStyle={styles.options}
              >
                <Text style={[styles.body, { color: colors.textSecondary }]}>
                  Chọn lý do báo cáo
                </Text>
                {REASONS.map(option => (
                  <Pressable
                    key={option.value}
                    accessibilityRole="radio"
                    accessibilityLabel={option.label}
                    accessibilityState={{
                      checked: reason === option.value,
                      disabled: busy,
                    }}
                    disabled={busy}
                    onPress={() => {
                      setError(null);
                      setReason(option.value);
                    }}
                    style={[
                      styles.option,
                      {
                        borderColor:
                          reason === option.value
                            ? colors.primary
                            : colors.outline,
                      },
                    ]}
                  >
                    <Text style={[styles.optionText, { color: colors.text }]}>
                      {option.label}
                    </Text>
                    {reason === option.value ? (
                      <Text
                        accessible={false}
                        style={{ color: colors.primary }}
                      >
                        ✓
                      </Text>
                    ) : null}
                  </Pressable>
                ))}
                {reason === OTHER ? (
                  <TextInput
                    accessibilityLabel="Mô tả lý do báo cáo"
                    placeholder="Mô tả ngắn vấn đề bạn thấy"
                    placeholderTextColor={colors.textMuted}
                    value={note}
                    onChangeText={setNote}
                    maxLength={500}
                    multiline
                    style={[
                      styles.note,
                      {
                        color: colors.text,
                        borderColor: colors.outline,
                        backgroundColor: colors.surface,
                      },
                    ]}
                  />
                ) : null}
                {error ? (
                  <Text
                    accessibilityRole="alert"
                    style={[styles.body, { color: colors.error }]}
                  >
                    {error}
                  </Text>
                ) : null}
              </ScrollView>
            )}
            <View style={styles.actions}>
              <Pressable
                accessibilityLabel={sent ? 'Đóng' : 'Hủy báo cáo'}
                accessibilityRole="button"
                disabled={busy}
                onPress={onClose}
                style={styles.button}
              >
                <Text style={[styles.label, { color: colors.primary }]}>
                  {sent ? 'Đóng' : 'Hủy'}
                </Text>
              </Pressable>
              {!sent ? (
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel={busy ? 'Đang gửi báo cáo' : 'Gửi báo cáo'}
                  accessibilityState={{ disabled: !canSubmit || busy }}
                  disabled={!canSubmit || busy}
                  onPress={submit}
                  style={[
                    styles.button,
                    { backgroundColor: colors.primary },
                    (!canSubmit || busy) && styles.disabled,
                  ]}
                >
                  <Text style={[styles.label, { color: colors.onPrimary }]}>
                    {busy ? 'Đang gửi…' : 'Gửi báo cáo'}
                  </Text>
                </Pressable>
              ) : null}
            </View>
          </View>
        </SafeAreaView>
      </KeyboardAvoidingView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  keyboard: { flex: 1, backgroundColor: 'rgba(0, 20, 35, 0.48)' },
  backdrop: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    padding: spacing.md,
  },
  dialog: {
    width: '100%',
    maxWidth: 480,
    maxHeight: '100%',
    padding: spacing.md,
    gap: spacing.sm,
    borderRadius: radius.lg,
  },
  title: typography.title,
  body: typography.body,
  label: typography.label,
  disabled: { opacity: 0.6 },
  scroll: { flexGrow: 0 },
  options: { gap: spacing.xs },
  option: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
    padding: spacing.sm,
    minHeight: 48,
    borderRadius: radius.md,
    borderWidth: 1,
  },
  optionText: { ...typography.body, flex: 1 },
  note: {
    ...typography.body,
    minHeight: 80,
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.sm,
    textAlignVertical: 'top',
  },
  actions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'flex-end',
    gap: spacing.xs,
  },
  button: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
    borderRadius: radius.md,
  },
});
