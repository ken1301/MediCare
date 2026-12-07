import React, { useState } from 'react';
import {
  Modal,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { reportCommunityComment, reportCommunityPost } from '../api/community';
import { ApiError } from '../api/http';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

const REASONS = [
  { label: 'Spam', value: 'Spam hoặc quảng cáo' },
  { label: 'Thông tin sai lệch', value: 'Thông tin sức khỏe sai lệch' },
  { label: 'Nội dung không phù hợp', value: 'Nội dung không phù hợp' },
];

export function CommunityReportDialog({
  colors,
  target,
  accessToken,
  onClose,
}: {
  colors: MediCareColors;
  target: { type: 'post' | 'comment'; id: number };
  accessToken: string;
  onClose: () => void;
}) {
  const [reason, setReason] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [sent, setSent] = useState(false);
  const [busy, setBusy] = useState(false);
  const subject = target.type === 'post' ? 'bài viết' : 'bình luận';
  const report =
    target.type === 'post' ? reportCommunityPost : reportCommunityComment;

  async function submit() {
    if (busy || !reason || sent) return;
    setBusy(true);
    setError(null);
    try {
      await report(accessToken, target.id, reason);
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
                    <Text accessible={false} style={{ color: colors.primary }}>
                      ✓
                    </Text>
                  ) : null}
                </Pressable>
              ))}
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
                disabled={!reason || busy}
                onPress={submit}
                style={[
                  styles.button,
                  { backgroundColor: colors.primary },
                  (!reason || busy) && styles.disabled,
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
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    padding: spacing.md,
    backgroundColor: 'rgba(0, 20, 35, 0.48)',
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
