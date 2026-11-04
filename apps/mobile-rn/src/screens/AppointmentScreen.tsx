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
  View,
} from 'react-native';
import {
  cancelAppointment,
  completeAppointment,
  createAppointment,
  getAppointments,
  type Appointment,
  type AppointmentCreateRequest,
} from '../api/appointment';
import { ApiError } from '../api/http';
import { RetryBanner } from '../components/RetryBanner';
import { PickerShortcut } from '../components/PickerShortcut';
import { CareContextBanner } from '../components/CareContextBanner';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { IconTile } from '../ui/IconTile';
import {
  defaultAppointmentDateTime,
  maskAppointmentTime,
  parseAppointmentDateTime,
  type AppointmentDateTimeInput,
} from './appointmentDateTime';
import { maskDisplayDate } from './localCalendarDate';

export function AppointmentScreen({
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
  onBack: () => void;
}) {
  const [appointments, setAppointments] = useState<Appointment[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [isSaving, setSaving] = useState(false);
  const [isFormOpen, setFormOpen] = useState(false);
  const [actionId, setActionId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [draft, setDraft] = useState<AppointmentCreateRequest>(() =>
    emptyDraft(profileId),
  );
  const [dateTime, setDateTime] = useState<AppointmentDateTimeInput>(
    defaultAppointmentDateTime,
  );
  const [dateTimeError, setDateTimeError] = useState<string | null>(null);

  const load = useCallback(async () => {
    if (!profileId) {
      setAppointments([]);
      setLoading(false);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const page = await getAppointments(accessToken, profileId, familyId);
      setAppointments(
        page.content.filter(item => item.healthProfileId === profileId),
      );
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải lịch hẹn.',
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
    const appointmentDate = parseAppointmentDateTime(dateTime);
    if (!profileId || !appointmentDate) {
      setDateTimeError('Nhập ngày DD/MM/YYYY và giờ HH:mm trong tương lai.');
      return;
    }
    setSaving(true);
    setError(null);
    setDateTimeError(null);
    try {
      await createAppointment(
        accessToken,
        {
          ...draft,
          healthProfileId: profileId,
          appointmentDate,
          hospitalName: draft.hospitalName?.trim() || undefined,
          doctorName: draft.doctorName?.trim() || undefined,
          address: draft.address?.trim() || undefined,
          notes: draft.notes?.trim() || undefined,
        },
        familyId,
      );
      setFormOpen(false);
      setDraft(emptyDraft(profileId));
      setDateTime(defaultAppointmentDateTime());
      await load();
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tạo lịch hẹn.',
      );
    } finally {
      setSaving(false);
    }
  }

  async function runAction(
    appointment: Appointment,
    action: 'cancel' | 'complete',
  ) {
    if (!canEdit || actionId !== null) return;
    setActionId(appointment.id);
    setError(null);
    try {
      if (action === 'cancel')
        await cancelAppointment(accessToken, appointment.id, familyId);
      else await completeAppointment(accessToken, appointment.id, familyId);
      await load();
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể cập nhật lịch hẹn.',
      );
    } finally {
      setActionId(null);
    }
  }

  const upcoming = appointments
    .filter(
      item => item.status === 'SCHEDULED' && isFuture(item.appointmentDate),
    )
    .sort((a, b) => a.appointmentDate.localeCompare(b.appointmentDate));
  const history = appointments
    .filter(item => !upcoming.includes(item))
    .sort((a, b) => b.appointmentDate.localeCompare(a.appointmentDate));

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
        <View style={styles.header}>
          <View style={styles.headerMain}>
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
            <View style={styles.headerBody}>
              <Text style={[styles.title, { color: colors.text }]}>
                Lịch hẹn
              </Text>
            </View>
            {profileId && canEdit ? (
              <Pressable
                accessibilityLabel="Thêm lịch hẹn"
                accessibilityRole="button"
                onPress={() => {
                  setDraft(emptyDraft(profileId));
                  setDateTime(defaultAppointmentDateTime());
                  setDateTimeError(null);
                  setFormOpen(true);
                  setError(null);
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
          <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
            Thời gian và địa điểm khám theo hồ sơ đang xem
          </Text>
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
          <Empty colors={colors} />
        ) : isLoading ? (
          <ActivityIndicator
            accessibilityLabel="Đang tải lịch hẹn"
            color={colors.primary}
            style={styles.loader}
          />
        ) : (
          <>
            {isFormOpen && canEdit ? (
              <AppointmentForm
                colors={colors}
                draft={draft}
                dateTime={dateTime}
                dateTimeError={dateTimeError}
                isSaving={isSaving}
                onCancel={() => setFormOpen(false)}
                onChange={setDraft}
                onDateTimeChange={value => {
                  setDateTime(value);
                  setDateTimeError(null);
                }}
                onSave={save}
              />
            ) : null}
            {upcoming.length ? (
              <SectionTitle colors={colors} title="Sắp tới" />
            ) : null}
            {upcoming.map(item => (
              <AppointmentCard
                key={item.id}
                appointment={item}
                colors={colors}
                actionId={actionId}
                canEdit={canEdit}
                onAction={runAction}
              />
            ))}
            {history.length ? (
              <SectionTitle colors={colors} title="Lịch sử" />
            ) : null}
            {history.map(item => (
              <AppointmentCard
                key={item.id}
                appointment={item}
                colors={colors}
                actionId={actionId}
                canEdit={canEdit}
                onAction={runAction}
              />
            ))}
            {!upcoming.length && !history.length ? (
              <Empty colors={colors} />
            ) : null}
          </>
        )}
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

function AppointmentForm({
  colors,
  draft,
  dateTime,
  dateTimeError,
  isSaving,
  onCancel,
  onChange,
  onDateTimeChange,
  onSave,
}: {
  colors: MediCareColors;
  draft: AppointmentCreateRequest;
  dateTime: AppointmentDateTimeInput;
  dateTimeError: string | null;
  isSaving: boolean;
  onCancel: () => void;
  onChange: React.Dispatch<React.SetStateAction<AppointmentCreateRequest>>;
  onDateTimeChange: React.Dispatch<
    React.SetStateAction<AppointmentDateTimeInput>
  >;
  onSave: () => void;
}) {
  return (
    <View style={[styles.form, { backgroundColor: colors.surface }]}>
      <Text style={[styles.formTitle, { color: colors.text }]}>
        Thêm lịch hẹn
      </Text>
      <PickerShortcut
        colors={colors}
        label="Ngày hẹn *"
        mode="date"
        format="display-date"
        value={dateTime.date}
        minimumDate={new Date(new Date().setHours(0, 0, 0, 0))}
        onChange={date => onDateTimeChange(current => ({ ...current, date }))}
        onChangeText={value =>
          onDateTimeChange(current => ({
            ...current,
            date: maskDisplayDate(value, current.date),
          }))
        }
        placeholder="DD/MM/YYYY"
        keyboardType="numeric"
        maxLength={10}
      />
      <PickerShortcut
        colors={colors}
        label="Giờ hẹn *"
        mode="time"
        format="time"
        value={dateTime.time}
        onChange={time => onDateTimeChange(current => ({ ...current, time }))}
        onChangeText={value =>
          onDateTimeChange(current => ({
            ...current,
            time: maskAppointmentTime(value, current.time),
          }))
        }
        placeholder="HH:mm (24 giờ)"
        keyboardType="numeric"
        maxLength={5}
      />
      {dateTimeError ? (
        <Text
          accessibilityRole="alert"
          style={[styles.fieldError, { color: colors.error }]}
        >
          {dateTimeError}
        </Text>
      ) : null}
      <Field
        colors={colors}
        label="Cơ sở y tế"
        value={draft.hospitalName || ''}
        onChangeText={value =>
          onChange(current => ({ ...current, hospitalName: value }))
        }
      />
      <Field
        colors={colors}
        label="Bác sĩ"
        value={draft.doctorName || ''}
        onChangeText={value =>
          onChange(current => ({ ...current, doctorName: value }))
        }
      />
      <Field
        colors={colors}
        label="Địa chỉ"
        value={draft.address || ''}
        onChangeText={value =>
          onChange(current => ({ ...current, address: value }))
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
          accessibilityLabel="Hủy tạo lịch hẹn"
          accessibilityRole="button"
          onPress={onCancel}
          style={styles.cancelButton}
        >
          <Text style={[styles.cancelText, { color: colors.textSecondary }]}>
            Hủy
          </Text>
        </Pressable>
        <Pressable
          accessibilityLabel="Lưu lịch hẹn"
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

function AppointmentCard({
  appointment,
  colors,
  actionId,
  canEdit,
  onAction,
}: {
  appointment: Appointment;
  colors: MediCareColors;
  actionId: number | null;
  canEdit: boolean;
  onAction: (appointment: Appointment, action: 'cancel' | 'complete') => void;
}) {
  const active = appointment.status === 'SCHEDULED';
  return (
    <View
      style={[
        styles.card,
        { backgroundColor: colors.surface, borderColor: colors.outline },
      ]}
    >
      <View style={styles.cardHeader}>
        <IconTile domain="appointment" icon="calendar" />
        <Text style={[styles.cardTitle, { color: colors.text }]}>
          {appointment.hospitalName || 'Khám bệnh'}
        </Text>
      </View>
      <Text style={[styles.cardText, { color: colors.textSecondary }]}>
        {formatDate(appointment.appointmentDate)}
      </Text>
      {appointment.doctorName ? (
        <Text style={[styles.cardText, { color: colors.textSecondary }]}>
          BS. {appointment.doctorName}
        </Text>
      ) : null}
      <Text style={[styles.status, { color: colors.textSecondary }]}>
        {statusLabel(appointment.status)}
      </Text>
      {active && canEdit ? (
        <View style={styles.actions}>
          <Pressable
            accessibilityLabel={`Hủy lịch hẹn tại ${
              appointment.hospitalName || 'cơ sở y tế'
            }`}
            accessibilityRole="button"
            disabled={actionId !== null}
            onPress={() => onAction(appointment, 'cancel')}
            style={({ pressed }) => [
              styles.actionButton,
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.link, { color: colors.error }]}>Hủy</Text>
          </Pressable>
          <Pressable
            accessibilityLabel="Đánh dấu lịch hẹn đã khám"
            accessibilityRole="button"
            disabled={actionId !== null}
            onPress={() => onAction(appointment, 'complete')}
            style={({ pressed }) => [
              styles.actionButton,
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.link, { color: colors.primary }]}>
              Đã khám
            </Text>
          </Pressable>
        </View>
      ) : null}
    </View>
  );
}

function SectionTitle({
  colors,
  title,
}: {
  colors: MediCareColors;
  title: string;
}) {
  return (
    <Text style={[styles.sectionTitle, { color: colors.text }]}>{title}</Text>
  );
}
function Field({
  colors,
  label,
  value,
  onChangeText,
  multiline,
  placeholder,
  keyboardType,
  maxLength,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  multiline?: boolean;
  placeholder?: string;
  keyboardType?: 'numeric';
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
function Empty({ colors }: { colors: MediCareColors }) {
  return (
    <View style={[styles.empty, { backgroundColor: colors.surface }]}>
      <Text style={[styles.emptyTitle, { color: colors.text }]}>
        Chưa có lịch hẹn
      </Text>
      <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
        Thêm lịch khám để theo dõi lịch trình sức khỏe.
      </Text>
    </View>
  );
}
function emptyDraft(profileId?: number | null): AppointmentCreateRequest {
  return {
    healthProfileId: profileId || 0,
    appointmentDate: '',
    hospitalName: '',
    doctorName: '',
  };
}
function isFuture(value: string) {
  const time = Date.parse(value);
  return Number.isFinite(time) && time > Date.now();
}
function formatDate(value: string) {
  const time = Date.parse(value);
  return Number.isFinite(time) ? new Date(time).toLocaleString('vi-VN') : value;
}
function statusLabel(status: string) {
  return status === 'SCHEDULED'
    ? 'Đã lên lịch'
    : status === 'COMPLETED'
    ? 'Đã hoàn tất'
    : status === 'CANCELLED'
    ? 'Đã hủy'
    : status;
}
const styles = StyleSheet.create({
  screen: { flex: 1 },
  scroll: { flex: 1 },
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.md },
  header: { gap: spacing.xs },
  headerMain: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  backButton: { width: 48, height: 48, justifyContent: 'center' },
  backText: { fontSize: 36, lineHeight: 40 },
  headerBody: { flex: 1, minWidth: 0 },
  title: { ...typography.title, fontSize: 20, lineHeight: 27 },
  subtitle: { ...typography.bodySmall, marginLeft: 56 },
  addButton: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  addText: { fontSize: 28, lineHeight: 30 },
  loader: { marginVertical: spacing.xl },
  sectionTitle: typography.section,
  form: { borderRadius: radius.lg, padding: spacing.sm, gap: spacing.xs },
  formTitle: { ...typography.section, fontSize: 18, lineHeight: 24 },
  field: { gap: spacing.xs },
  fieldLabel: typography.label,
  fieldError: typography.bodySmall,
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
  cardHeader: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  cardTitle: { ...typography.section, flex: 1 },
  cardText: typography.body,
  status: typography.label,
  actions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.sm,
    marginTop: spacing.xs,
  },
  actionButton: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  link: typography.label,
  empty: { borderRadius: radius.md, padding: spacing.lg },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, marginTop: spacing.xs },
});
