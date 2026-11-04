import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
} from 'react-native';
import {
  administerDose,
  createVaccination,
  getVaccinations,
  type CreateVaccinationRequest,
  type VaccinationDose,
  type VaccinationDoseStatus,
  type VaccinationRecord,
} from '../api/vaccination';
import { ApiError } from '../api/http';
import { IconTile } from '../ui/IconTile';
import { RetryBanner } from '../components/RetryBanner';
import { PickerShortcut } from '../components/PickerShortcut';
import { CareContextBanner } from '../components/CareContextBanner';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import {
  displayIsoDate,
  maskDisplayDate,
  parseDisplayDate,
  todayLocalIsoDate,
} from './localCalendarDate';

export function VaccinationScreen({
  colors,
  accessToken,
  profileId,
  familyId,
  profileName,
  familyName,
  canEdit = true,
  onBack,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId?: number | null;
  familyId?: number | null;
  profileName?: string;
  familyName?: string;
  canEdit?: boolean;
  onBack?: () => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compact = width < 350 || fontScale >= 1.8;
  const [records, setRecords] = useState<VaccinationRecord[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [isSaving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [dateError, setDateError] = useState<string | null>(null);
  const [isFormOpen, setFormOpen] = useState(false);
  const [pendingDose, setPendingDose] = useState<VaccinationDose | null>(null);
  const [administerDate, setAdministerDate] = useState('');
  const [administerError, setAdministerError] = useState<string | null>(null);
  const [isAdministering, setAdministering] = useState(false);
  const [draft, setDraft] = useState<CreateVaccinationRequest>(() =>
    emptyDraft(),
  );

  const load = useCallback(async () => {
    if (!profileId) {
      setLoading(false);
      setRecords([]);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const page = await getVaccinations(accessToken, profileId, familyId);
      setRecords(page.content);
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải lịch tiêm chủng.',
      );
    } finally {
      setLoading(false);
    }
  }, [accessToken, profileId, familyId]);

  useEffect(() => {
    load();
  }, [load]);

  async function save() {
    if (!canEdit) return;
    if (!profileId || !draft.vaccineName.trim()) {
      setError('Vui lòng nhập tên vắc-xin.');
      return;
    }
    const scheduledDate = parseDisplayDate(draft.date);
    if (!scheduledDate || scheduledDate < todayLocalIsoDate()) {
      setDateError('Nhập ngày dự kiến DD/MM/YYYY, không ở quá khứ.');
      return;
    }
    setSaving(true);
    setError(null);
    setDateError(null);
    try {
      await createVaccination(
        accessToken,
        profileId,
        {
          ...draft,
          date: scheduledDate,
          vaccineName: draft.vaccineName.trim(),
          location: draft.location?.trim() || undefined,
          notes: draft.notes?.trim() || undefined,
        },
        familyId,
      );
      setFormOpen(false);
      setDraft(emptyDraft());
      setDateError(null);
      await load();
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tạo lịch tiêm chủng.',
      );
    } finally {
      setSaving(false);
    }
  }

  function reviewDose(dose: VaccinationDose) {
    if (!canEdit) return;
    setPendingDose(dose);
    setAdministerDate(displayIsoDate(todayLocalIsoDate()));
    setAdministerError(null);
  }

  async function markAdministered() {
    if (!canEdit) return;
    if (!pendingDose || isAdministering) return;
    const dateAdministered = parseDisplayDate(administerDate);
    if (!dateAdministered || dateAdministered > todayLocalIsoDate()) {
      setAdministerError('Nhập ngày đã tiêm hợp lệ, không sau hôm nay.');
      return;
    }
    setAdministering(true);
    setError(null);
    setAdministerError(null);
    try {
      await administerDose(
        accessToken,
        pendingDose.id,
        {
          dateAdministered,
          location: pendingDose.location,
          notes: pendingDose.notes,
        },
        familyId,
      );
      setPendingDose(null);
      await load();
    } catch (requestError) {
      setAdministerError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể cập nhật mũi tiêm.',
      );
    } finally {
      setAdministering(false);
    }
  }

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      style={[styles.screen, { backgroundColor: colors.background }]}
    >
      <ScrollView
        contentContainerStyle={styles.content}
        keyboardDismissMode="on-drag"
        keyboardShouldPersistTaps="handled"
        style={styles.scroll}
      >
        {onBack ? (
          <Pressable
            accessibilityLabel="Quay lại"
            accessibilityRole="button"
            onPress={onBack}
            style={styles.backButton}
          >
            <Text
              accessibilityElementsHidden
              allowFontScaling={false}
              importantForAccessibility="no"
              style={[styles.backText, { color: colors.text }]}
            >
              ‹
            </Text>
          </Pressable>
        ) : null}
        <View style={styles.titleRow}>
          <View style={styles.titleBody}>
            <Text style={[styles.title, { color: colors.text }]}>
              Tiêm chủng
            </Text>
            {!compact ? (
              <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
                Các mũi tiêm theo hồ sơ đang xem
              </Text>
            ) : null}
          </View>
          {profileId && canEdit ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Thêm lịch tiêm chủng"
              onPress={() => {
                setDraft(emptyDraft());
                setFormOpen(true);
                setError(null);
                setDateError(null);
              }}
              style={({ pressed }) => [
                styles.addButton,
                { backgroundColor: colors.primary },
                pressed && styles.pressed,
              ]}
            >
              <Text
                accessibilityElementsHidden
                allowFontScaling={false}
                importantForAccessibility="no"
                style={[styles.addText, { color: colors.onPrimary }]}
              >
                +
              </Text>
            </Pressable>
          ) : null}
        </View>
        <CareContextBanner
          colors={colors}
          profileName={profileName}
          familyName={familyName}
          canEdit={canEdit}
        />
        {error ? (
          <RetryBanner colors={colors} message={error} onRetry={load} />
        ) : null}
        {!profileId ? (
          <Empty
            colors={colors}
            title="Chưa có hồ sơ"
            text="Hoàn tất hồ sơ sức khỏe để theo dõi tiêm chủng."
          />
        ) : isLoading ? (
          <ActivityIndicator
            accessibilityLabel="Đang tải lịch tiêm chủng"
            color={colors.primary}
            style={styles.loader}
          />
        ) : (
          <>
            {isFormOpen && canEdit ? (
              <CreateForm
                colors={colors}
                draft={draft}
                dateError={dateError}
                isSaving={isSaving}
                onCancel={() => setFormOpen(false)}
                onChange={setDraft}
                onDateErrorClear={() => setDateError(null)}
                onSave={save}
              />
            ) : null}
            {records.length === 0 ? (
              <Empty
                colors={colors}
                title="Chưa có lịch tiêm"
                text="Thêm mũi tiêm đầu tiên."
              />
            ) : (
              records.map(record => (
                <RecordCard
                  key={record.id}
                  colors={colors}
                  record={record}
                  canEdit={canEdit}
                  pendingDoseId={pendingDose?.id ?? null}
                  administerDate={administerDate}
                  administerError={administerError}
                  isAdministering={isAdministering}
                  onReview={reviewDose}
                  onAdministerDateChange={value => {
                    setAdministerDate(current =>
                      maskDisplayDate(value, current),
                    );
                    setAdministerError(null);
                  }}
                  onCancelReview={() => setPendingDose(null)}
                  onConfirmAdminister={markAdministered}
                />
              ))
            )}
          </>
        )}
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

