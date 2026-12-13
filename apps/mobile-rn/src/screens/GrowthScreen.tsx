import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
  type LayoutChangeEvent,
  type ScrollViewInstance,
} from 'react-native';
import {
  addGrowthRecord,
  getGrowthChart,
  getGrowthRecords,
  type GrowthChartPoint,
  type GrowthRecord,
  type GrowthRecordCreateRequest,
} from '../api/growth';
import { ApiError } from '../api/http';
import { IconTile } from '../ui/IconTile';
import { RetryBanner } from '../components/RetryBanner';
import { PickerShortcut } from '../components/PickerShortcut';
import { CareContextBanner } from '../components/CareContextBanner';
import {
  displayIsoDate,
  maskDisplayDate,
  parseDisplayDate,
  todayLocalIsoDate,
} from './localCalendarDate';
import {
  cardSurface,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { ScreenHeader } from '../components/ScreenHeader';

export function GrowthScreen({
  colors,
  accessToken,
  profileId,
  familyId,
  familyName,
  profileName,
  canEdit = true,
  onBack,
  notificationRecordId,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId?: number | null;
  familyId?: number | null;
  familyName?: string;
  profileName?: string;
  canEdit?: boolean;
  onBack: () => void;
  notificationRecordId?: number;
}) {
  const [records, setRecords] = useState<GrowthRecord[]>([]);
  const [chartPoints, setChartPoints] = useState<GrowthChartPoint[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [isSaving, setSaving] = useState(false);
  const [isFormOpen, setFormOpen] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [formError, setFormError] = useState<string | null>(null);
  const scrollRef = useRef<ScrollViewInstance>(null);
  const loadGeneration = useRef(0);
  const notificationTargetScroll = useRef<number | null>(null);
  const [draft, setDraft] = useState<GrowthRecordCreateRequest>(() =>
    emptyDraft(),
  );

  const load = useCallback(async () => {
    const generation = ++loadGeneration.current;
    if (!profileId) {
      setRecords([]);
      setChartPoints([]);
      setError(null);
      setLoading(false);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const [firstRecordsPage, chartPage] = await Promise.all([
        getGrowthRecords(accessToken, profileId, familyId),
        getGrowthChart(accessToken, profileId, familyId),
      ]);
      let nextRecords = firstRecordsPage.content;
      for (
        let page = 1;
        notificationRecordId != null &&
        !nextRecords.some(record => record.id === notificationRecordId) &&
        !firstRecordsPage.last &&
        page < firstRecordsPage.totalPages;
        page += 1
      ) {
        const nextPage = await getGrowthRecords(
          accessToken,
          profileId,
          familyId,
          page,
        );
        if (generation !== loadGeneration.current) return;
        nextRecords = [...nextRecords, ...nextPage.content];
        if (nextPage.last) break;
      }
      if (generation !== loadGeneration.current) return;
      setRecords(nextRecords);
      setChartPoints(chartPage.content);
    } catch (requestError) {
      if (generation !== loadGeneration.current) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải chỉ số tăng trưởng.',
      );
    } finally {
      if (generation === loadGeneration.current) setLoading(false);
    }
  }, [accessToken, profileId, familyId, notificationRecordId]);

  useEffect(() => {
    notificationTargetScroll.current = null;
  }, [notificationRecordId]);

  useEffect(() => {
    load();
  }, [load]);

  async function save() {
    if (!canEdit) return;
    if (
      !profileId ||
      !/^\d{4}-\d{2}-\d{2}$/.test(draft.recordDate) ||
      draft.recordDate > todayLocalIsoDate() ||
      draft.weightKg <= 0 ||
      draft.heightCm <= 0
    ) {
      setFormError('Vui lòng nhập ngày, cân nặng và chiều cao hợp lệ.');
      scrollRef.current?.scrollTo({ y: 0, animated: true });
      return;
    }
    setSaving(true);
    setFormError(null);
    try {
      await addGrowthRecord(
        accessToken,
        profileId,
        {
          ...draft,
          notes: draft.notes?.trim() || undefined,
        },
        familyId,
      );
      setFormOpen(false);
      setDraft(emptyDraft());
      setFormError(null);
      await load();
    } catch (requestError) {
      setFormError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể lưu chỉ số tăng trưởng.',
      );
    } finally {
      setSaving(false);
    }
  }

  return (
    <View style={[styles.screen, { backgroundColor: colors.background }]}>
      <ScreenHeader
        colors={colors}
        title="Tăng trưởng"
        subtitleLines={notificationRecordId ? 2 : undefined}
        subtitle={
          notificationRecordId && profileName
            ? [profileName, familyName, !canEdit && 'Chỉ xem']
                .filter(Boolean)
                .join(' · ')
            : 'Cân nặng và chiều cao theo hồ sơ đang xem'
        }
        onBack={onBack}
        right={
          profileId && canEdit ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Thêm chỉ số"
              onPress={() => {
                setDraft(emptyDraft());
                setFormOpen(true);
                setFormError(null);
                setError(null);
              }}
              style={({ pressed }) => [
                styles.addButton,
                { backgroundColor: colors.primary },
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.addText, { color: colors.onPrimary }]}>
                +
              </Text>
            </Pressable>
          ) : null
        }
      />
      <ScrollView
        keyboardShouldPersistTaps="handled"
        ref={scrollRef}
        contentContainerStyle={styles.content}
        style={{ backgroundColor: colors.background }}
      >
        <CareContextBanner
          colors={colors}
          familyName={familyName}
          profileName={profileName}
          canEdit={canEdit}
        />
        {error ? (
          <RetryBanner colors={colors} message={error} onRetry={load} />
        ) : null}
        {notificationRecordId &&
        profileId &&
        !isLoading &&
        !error &&
        !records.some(record => record.id === notificationRecordId) ? (
          <View
            accessibilityRole="alert"
            style={[
              styles.notificationTargetNotice,
              { borderColor: colors.warning, backgroundColor: colors.surface },
            ]}
          >
            <Text
              style={[styles.notificationTargetTitle, { color: colors.text }]}
            >
              Không tìm thấy chỉ số tăng trưởng này
            </Text>
            <Text
              style={[
                styles.notificationTargetText,
                { color: colors.textSecondary },
              ]}
            >
              Bản ghi có thể đã thay đổi kể từ khi gửi thông báo. Tải lại để
              kiểm tra.
            </Text>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Tải lại chỉ số từ thông báo"
              onPress={load}
              style={styles.notificationTargetRetry}
            >
              <Text
                style={[
                  styles.notificationTargetRetryText,
                  { color: colors.primary },
                ]}
              >
                Tải lại
              </Text>
            </Pressable>
          </View>
        ) : null}
        {!profileId ? (
          <Empty colors={colors} />
        ) : isLoading ? (
          <ActivityIndicator
            accessibilityLabel="Đang tải chỉ số tăng trưởng"
            color={colors.primary}
            style={styles.loader}
          />
        ) : (
          <>
            {isFormOpen && canEdit ? (
              <GrowthForm
                colors={colors}
                draft={draft}
                error={formError}
                isSaving={isSaving}
                onCancel={() => {
                  setFormOpen(false);
                  setFormError(null);
                }}
                onChange={setDraft}
                onSave={save}
              />
            ) : null}
            {chartPoints.length > 0 ? (
              <GrowthChart colors={colors} points={chartPoints} />
            ) : null}
            {records.length === 0 ? (
              <Empty colors={colors} canEdit={canEdit} />
            ) : (
              records.map(record => (
                <RecordCard
                  key={record.id}
                  colors={colors}
                  record={record}
                  isNotificationTarget={record.id === notificationRecordId}
                  onTargetLayout={event => {
                    if (
                      record.id !== notificationRecordId ||
                      notificationTargetScroll.current === record.id
                    )
                      return;
                    notificationTargetScroll.current = record.id;
                    const targetY = event.nativeEvent.layout.y;
                    requestAnimationFrame(() =>
                      scrollRef.current?.scrollTo({
                        y: Math.max(0, targetY - spacing.md),
                        animated: true,
                      }),
                    );
                  }}
                />
              ))
            )}
          </>
        )}
      </ScrollView>
    </View>
  );
}

