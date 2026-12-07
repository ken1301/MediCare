import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  createGroupRequest,
  getMyGroupRequests,
  type GroupCreationInput,
  type GroupCreationRequest,
} from '../api/groupRequests';
import { ApiError } from '../api/http';
import { Glyph } from '../ui/Glyph';
import {
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

const initial: GroupCreationInput = {
  name: '',
  shortDescription: '',
  detailedPurpose: '',
  category: '',
  groupType: 'SPECIALTY_PUBLIC',
  moderationIntent: '',
  communityRules: '',
};

export function GroupRequestScreen({
  accessToken,
  colors,
  onBack,
}: {
  accessToken: string;
  colors: MediCareColors;
  onBack: () => void;
}) {
  const [requests, setRequests] = useState<GroupCreationRequest[]>([]);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [draft, setDraft] = useState<GroupCreationInput>(initial);

  const load = useCallback(
    async (nextPage = 0) => {
      setLoading(true);
      setError(null);
      try {
        const data = await getMyGroupRequests(accessToken, nextPage);
        setRequests(current =>
          nextPage ? [...current, ...data.content] : data.content,
        );
        setPage(nextPage);
        setHasMore(!data.last);
      } catch (cause) {
        setError(
          cause instanceof ApiError
            ? cause.message
            : 'Không thể tải yêu cầu tạo nhóm.',
        );
      } finally {
        setLoading(false);
      }
    },
    [accessToken],
  );
  useEffect(() => {
    load();
  }, [load]);

  async function submit() {
    if (saving) return;
    const body = {
      ...draft,
      name: draft.name.trim(),
      shortDescription: draft.shortDescription.trim(),
      detailedPurpose: draft.detailedPurpose.trim(),
      category: draft.category.trim(),
      moderationIntent: draft.moderationIntent?.trim() || undefined,
      communityRules: draft.communityRules?.trim() || undefined,
    };
    if (
      !body.name ||
      !body.shortDescription ||
      !body.detailedPurpose ||
      !body.category ||
      body.name.length > 120 ||
      body.shortDescription.length > 255 ||
      body.category.length > 80
    ) {
      setError(
        'Nhập tên nhóm, mô tả ngắn, mục đích và chuyên khoa theo giới hạn ký tự.',
      );
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await createGroupRequest(accessToken, body);
      setDraft(initial);
      setNotice('Yêu cầu đã gửi; ADMIN sẽ xem xét.');
      await load();
    } catch (cause) {
      setError(
        cause instanceof ApiError
          ? cause.message
          : 'Không thể gửi yêu cầu tạo nhóm.',
      );
    } finally {
      setSaving(false);
    }
  }

  const pending = requests.some(item => item.status === 'PENDING');
  return (
    <ScrollView
      keyboardShouldPersistTaps="handled"
      style={{ backgroundColor: colors.background }}
      contentContainerStyle={styles.content}
    >
      <View style={styles.header}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Quay lại cộng đồng"
          onPress={onBack}
          style={styles.headerAction}
        >
          <Glyph name="arrowLeft" color={colors.primary} size={22} />
        </Pressable>
        <Text
          style={[styles.title, styles.headerTitle, { color: colors.text }]}
        >
          Yêu cầu tạo nhóm
        </Text>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Làm mới yêu cầu"
          accessibilityState={{ disabled: loading || saving }}
          disabled={loading || saving}
          onPress={() => load()}
          style={styles.headerAction}
        >
          <Text
            allowFontScaling={false}
            style={[styles.refresh, { color: colors.primary }]}
          >
            ↻
          </Text>
        </Pressable>
      </View>
      <Text style={[styles.body, { color: colors.textSecondary }]}>
        Bác sĩ gửi đề xuất; nhóm chỉ xuất hiện sau khi ADMIN duyệt.
      </Text>
      {notice ? (
        <Text
          accessibilityRole="alert"
          style={[styles.body, { color: colors.primary }]}
        >
          {notice}
        </Text>
      ) : null}
      {error ? (
        <Text
          accessibilityRole="alert"
          style={[styles.body, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : null}
      {error ? (
        <Button
          label="Tải lại yêu cầu"
          colors={colors}
          onPress={() => load()}
        />
      ) : null}
      {loading && !requests.length ? (
        <ActivityIndicator color={colors.primary} />
      ) : null}
      {requests.map(item => (
        <View
          key={item.id}
          style={[
            styles.card,
            {
              backgroundColor: colors.surface,
              borderColor: colors.border,
            },
          ]}
        >
          <Text style={[styles.section, { color: colors.text }]}>
            {item.name}
          </Text>
          <Text style={[styles.body, { color: colors.textSecondary }]}>
            {item.category} ·{' '}
            {item.groupType === 'DOCTOR_CLINIC'
              ? 'Phòng khám số'
              : 'Nhóm chuyên khoa'}
          </Text>
          <Text
            style={[
              styles.status,
              {
                color:
                  item.status === 'PENDING'
                    ? domainColors.warning.primary
                    : item.status === 'APPROVED'
                    ? colors.success
                    : colors.error,
                backgroundColor:
                  item.status === 'PENDING'
                    ? domainColors.warning.surface
                    : item.status === 'APPROVED'
                    ? domainColors.growth.surface
                    : domainColors.danger.surface,
              },
            ]}
          >
            {item.status === 'PENDING'
              ? 'Đang chờ duyệt'
              : item.status === 'APPROVED'
              ? 'Đã duyệt'
              : item.status === 'REJECTED'
              ? 'Đã từ chối'
              : item.status}
          </Text>
          {item.rejectionReason ? (
            <Text style={[styles.body, { color: colors.error }]}>
              Lý do · {item.rejectionReason}
            </Text>
          ) : null}
        </View>
      ))}
      {hasMore ? (
        <Button
          label="Tải thêm yêu cầu"
          colors={colors}
          onPress={() => load(page + 1)}
          disabled={loading}
        />
      ) : null}
      {!loading && !pending ? (
        <View
          style={[
            styles.card,
            {
              backgroundColor: colors.surface,
              borderColor: colors.border,
            },
          ]}
        >
          <Text style={[styles.section, { color: colors.text }]}>
            Đề xuất nhóm mới
          </Text>
          <View style={styles.row}>
            {(
              [
                ['SPECIALTY_PUBLIC', 'Nhóm chuyên khoa'],
                ['DOCTOR_CLINIC', 'Phòng khám số'],
              ] as const
            ).map(([value, label]) => (
              <Pressable
                key={value}
                accessibilityRole="radio"
                accessibilityState={{ selected: draft.groupType === value }}
                accessibilityLabel={label}
                onPress={() =>
                  setDraft(current => ({ ...current, groupType: value }))
                }
                style={[
                  styles.choice,
                  {
                    borderColor:
                      draft.groupType === value
                        ? colors.primary
                        : colors.surfaceMuted,
                    backgroundColor:
                      draft.groupType === value
                        ? colors.primarySoft
                        : colors.surface,
                  },
                ]}
              >
                <Text style={[styles.label, { color: colors.text }]}>
                  {label}
                </Text>
              </Pressable>
            ))}
          </View>
          <Field
            label="Tên nhóm"
            value={draft.name}
            maxLength={120}
            colors={colors}
            onChangeText={name => setDraft(current => ({ ...current, name }))}
          />
          <Field
            label="Mô tả ngắn"
            value={draft.shortDescription}
            maxLength={255}
            colors={colors}
            onChangeText={shortDescription =>
              setDraft(current => ({ ...current, shortDescription }))
            }
          />
          <Field
            label="Chuyên khoa"
            value={draft.category}
            maxLength={80}
            colors={colors}
            onChangeText={category =>
              setDraft(current => ({ ...current, category }))
            }
          />
          <Field
            label="Mục đích chi tiết"
            value={draft.detailedPurpose}
            multiline
            colors={colors}
            onChangeText={detailedPurpose =>
              setDraft(current => ({ ...current, detailedPurpose }))
            }
          />
          <Field
            label="Mục đích kiểm duyệt"
            value={draft.moderationIntent || ''}
            maxLength={120}
            colors={colors}
            onChangeText={moderationIntent =>
              setDraft(current => ({ ...current, moderationIntent }))
            }
          />
          <Field
            label="Quy tắc cộng đồng"
            value={draft.communityRules || ''}
            multiline
            colors={colors}
            onChangeText={communityRules =>
              setDraft(current => ({ ...current, communityRules }))
            }
          />
          <Button
            label={saving ? 'Đang gửi...' : 'Gửi yêu cầu tạo nhóm'}
            colors={colors}
            onPress={submit}
            disabled={saving}
          />
        </View>
      ) : null}
      {pending ? (
        <Text style={[styles.body, { color: colors.textSecondary }]}>
          Bạn đang có yêu cầu chờ duyệt. Có thể gửi đề xuất khác sau khi yêu cầu
          này được xử lý.
        </Text>
      ) : null}
    </ScrollView>
  );
}

function Field({
  label,
  value,
  colors,
  onChangeText,
  maxLength,
  multiline,
}: {
  label: string;
  value: string;
  colors: MediCareColors;
  onChangeText: (value: string) => void;
  maxLength?: number;
  multiline?: boolean;
}) {
  return (
    <View style={styles.stack}>
      <Text style={[styles.label, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={label}
        value={value}
        onChangeText={onChangeText}
        maxLength={maxLength}
        multiline={multiline}
        textAlignVertical={multiline ? 'top' : 'center'}
        style={[
          styles.input,
          multiline && styles.multiline,
          { borderColor: colors.border, color: colors.text },
        ]}
      />
    </View>
  );
}
function Button({
  label,
  colors,
  onPress,
  disabled = false,
}: {
  label: string;
  colors: MediCareColors;
  onPress: () => void;
  disabled?: boolean;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      style={[
        styles.button,
        { borderColor: colors.primary },
        disabled && styles.disabled,
      ]}
    >
      <Text style={[styles.label, { color: colors.primary }]}>{label}</Text>
    </Pressable>
  );
}
const styles = StyleSheet.create({
  content: {
    flexGrow: 1,
    padding: spacing.lg,
    paddingBottom: spacing.xl,
    gap: spacing.md,
  },
  title: typography.headline,
  header: { flexDirection: 'row', alignItems: 'center', gap: spacing.xs },
  headerTitle: { flex: 1, minWidth: 0 },
  headerAction: {
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  refresh: { fontSize: 28, lineHeight: 32 },
  section: typography.section,
  body: typography.bodySmall,
  label: typography.label,
  status: {
    ...typography.label,
    alignSelf: 'flex-start',
    overflow: 'hidden',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xxs,
  },
  card: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
  stack: { gap: spacing.xs },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  choice: {
    borderWidth: 1,
    borderRadius: radius.pill,
    padding: spacing.sm,
    minHeight: 48,
    justifyContent: 'center',
  },
  input: {
    ...typography.body,
    borderWidth: 1,
    borderRadius: radius.sm,
    minHeight: 48,
    paddingHorizontal: spacing.sm,
  },
  multiline: { minHeight: 96 },
  button: {
    minHeight: 48,
    alignSelf: 'flex-start',
    justifyContent: 'center',
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
  },
  disabled: { opacity: 0.5 },
});