function RecordCard({
  colors,
  record,
  canEdit,
  pendingDoseId,
  administerDate,
  administerError,
  isAdministering,
  onReview,
  onAdministerDateChange,
  onCancelReview,
  onConfirmAdminister,
}: {
  colors: MediCareColors;
  record: VaccinationRecord;
  canEdit: boolean;
  pendingDoseId: number | null;
  administerDate: string;
  administerError: string | null;
  isAdministering: boolean;
  onReview: (dose: VaccinationDose) => void;
  onAdministerDateChange: (value: string) => void;
  onCancelReview: () => void;
  onConfirmAdminister: () => void;
}) {
  return (
    <View
      style={[
        styles.card,
        { backgroundColor: colors.surface, borderColor: colors.outline },
      ]}
    >
      <View style={styles.cardHeader}>
        <IconTile domain="vaccination" icon="vaccine" />
        <Text style={[styles.recordTitle, { color: colors.text }]}>
          {record.vaccineName}
        </Text>
      </View>
      <Text style={[styles.recordNotes, { color: colors.textSecondary }]}>
        {record.totalDoses ? `${record.totalDoses} mũi` : 'Lịch tiêm'}
        {record.doseIntervalDays
          ? ` · cách ${record.doseIntervalDays} ngày`
          : ''}
      </Text>
      {record.doses.map(dose => (
        <View
          key={dose.id}
          style={[styles.doseRow, { borderTopColor: colors.outline }]}
        >
          <Text style={[styles.doseTitle, { color: colors.text }]}>
            Mũi {dose.doseNumber} · {statusLabel(dose.status)}
          </Text>
          <Text style={[styles.doseText, { color: colors.textSecondary }]}>
            {dose.dateAdministered
              ? displayIsoDate(dose.dateAdministered)
              : dose.scheduledDate
              ? displayIsoDate(dose.scheduledDate)
              : 'Chưa có ngày'}
          </Text>
          {dose.status === 'PENDING' && canEdit ? (
            pendingDoseId === dose.id ? (
              <View
                style={[
                  styles.confirmPanel,
                  { backgroundColor: colors.background },
                ]}
              >
                <Text style={[styles.confirmTitle, { color: colors.text }]}>
                  Xác nhận mũi {dose.doseNumber} đã tiêm
                </Text>
                <Text
                  style={[styles.confirmHint, { color: colors.textSecondary }]}
                >
                  Ngày thực tế đã tiêm (DD/MM/YYYY). Các mũi tiếp theo có thể
                  được dời lịch.
                </Text>
                <PickerShortcut
                  colors={colors}
                  label={`Ngày đã tiêm mũi ${dose.doseNumber} *`}
                  mode="date"
                  format="display-date"
                  value={administerDate}
                  maximumDate={new Date()}
                  onChange={onAdministerDateChange}
                  onChangeText={onAdministerDateChange}
                  placeholder="DD/MM/YYYY"
                  keyboardType="numeric"
                  maxLength={10}
                  disabled={isAdministering}
                />
                {administerError ? (
                  <Text
                    accessibilityRole="alert"
                    style={[styles.confirmHint, { color: colors.error }]}
                  >
                    {administerError}
                  </Text>
                ) : null}
                <View style={styles.confirmActions}>
                  <Pressable
                    accessibilityLabel="Hủy xác nhận đã tiêm"
                    accessibilityRole="button"
                    disabled={isAdministering}
                    onPress={onCancelReview}
                    style={styles.cancelButton}
                  >
                    <Text
                      style={[
                        styles.cancelText,
                        { color: colors.textSecondary },
                      ]}
                    >
                      Quay lại
                    </Text>
                  </Pressable>
                  <Pressable
                    accessibilityLabel={`Xác nhận đã tiêm mũi ${dose.doseNumber}`}
                    accessibilityRole="button"
                    disabled={isAdministering}
                    onPress={onConfirmAdminister}
                    style={[
                      styles.administerButton,
                      { backgroundColor: colors.primary },
                      isAdministering && styles.disabled,
                    ]}
                  >
                    {isAdministering ? (
                      <ActivityIndicator color={colors.onPrimary} />
                    ) : (
                      <Text
                        style={[
                          styles.administerText,
                          { color: colors.onPrimary },
                        ]}
                      >
                        Xác nhận đã tiêm
                      </Text>
                    )}
                  </Pressable>
                </View>
              </View>
            ) : (
              <Pressable
                accessibilityRole="button"
                accessibilityLabel={`Đánh dấu đã tiêm mũi ${dose.doseNumber}`}
                disabled={isAdministering}
                onPress={() => onReview(dose)}
                style={({ pressed }) => [
                  styles.administerButton,
                  { backgroundColor: colors.primary },
                  pressed && styles.pressed,
                ]}
              >
                <Text
                  style={[styles.administerText, { color: colors.onPrimary }]}
                >
                  Đã tiêm
                </Text>
              </Pressable>
            )
          ) : null}
        </View>
      ))}
    </View>
  );
}