function GrowthChart({
  colors,
  points,
}: {
  colors: MediCareColors;
  points: GrowthChartPoint[];
}) {
  const visiblePoints = [...points]
    .sort((first, second) => first.recordDate.localeCompare(second.recordDate))
    .slice(-6);
  const weights = visiblePoints.map(point => point.weightKg);
  const heights = visiblePoints.map(point => point.heightCm);
  const weightRange = range(weights);
  const heightRange = range(heights);
  const { fontScale } = useWindowDimensions();
  const labelWidth = { width: 78 * Math.max(1, fontScale) };

  return (
    <View
      accessibilityLabel="Xu hướng tăng trưởng"
      style={[styles.chart, cardSurface(colors)]}
    >
      <Text style={[styles.chartTitle, { color: colors.text }]}>Xu hướng</Text>
      <Text style={[styles.chartSubtitle, { color: colors.textSecondary }]}>
        {visiblePoints.length === 1
          ? 'Lần ghi nhận gần nhất'
          : `${visiblePoints.length} lần ghi nhận gần nhất`}
      </Text>
      {visiblePoints.map(point => (
        <View
          key={point.recordDate}
          style={[styles.chartRow, { borderTopColor: colors.outline }]}
        >
          <Text style={[styles.chartDate, { color: colors.text }]}>
            {displayIsoDate(point.recordDate)}
          </Text>
          <Text style={[styles.chartValue, { color: colors.textSecondary }]}>
            {point.weightKg} kg · {point.heightCm} cm
          </Text>
          <View style={styles.chartMeasure}>
            <Text
              style={[
                styles.trackLabel,
                labelWidth,
                { color: colors.textSecondary },
              ]}
            >
              Cân nặng
            </Text>
            <View
              style={[styles.track, { backgroundColor: colors.surfaceLow }]}
            >
              <View
                style={[
                  styles.bar,
                  {
                    backgroundColor: colors.primary,
                    width: `${barPercent(point.weightKg, weightRange)}%`,
                  },
                ]}
              />
            </View>
          </View>
          <View style={styles.chartMeasure}>
            <Text
              style={[
                styles.trackLabel,
                labelWidth,
                { color: colors.textSecondary },
              ]}
            >
              Chiều cao
            </Text>
            <View
              style={[styles.track, { backgroundColor: colors.surfaceLow }]}
            >
              <View
                style={[
                  styles.bar,
                  {
                    backgroundColor: colors.success,
                    width: `${barPercent(point.heightCm, heightRange)}%`,
                  },
                ]}
              />
            </View>
          </View>
        </View>
      ))}
    </View>
  );
}

function GrowthForm({
  colors,
  draft,
  error,
  isSaving,
  onCancel,
  onChange,
  onSave,
}: {
  colors: MediCareColors;
  draft: GrowthRecordCreateRequest;
  error: string | null;
  isSaving: boolean;
  onCancel: () => void;
  onChange: React.Dispatch<React.SetStateAction<GrowthRecordCreateRequest>>;
  onSave: () => void;
}) {
  return (
    <View style={[styles.form, cardSurface(colors)]}>
      <Text style={[styles.formTitle, { color: colors.text }]}>
        Thêm chỉ số
      </Text>
      {error ? (
        <View
          accessibilityRole="alert"
          style={[styles.formError, { borderColor: colors.error }]}
        >
          <Text style={[styles.formErrorText, { color: colors.error }]}>
            {error}
          </Text>
        </View>
      ) : null}
      <PickerShortcut
        colors={colors}
        label="Ngày ghi nhận *"
        mode="date"
        format="display-date"
        value={displayIsoDate(draft.recordDate)}
        maximumDate={new Date()}
        onChange={value =>
          onChange(current => ({
            ...current,
            recordDate: parseDisplayDate(value) ?? value,
          }))
        }
        onChangeText={value =>
          onChange(current => {
            // Keep the ISO date once the text is a full day; until then the
            // half-typed text stays in the field.
            const text = maskDisplayDate(
              value,
              displayIsoDate(current.recordDate),
            );
            return { ...current, recordDate: parseDisplayDate(text) ?? text };
          })
        }
        keyboardType="numeric"
        placeholder="DD/MM/YYYY"
        maxLength={10}
      />
      <View style={styles.formRow}>
        <View style={styles.formHalf}>
          <Field
            colors={colors}
            label="Cân nặng (kg) *"
            keyboardType="decimal-pad"
            value={String(draft.weightKg || '')}
            onChangeText={value =>
              onChange(current => ({
                ...current,
                weightKg: parseNumber(value),
              }))
            }
          />
        </View>
        <View style={styles.formHalf}>
          <Field
            colors={colors}
            label="Chiều cao (cm) *"
            keyboardType="decimal-pad"
            value={String(draft.heightCm || '')}
            onChangeText={value =>
              onChange(current => ({
                ...current,
                heightCm: parseNumber(value),
              }))
            }
          />
        </View>
      </View>
      <Field
        colors={colors}
        label="Vòng đầu (cm)"
        keyboardType="decimal-pad"
        value={
          draft.headCircumferenceCm ? String(draft.headCircumferenceCm) : ''
        }
        onChangeText={value =>
          onChange(current => ({
            ...current,
            headCircumferenceCm: parseOptionalNumber(value),
          }))
        }
      />
      <Field
        colors={colors}
        label="Ghi chú"
        multiline
        value={draft.notes || ''}
        onChangeText={value =>
          onChange(current => ({ ...current, notes: value }))
        }
      />
      <View style={styles.formActions}>
        <Pressable
          accessibilityLabel="Hủy thêm chỉ số tăng trưởng"
          accessibilityRole="button"
          onPress={onCancel}
          style={styles.cancelButton}
        >
          <Text style={[styles.cancelText, { color: colors.textSecondary }]}>
            Hủy
          </Text>
        </Pressable>
        <Pressable
          accessibilityLabel="Lưu chỉ số tăng trưởng"
          accessibilityRole="button"
          disabled={isSaving}
          onPress={onSave}
          style={({ pressed }) => [
            styles.saveButton,
            { backgroundColor: colors.primary },
            isSaving && styles.disabled,
            pressed && styles.pressed,
          ]}
        >
          {isSaving ? (
            <ActivityIndicator color={colors.onPrimary} />
          ) : (
            <Text style={[styles.saveText, { color: colors.onPrimary }]}>
              Lưu
            </Text>
          )}
        </Pressable>
      </View>
    </View>
  );
}