function CreateForm({
  colors,
  draft,
  dateError,
  isSaving,
  onCancel,
  onChange,
  onDateErrorClear,
  onSave,
}: {
  colors: MediCareColors;
  draft: CreateVaccinationRequest;
  dateError: string | null;
  isSaving: boolean;
  onCancel: () => void;
  onChange: React.Dispatch<React.SetStateAction<CreateVaccinationRequest>>;
  onDateErrorClear: () => void;
  onSave: () => void;
}) {
  return (
    <View style={[styles.form, { backgroundColor: colors.surface }]}>
      <Text style={[styles.formTitle, { color: colors.text }]}>
        Thêm lịch tiêm
      </Text>
      <Field
        colors={colors}
        label="Tên vắc-xin *"
        value={draft.vaccineName}
        onChangeText={value =>
          onChange(current => ({ ...current, vaccineName: value }))
        }
      />
      <View style={styles.formRow}>
        <View style={styles.formHalf}>
          <Field
            colors={colors}
            label="Mũi số"
            keyboardType="number-pad"
            value={String(draft.doseNumber)}
            onChangeText={value =>
              onChange(current => ({
                ...current,
                doseNumber: Number(value) || 1,
              }))
            }
          />
        </View>
        <View style={styles.formHalf}>
          <PickerShortcut
            colors={colors}
            label="Ngày dự kiến *"
            mode="date"
            format="display-date"
            value={draft.date}
            minimumDate={new Date(new Date().setHours(0, 0, 0, 0))}
            onChange={date => {
              onChange(current => ({ ...current, date }));
              onDateErrorClear();
            }}
            onChangeText={value => {
              onChange(current => ({
                ...current,
                date: maskDisplayDate(value, current.date),
              }));
              onDateErrorClear();
            }}
            placeholder="DD/MM/YYYY"
            keyboardType="numeric"
            maxLength={10}
          />
          {dateError ? (
            <Text
              accessibilityRole="alert"
              style={[styles.formError, { color: colors.error }]}
            >
              {dateError}
            </Text>
          ) : null}
        </View>
      </View>
      <Field
        colors={colors}
        label="Địa điểm"
        value={draft.location || ''}
        onChangeText={value =>
          onChange(current => ({ ...current, location: value }))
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
          accessibilityLabel="Hủy thêm lịch tiêm"
          accessibilityRole="button"
          onPress={onCancel}
          style={styles.cancelButton}
        >
          <Text style={[styles.cancelText, { color: colors.textSecondary }]}>
            Hủy
          </Text>
        </Pressable>
        <Pressable
          accessibilityLabel="Lưu lịch tiêm"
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

function Field({
  colors,
  label,
  value,
  onChangeText,
  keyboardType,
  multiline,
  placeholder,
  maxLength,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  keyboardType?: 'default' | 'number-pad' | 'numeric';
  multiline?: boolean;
  placeholder?: string;
  maxLength?: number;
}) {
  return (
    <View style={styles.field}>
      <Text style={[styles.fieldLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={label}
        keyboardType={keyboardType}
        maxLength={maxLength}
        multiline={multiline}
        onChangeText={onChangeText}
        placeholder={placeholder}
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
  title,
  text,
}: {
  colors: MediCareColors;
  title: string;
  text: string;
}) {
  return (
    <View style={[styles.empty, { backgroundColor: colors.surface }]}>
      <Text style={[styles.emptyTitle, { color: colors.text }]}>{title}</Text>
      <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
        {text}
      </Text>
    </View>
  );
}

function emptyDraft(): CreateVaccinationRequest {
  return {
    vaccineName: '',
    doseNumber: 1,
    status: 'PENDING',
    date: displayIsoDate(todayLocalIsoDate()),
  };
}

function statusLabel(status: VaccinationDoseStatus) {
  return status === 'COMPLETED'
    ? 'Đã tiêm'
    : status === 'MISSED'
    ? 'Bỏ lỡ'
    : 'Chờ tiêm';
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  scroll: { flex: 1 },
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.md },
  backButton: { width: 48, height: 48, justifyContent: 'center' },
  backText: { fontSize: 36, lineHeight: 40 },
  titleRow: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: spacing.sm,
  },
  titleBody: { flex: 1, minWidth: 0, paddingTop: spacing.xs },
  title: { ...typography.title, fontSize: 20, lineHeight: 27 },
  subtitle: typography.bodySmall,
  addButton: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  addText: { fontSize: 28, lineHeight: 30 },
  loader: { marginVertical: spacing.xl },
  card: {
    borderRadius: radius.md,
    borderWidth: StyleSheet.hairlineWidth,
    padding: spacing.md,
    gap: spacing.sm,
  },
  cardHeader: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  recordTitle: { ...typography.section, flex: 1 },
  recordNotes: typography.body,
  doseRow: {
    gap: spacing.xs,
    borderTopWidth: StyleSheet.hairlineWidth,
    paddingTop: spacing.sm,
  },
  doseTitle: typography.label,
  doseText: typography.body,
  administerButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    alignSelf: 'flex-start',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  administerText: typography.label,
  confirmPanel: {
    borderRadius: radius.sm,
    padding: spacing.sm,
    gap: spacing.xs,
  },
  confirmTitle: typography.section,
  confirmHint: typography.bodySmall,
  confirmActions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.sm,
  },
  form: { borderRadius: radius.lg, padding: spacing.sm, gap: spacing.xs },
  formTitle: { ...typography.section, fontSize: 18, lineHeight: 24 },
  formError: typography.bodySmall,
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
  empty: { borderRadius: radius.md, padding: spacing.lg },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, marginTop: spacing.xs },
});