function RecordCard({
  colors,
  record,
  isNotificationTarget,
  onTargetLayout,
}: {
  colors: MediCareColors;
  record: GrowthRecord;
  isNotificationTarget: boolean;
  onTargetLayout: (event: LayoutChangeEvent) => void;
}) {
  return (
    <View
      style={[
        styles.card,
        isNotificationTarget && styles.notificationTargetCard,
        {
          backgroundColor: colors.surface,
          borderColor: isNotificationTarget ? colors.primary : colors.outline,
        },
      ]}
      onLayout={isNotificationTarget ? onTargetLayout : undefined}
    >
      {isNotificationTarget ? (
        <Text
          style={[styles.notificationTargetBadge, { color: colors.primary }]}
        >
          Từ thông báo
        </Text>
      ) : null}
      <View style={styles.cardHeader}>
        <IconTile domain="growth" icon="growth" />
        <Text style={[styles.recordDate, { color: colors.text }]}>
          {displayIsoDate(record.recordDate)}
        </Text>
      </View>
      <Text style={[styles.recordText, { color: colors.textSecondary }]}>
        {record.weightKg} kg · {record.heightCm} cm
        {record.bmi ? ` · BMI ${record.bmi}` : ''}
      </Text>
      {record.isAnomalous ? (
        <Text style={[styles.warning, { color: colors.error }]}>
          Cần theo dõi thêm
        </Text>
      ) : null}
    </View>
  );
}

function Field({
  colors,
  label,
  value,
  onChangeText,
  keyboardType,
  multiline,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  keyboardType?: 'default' | 'decimal-pad';
  multiline?: boolean;
}) {
  return (
    <View style={styles.field}>
      <Text style={[styles.fieldLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={label}
        keyboardType={keyboardType}
        multiline={multiline}
        onChangeText={onChangeText}
        placeholderTextColor={colors.textMuted}
        style={[
          styles.input,
          {
            backgroundColor: colors.background,
            borderColor: colors.outline,
            color: colors.text,
          },
          multiline && styles.multiline,
        ]}
        value={value}
      />
    </View>
  );
}

function Empty({
  colors,
  canEdit = true,
}: {
  colors: MediCareColors;
  canEdit?: boolean;
}) {
  return (
    <View style={[styles.empty, cardSurface(colors)]}>
      <Text style={[styles.emptyTitle, { color: colors.text }]}>
        Chưa có chỉ số
      </Text>
      <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
        {canEdit
          ? 'Thêm cân nặng và chiều cao để theo dõi xu hướng tăng trưởng.'
          : 'Hồ sơ này chỉ xem. Người quản lý hồ sơ chưa ghi chỉ số nào.'}
      </Text>
    </View>
  );
}

function emptyDraft(): GrowthRecordCreateRequest {
  return { recordDate: todayLocalIsoDate(), weightKg: 0, heightCm: 0 };
}

function parseNumber(value: string) {
  const number = Number(value.trim());
  return Number.isFinite(number) ? number : 0;
}
function parseOptionalNumber(value: string) {
  const trimmed = value.trim();
  if (!trimmed) return undefined;
  const number = Number(trimmed);
  return Number.isFinite(number) ? number : undefined;
}
function range(values: number[]) {
  return { min: Math.min(...values), max: Math.max(...values) };
}
function barPercent(value: number, bounds: { min: number; max: number }) {
  if (bounds.max <= bounds.min) return 72;
  return Math.max(
    8,
    Math.min(100, ((value - bounds.min) / (bounds.max - bounds.min)) * 92 + 8),
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.md },
  addButton: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  addText: { fontSize: 28, lineHeight: 30 },
  loader: { marginVertical: spacing.xl },
  notificationTargetNotice: {
    borderWidth: 1,
    borderLeftWidth: 4,
    borderRadius: radius.sm,
    padding: spacing.md,
    gap: spacing.xs,
  },
  notificationTargetTitle: typography.label,
  notificationTargetText: typography.bodySmall,
  notificationTargetRetry: {
    minHeight: 44,
    alignSelf: 'flex-start',
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
  },
  notificationTargetRetryText: typography.label,
  notificationTargetBadge: { ...typography.label, alignSelf: 'flex-start' },
  form: { borderRadius: radius.lg, padding: spacing.md, gap: spacing.sm },
  formTitle: typography.section,
  formError: {
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
  },
  formErrorText: typography.bodySmall,
  formRow: { gap: spacing.sm },
  formHalf: { width: '100%' },
  field: { gap: spacing.xs },
  fieldLabel: typography.label,
  input: {
    minHeight: 48,
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.sm,
    fontSize: 16,
  },
  multiline: {
    minHeight: 82,
    textAlignVertical: 'top',
    paddingTop: spacing.sm,
  },
  formActions: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    alignItems: 'center',
    gap: spacing.lg,
    marginTop: spacing.sm,
  },
  cancelButton: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  cancelText: typography.label,
  saveButton: {
    minHeight: 48,
    minWidth: 82,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  saveText: typography.label,
  disabled: { opacity: 0.65 },
  pressed: { opacity: 0.78 },
  card: {
    borderRadius: radius.md,
    borderWidth: StyleSheet.hairlineWidth,
    padding: spacing.md,
    gap: spacing.sm,
  },
  notificationTargetCard: { borderWidth: 2 },
  cardHeader: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  recordDate: { ...typography.section, flex: 1 },
  recordText: typography.body,
  warning: typography.label,
  empty: { borderRadius: radius.md, padding: spacing.lg },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, marginTop: spacing.xs },
  chart: { borderRadius: radius.md, padding: spacing.md, gap: spacing.sm },
  chartTitle: typography.section,
  chartSubtitle: typography.bodySmall,
  chartRow: {
    gap: spacing.xs,
    paddingVertical: spacing.sm,
    borderTopWidth: StyleSheet.hairlineWidth,
  },
  chartDate: typography.label,
  chartValue: typography.body,
  chartMeasure: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  trackLabel: { ...typography.bodySmall, width: 78 },
  track: { flex: 1, height: 7, borderRadius: radius.pill, overflow: 'hidden' },
  bar: { height: '100%', borderRadius: radius.pill },
});
