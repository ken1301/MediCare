import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Keyboard,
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
  assignAppointmentMember,
  getAppointments,
  updateAppointment,
  updateAppointmentResultNotes,
  type Appointment,
  type AppointmentCreateRequest,
  type AppointmentUpdateRequest,
} from '../api/appointment';
import { getFamilyDetail, type FamilyMember } from '../api/family';
import { ApiError } from '../api/http';
import { RetryBanner } from '../components/RetryBanner';
import { PickerShortcut } from '../components/PickerShortcut';
import { CareContextBanner } from '../components/CareContextBanner';
import {
  cardSurface,
  domainColors,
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
import { formatDisplayDate, maskDisplayDate } from './localCalendarDate';

export function AppointmentScreen({
  colors,
  accessToken,
  profileId,
  familyId,
  profileName,
  familyName,
  canEdit = true,
  onOpenBooking,
  onBack,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId?: number | null;
  familyId?: number | null;
  profileName?: string;
  familyName?: string;
  canEdit?: boolean;
  onOpenBooking?: (id: number) => void;
  onBack: () => void;
}) {
  const [appointments, setAppointments] = useState<Appointment[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [isSaving, setSaving] = useState(false);
  const [isFormOpen, setFormOpen] = useState(false);
  const [actionId, setActionId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [editingAppointment, setEditingAppointment] =
    useState<Appointment | null>(null);
  const [familyProfiles, setFamilyProfiles] = useState<FamilyMember[]>([]);
  const [hasMore, setHasMore] = useState(false);
  const [isLoadingMore, setLoadingMore] = useState(false);
  const pageRef = useRef(0);
  const loadGeneration = useRef(0);
  const context = useRef({ accessToken, profileId, familyId, canEdit });
  context.current = { accessToken, profileId, familyId, canEdit };
  const [draft, setDraft] = useState<AppointmentCreateRequest>(() =>
    emptyDraft(profileId),
  );
  const [dateTime, setDateTime] = useState<AppointmentDateTimeInput>(
    defaultAppointmentDateTime,
  );
  const [dateTimeError, setDateTimeError] = useState<string | null>(null);
  const [keyboardVisible, setKeyboardVisible] = useState(false);

  useEffect(() => {
    const showSubscription = Keyboard.addListener('keyboardDidShow', () =>
      setKeyboardVisible(true),
    );
    const hideSubscription = Keyboard.addListener('keyboardDidHide', () =>
      setKeyboardVisible(false),
    );
    return () => {
      showSubscription.remove();
      hideSubscription.remove();
    };
  }, []);

  const load = useCallback(async () => {
    const generation = ++loadGeneration.current;
    if (!profileId) {
      setAppointments([]);
      setFamilyProfiles([]);
      setError(null);
      setLoading(false);
      return;
    }
    setLoading(true);
    setError(null);
    const familyRequest =
      familyId && canEdit
        ? getFamilyDetail(accessToken, familyId)
        : Promise.resolve(null);
    const [appointmentsResult, familyResult] = await Promise.allSettled([
      getAppointments(accessToken, profileId, familyId),
      familyRequest,
    ]);
    if (loadGeneration.current !== generation) return;

    const errors: string[] = [];
    if (appointmentsResult.status === 'fulfilled') {
      pageRef.current = 0;
      setHasMore(appointmentsResult.value.last === false);
      setAppointments(
        appointmentsResult.value.content.filter(
          item => item.healthProfileId === profileId,
        ),
      );
    } else {
      setHasMore(false);
      setAppointments([]);
      errors.push(
        appointmentsResult.reason instanceof ApiError
          ? appointmentsResult.reason.message
          : 'Không thể tải lịch hẹn.',
      );
    }
    if (familyResult.status === 'fulfilled') {
      setFamilyProfiles(
        (familyResult.value?.members || []).filter(
          member => member.profileId != null && member.isEditable === true,
        ),
      );
    } else {
      setFamilyProfiles([]);
      errors.push(
        familyResult.reason instanceof ApiError
          ? familyResult.reason.message
          : 'Không thể tải hồ sơ thành viên gia đình.',
      );
    }
    setError(errors.length ? errors.join(' ') : null);
    setLoading(false);
  }, [accessToken, profileId, familyId, canEdit]);

  async function loadMore() {
    if (!profileId || !hasMore || isLoadingMore) return;
    const requestContext = { accessToken, profileId, familyId, canEdit };
    const generation = loadGeneration.current;
    const nextPage = pageRef.current + 1;
    setLoadingMore(true);
    try {
      const result = await getAppointments(
        accessToken,
        profileId,
        familyId,
        nextPage,
      );
      if (
        generation !== loadGeneration.current ||
        !isCurrentContext(requestContext)
      )
        return;
      pageRef.current = nextPage;
      setHasMore(result.last === false);
      setAppointments(current => [
        ...current,
        ...result.content.filter(
          item =>
            item.healthProfileId === profileId &&
            !current.some(existing => existing.id === item.id),
        ),
      ]);
    } catch (requestError) {
      if (isCurrentContext(requestContext))
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : 'Không thể tải thêm lịch hẹn.',
        );
    } finally {
      if (isCurrentContext(requestContext)) setLoadingMore(false);
    }
  }

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    setActionId(null);
    setSaving(false);
    setFormOpen(false);
    setEditingAppointment(null);
  }, [accessToken, profileId, familyId, canEdit]);

  function isCurrentContext(requestContext: typeof context.current) {
    return (
      context.current.accessToken === requestContext.accessToken &&
      context.current.profileId === requestContext.profileId &&
      context.current.familyId === requestContext.familyId &&
      context.current.canEdit === requestContext.canEdit
    );
  }

  async function save() {
    if (!canEdit || isSaving) return;
    const requestContext = { accessToken, profileId, familyId, canEdit };
    if (!isCurrentContext(requestContext)) return;
    const previousDateTime = editingAppointment
      ? toAppointmentDateTime(editingAppointment.appointmentDate)
      : null;
    const isDateChanged =
      !previousDateTime ||
      previousDateTime.date !== dateTime.date ||
      previousDateTime.time !== dateTime.time;
    const appointmentDate =
      editingAppointment && !isDateChanged
        ? editingAppointment.appointmentDate
        : parseAppointmentDateTime(dateTime);
    if (!profileId || !appointmentDate) {
      setDateTimeError('Nhập ngày DD/MM/YYYY và giờ HH:mm trong tương lai.');
      return;
    }
    setSaving(true);
    setError(null);
    setDateTimeError(null);
    try {
      const values = {
        hospitalName: draft.hospitalName?.trim() || '',
        doctorName: draft.doctorName?.trim() || '',
        address: draft.address?.trim() || '',
        notes: draft.notes?.trim() || '',
      };
      if (editingAppointment) {
        const update: AppointmentUpdateRequest = {
          ...values,
          ...(isDateChanged ? { appointmentDate } : {}),
        };
        await updateAppointment(
          accessToken,
          editingAppointment.id,
          update,
          familyId,
        );
      } else {
        await createAppointment(
          accessToken,
          { ...values, appointmentDate, healthProfileId: profileId },
          familyId,
        );
      }
      if (!isCurrentContext(requestContext)) return;
      setFormOpen(false);
      setEditingAppointment(null);
      setDraft(emptyDraft(profileId));
      setDateTime(defaultAppointmentDateTime());
      await load();
    } catch (requestError) {
      if (!isCurrentContext(requestContext)) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : editingAppointment
          ? 'Không thể cập nhật lịch hẹn.'
          : 'Không thể tạo lịch hẹn.',
      );
    } finally {
      if (isCurrentContext(requestContext)) setSaving(false);
    }
  }

  async function runAction(
    appointment: Appointment,
    action: 'cancel' | 'complete',
  ) {
    if (!canEdit || isSaving || actionId !== null) return;
    const requestContext = { accessToken, profileId, familyId, canEdit };
    if (!isCurrentContext(requestContext)) return;
    setActionId(appointment.id);
    setError(null);
    try {
      if (action === 'cancel')
        await cancelAppointment(accessToken, appointment.id, familyId);
      else await completeAppointment(accessToken, appointment.id, familyId);
      if (!isCurrentContext(requestContext)) return;
      await load();
    } catch (requestError) {
      if (!isCurrentContext(requestContext)) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể cập nhật lịch hẹn.',
      );
    } finally {
      if (isCurrentContext(requestContext)) setActionId(null);
    }
  }

  function handleAction(
    appointment: Appointment,
    action: 'cancel' | 'complete',
  ) {
    if (action !== 'cancel') {
      runAction(appointment, action);
      return;
    }
    if (!canEdit || isSaving || actionId !== null) return;
    Alert.alert(
      'Hủy lịch hẹn?',
      `Hủy lịch hẹn tại ${appointment.hospitalName || 'cơ sở y tế'}?`,
      [
        { text: 'Giữ lịch', style: 'cancel' },
        {
          text: 'Hủy lịch',
          style: 'destructive',
          onPress: () => runAction(appointment, 'cancel'),
        },
      ],
    );
  }

  function openEdit(appointment: Appointment) {
    if (
      !canEdit ||
      isSaving ||
      actionId !== null ||
      appointment.status !== 'SCHEDULED'
    ) {
      return;
    }
    setEditingAppointment(appointment);
    setDraft({
      healthProfileId: appointment.healthProfileId,
      appointmentDate: appointment.appointmentDate,
      hospitalName: appointment.hospitalName || '',
      doctorName: appointment.doctorName || '',
      address: appointment.address || '',
      notes: appointment.notes || '',
    });
    setDateTime(toAppointmentDateTime(appointment.appointmentDate));
    setDateTimeError(null);
    setFormOpen(true);
    setError(null);
  }

  async function assignProfile(
    appointment: Appointment,
    healthProfileId: number,
  ) {
    if (
      !canEdit ||
      isSaving ||
      !familyId ||
      appointment.status !== 'SCHEDULED' ||
      actionId !== null ||
      !familyProfiles.some(
        member =>
          member.profileId === healthProfileId && member.isEditable === true,
      )
    ) {
      return;
    }
    const requestContext = { accessToken, profileId, familyId, canEdit };
    if (!isCurrentContext(requestContext)) return;
    setActionId(appointment.id);
    setError(null);
    try {
      await assignAppointmentMember(
        accessToken,
        appointment.id,
        healthProfileId,
        familyId,
      );
      if (!isCurrentContext(requestContext)) return;
      await load();
    } catch (requestError) {
      if (!isCurrentContext(requestContext)) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể chuyển lịch hẹn sang hồ sơ đã chọn.',
      );
    } finally {
      if (isCurrentContext(requestContext)) setActionId(null);
    }
  }

  async function saveResultNotes(
    appointment: Appointment,
    resultNotes: string,
  ) {
    if (!canEdit || isSaving || actionId !== null || !resultNotes.trim())
      return;
    const requestContext = { accessToken, profileId, familyId, canEdit };
    setActionId(appointment.id);
    setError(null);
    try {
      await updateAppointmentResultNotes(
        accessToken,
        appointment.id,
        resultNotes.trim(),
        familyId,
      );
      if (isCurrentContext(requestContext)) await load();
    } catch (requestError) {
      if (isCurrentContext(requestContext))
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : 'Không thể lưu kết quả khám.',
        );
    } finally {
      if (isCurrentContext(requestContext)) setActionId(null);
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
                  setEditingAppointment(null);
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
                keyboardVisible={keyboardVisible}
                isEditing={Boolean(editingAppointment)}
                isSaving={isSaving}
                onCancel={() => {
                  setFormOpen(false);
                  setEditingAppointment(null);
                }}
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
                isSaving={isSaving}
                canEdit={canEdit}
                onAction={handleAction}
                onOpenBooking={onOpenBooking}
                onEdit={openEdit}
                familyProfiles={familyProfiles}
                onAssignProfile={assignProfile}
                onSaveResultNotes={saveResultNotes}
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
                isSaving={isSaving}
                canEdit={canEdit}
                onAction={handleAction}
                onOpenBooking={onOpenBooking}
                onEdit={openEdit}
                familyProfiles={familyProfiles}
                onAssignProfile={assignProfile}
                onSaveResultNotes={saveResultNotes}
              />
            ))}
            {!upcoming.length && !history.length ? (
              <Empty colors={colors} />
            ) : null}
            {hasMore ? (
              <Pressable
                accessibilityLabel="Tải thêm lịch hẹn"
                accessibilityRole="button"
                disabled={isLoadingMore}
                onPress={loadMore}
                style={styles.loadMoreButton}
              >
                <Text style={[styles.link, { color: colors.primary }]}>
                  {isLoadingMore ? 'Đang tải…' : 'Tải thêm lịch hẹn'}
                </Text>
              </Pressable>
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
  keyboardVisible,
  isEditing,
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
  keyboardVisible: boolean;
  isEditing: boolean;
  isSaving: boolean;
  onCancel: () => void;
  onChange: React.Dispatch<React.SetStateAction<AppointmentCreateRequest>>;
  onDateTimeChange: React.Dispatch<
    React.SetStateAction<AppointmentDateTimeInput>
  >;
  onSave: () => void;
}) {
  return (
    <View style={[styles.form, cardSurface(colors)]}>
      <Text style={[styles.formTitle, { color: colors.text }]}>
        {isEditing ? 'Chỉnh sửa lịch hẹn' : 'Thêm lịch hẹn'}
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
        disabled={isSaving}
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
        disabled={isSaving}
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
        maxLength={200}
        disabled={isSaving}
        onChangeText={value =>
          onChange(current => ({ ...current, hospitalName: value }))
        }
      />
      <Field
        colors={colors}
        label="Bác sĩ"
        value={draft.doctorName || ''}
        maxLength={200}
        disabled={isSaving}
        onChangeText={value =>
          onChange(current => ({ ...current, doctorName: value }))
        }
      />
      <Field
        colors={colors}
        label="Địa chỉ"
        value={draft.address || ''}
        maxLength={500}
        disabled={isSaving}
        onChangeText={value =>
          onChange(current => ({ ...current, address: value }))
        }
      />
      <Field
        colors={colors}
        label="Ghi chú"
        keyboardVisible={keyboardVisible}
        multiline
        value={draft.notes || ''}
        maxLength={2000}
        disabled={isSaving}
        onChangeText={value =>
          onChange(current => ({ ...current, notes: value }))
        }
      />
      <View style={styles.formActions}>
        <Pressable
          accessibilityLabel={
            isEditing ? 'Hủy chỉnh sửa lịch hẹn' : 'Hủy tạo lịch hẹn'
          }
          accessibilityRole="button"
          disabled={isSaving}
          onPress={onCancel}
          style={[styles.cancelButton, isSaving && styles.disabled]}
        >
          <Text style={[styles.cancelText, { color: colors.textSecondary }]}>
            Hủy
          </Text>
        </Pressable>
        <Pressable
          accessibilityLabel={
            isEditing ? 'Lưu thay đổi lịch hẹn' : 'Lưu lịch hẹn'
          }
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
  isSaving,
  canEdit,
  onOpenBooking,
  onAction,
  onEdit,
  familyProfiles,
  onAssignProfile,
  onSaveResultNotes,
}: {
  appointment: Appointment;
  colors: MediCareColors;
  actionId: number | null;
  isSaving: boolean;
  canEdit: boolean;
  onOpenBooking?: (id: number) => void;
  onAction: (appointment: Appointment, action: 'cancel' | 'complete') => void;
  onEdit: (appointment: Appointment) => void;
  familyProfiles: FamilyMember[];
  onAssignProfile: (appointment: Appointment, profileId: number) => void;
  onSaveResultNotes: (appointment: Appointment, notes: string) => void;
}) {
  const active = appointment.status === 'SCHEDULED';
  const isActionPending = isSaving || actionId !== null;
  const [isProfilePickerOpen, setProfilePickerOpen] = useState(false);
  const [isNotesOpen, setNotesOpen] = useState(false);
  const [resultDraft, setResultDraft] = useState(appointment.resultNotes || '');
  useEffect(
    () => setResultDraft(appointment.resultNotes || ''),
    [appointment.resultNotes],
  );
  const [selectedProfileId, setSelectedProfileId] = useState(
    appointment.healthProfileId,
  );
  useEffect(() => {
    setSelectedProfileId(appointment.healthProfileId);
  }, [appointment.healthProfileId]);
  const hasAssignableProfile = familyProfiles.some(
    member =>
      member.profileId != null &&
      member.profileId !== appointment.healthProfileId,
  );
  return (
    <View
      style={[
        styles.card,
        { backgroundColor: colors.surface, borderColor: colors.border },
      ]}
    >
      <View style={styles.cardTop}>
        <Text
          style={[styles.cardDate, { color: domainColors.appointment.primary }]}
        >
          {formatDate(appointment.appointmentDate)}
        </Text>
        <Text
          style={[
            styles.status,
            {
              color: active
                ? domainColors.appointment.primary
                : appointment.status === 'COMPLETED'
                ? colors.success
                : colors.textSecondary,
              backgroundColor: colors.surfaceLow,
            },
          ]}
        >
          {statusLabel(appointment.status)}
        </Text>
      </View>
      <View style={styles.cardHeader}>
        <IconTile domain="appointment" icon="calendar" />
        <Text style={[styles.cardTitle, { color: colors.text }]}>
          {appointment.hospitalName || 'Khám bệnh'}
        </Text>
      </View>
      {appointment.doctorName ? (
        <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
          Bác sĩ · {appointment.doctorName}
        </Text>
      ) : null}
      {appointment.notes ? (
        <View style={[styles.cardNote, { backgroundColor: colors.surfaceLow }]}>
          <Text style={[styles.noteLabel, { color: colors.textMuted }]}>
            GHI CHÚ
          </Text>
          <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
            {appointment.notes}
          </Text>
        </View>
      ) : null}
      {appointment.resultNotes ? (
        <View
          style={[
            styles.cardNote,
            styles.resultNote,
            {
              backgroundColor: colors.surfaceLow,
              borderLeftColor: colors.success,
            },
          ]}
        >
          <Text style={[styles.noteLabel, { color: colors.success }]}>
            KẾT QUẢ KHÁM
          </Text>
          <Text style={[styles.cardMeta, { color: colors.text }]}>
            {appointment.resultNotes}
          </Text>
        </View>
      ) : null}
      {appointment.bookingId && active ? (
        <View>
          <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
            Lịch do bác sĩ xác nhận.
            {onOpenBooking && canEdit
              ? ' Mở Đặt khám để xem số thứ tự, đề xuất đổi giờ hoặc hủy lịch.'
              : ' Người đặt lịch có thể đề xuất đổi giờ trong mục Đặt khám.'}
          </Text>
          {onOpenBooking && canEdit ? (
            <Pressable
              accessibilityRole="button"
              onPress={() => onOpenBooking(appointment.bookingId!)}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                Quản lý trong Đặt khám
              </Text>
            </Pressable>
          ) : null}
        </View>
      ) : null}
      {!appointment.bookingId &&
      canEdit &&
      ((appointment.status === 'SCHEDULED' &&
        !isAfterToday(appointment.appointmentDate)) ||
        appointment.status === 'COMPLETED') ? (
        <View style={styles.notesSection}>
          <Pressable
            accessibilityLabel={`Ghi kết quả khám tại ${
              appointment.hospitalName || 'cơ sở y tế'
            }`}
            accessibilityRole="button"
            accessibilityState={{ expanded: isNotesOpen }}
            disabled={isActionPending}
            onPress={() => setNotesOpen(open => !open)}
            style={styles.notesToggle}
          >
            <Text style={[styles.link, { color: colors.primary }]}>
              {appointment.resultNotes
                ? 'Sửa kết quả khám'
                : 'Ghi kết quả khám'}
            </Text>
          </Pressable>
          {isNotesOpen ? (
            <View style={styles.notesEditor}>
              <TextInput
                accessibilityLabel="Nội dung kết quả khám"
                multiline
                maxLength={4000}
                placeholder="Nhập kết quả khám"
                placeholderTextColor={colors.textMuted}
                value={resultDraft}
                onChangeText={setResultDraft}
                style={[
                  styles.notesInput,
                  {
                    borderColor: colors.outline,
                    color: colors.text,
                    backgroundColor: colors.background,
                  },
                ]}
              />
              {active ? (
                <Text
                  style={[styles.cardText, { color: colors.textSecondary }]}
                >
                  Lưu kết quả sẽ hoàn tất lịch hẹn này.
                </Text>
              ) : null}
              <Pressable
                accessibilityLabel="Lưu kết quả khám"
                accessibilityRole="button"
                disabled={isActionPending || !resultDraft.trim()}
                onPress={() => onSaveResultNotes(appointment, resultDraft)}
                style={[
                  styles.notesSave,
                  { backgroundColor: colors.primary },
                  (isActionPending || !resultDraft.trim()) && styles.disabled,
                ]}
              >
                <Text style={[styles.saveText, { color: colors.onPrimary }]}>
                  Lưu kết quả
                </Text>
              </Pressable>
            </View>
          ) : null}
        </View>
      ) : null}
      {active && !appointment.bookingId && canEdit ? (
        <View style={styles.actions}>
          <Pressable
            accessibilityLabel={`Chỉnh sửa lịch hẹn tại ${
              appointment.hospitalName || 'cơ sở y tế'
            }`}
            accessibilityRole="button"
            disabled={isActionPending}
            onPress={() => onEdit(appointment)}
            style={({ pressed }) => [
              styles.actionButton,
              isActionPending && styles.disabled,
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.link, { color: colors.primary }]}>Sửa</Text>
          </Pressable>
          <Pressable
            accessibilityLabel={`Hủy lịch hẹn tại ${
              appointment.hospitalName || 'cơ sở y tế'
            }`}
            accessibilityRole="button"
            disabled={isActionPending}
            onPress={() => onAction(appointment, 'cancel')}
            style={({ pressed }) => [
              styles.actionButton,
              isActionPending && styles.disabled,
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.link, { color: colors.error }]}>Hủy</Text>
          </Pressable>
          {hasAssignableProfile ? (
            <Pressable
              accessibilityLabel={`Chuyển lịch hẹn ${
                appointment.hospitalName || ''
              } sang hồ sơ khác`}
              accessibilityRole="button"
              accessibilityState={{ expanded: isProfilePickerOpen }}
              disabled={isActionPending}
              onPress={() => setProfilePickerOpen(open => !open)}
              style={({ pressed }) => [
                styles.actionButton,
                isActionPending && styles.disabled,
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                Gán hồ sơ
              </Text>
            </Pressable>
          ) : null}
          {isAfterToday(appointment.appointmentDate) ? null : (
            <Pressable
              accessibilityLabel="Đánh dấu lịch hẹn đã khám"
              accessibilityRole="button"
              disabled={isActionPending}
              onPress={() => onAction(appointment, 'complete')}
              style={({ pressed }) => [
                styles.actionButton,
                isActionPending && styles.disabled,
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                Đã khám
              </Text>
            </Pressable>
          )}
        </View>
      ) : null}
      {active && !appointment.bookingId && canEdit && isProfilePickerOpen ? (
        <View style={[styles.profilePicker, { borderColor: colors.outline }]}>
          <Text style={[styles.cardText, { color: colors.textSecondary }]}>
            Chọn hồ sơ sức khỏe
          </Text>
          {familyProfiles.map(member => {
            const memberProfileId = member.profileId;
            if (memberProfileId == null) return null;
            return (
              <Pressable
                key={memberProfileId}
                accessibilityLabel={`Chọn hồ sơ ${member.fullName}`}
                accessibilityRole="radio"
                accessibilityState={{
                  selected: selectedProfileId === memberProfileId,
                }}
                disabled={isActionPending}
                onPress={() => setSelectedProfileId(memberProfileId)}
                style={({ pressed }) => [
                  styles.profileOption,
                  {
                    borderColor:
                      selectedProfileId === memberProfileId
                        ? colors.primary
                        : colors.outline,
                    backgroundColor:
                      selectedProfileId === memberProfileId
                        ? colors.primarySoft
                        : colors.surface,
                  },
                  isActionPending && styles.disabled,
                  pressed && styles.pressed,
                ]}
              >
                <Text style={[styles.cardText, { color: colors.text }]}>
                  {member.fullName}
                </Text>
              </Pressable>
            );
          })}
          <Pressable
            accessibilityLabel="Chuyển lịch hẹn sang hồ sơ đã chọn"
            accessibilityRole="button"
            disabled={
              isActionPending ||
              selectedProfileId === appointment.healthProfileId
            }
            onPress={() => onAssignProfile(appointment, selectedProfileId)}
            style={({ pressed }) => [
              styles.assignButton,
              { backgroundColor: colors.primary },
              (isActionPending ||
                selectedProfileId === appointment.healthProfileId) &&
                styles.disabled,
              pressed && styles.pressed,
            ]}
          >
            {actionId === appointment.id ? (
              <ActivityIndicator color={colors.onPrimary} />
            ) : (
              <Text style={[styles.saveText, { color: colors.onPrimary }]}>
                Chuyển lịch hẹn
              </Text>
            )}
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
  disabled,
  placeholder,
  keyboardType,
  maxLength,
  keyboardVisible = false,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  multiline?: boolean;
  disabled?: boolean;
  placeholder?: string;
  keyboardType?: 'numeric';
  maxLength?: number;
  keyboardVisible?: boolean;
}) {
  return (
    <View style={styles.field}>
      <View style={styles.fieldLabelRow}>
        <Text style={[styles.fieldLabel, { color: colors.textSecondary }]}>
          {label}
        </Text>
        {keyboardVisible ? (
          <Pressable
            accessibilityLabel="Ẩn bàn phím"
            accessibilityRole="button"
            onPress={Keyboard.dismiss}
            style={styles.keyboardDismissButton}
          >
            <Text
              style={[styles.keyboardDismissText, { color: colors.primary }]}
            >
              Ẩn bàn phím
            </Text>
          </Pressable>
        ) : null}
      </View>
      <TextInput
        accessibilityLabel={label}
        accessibilityState={{ disabled }}
        editable={!disabled}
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
          disabled && styles.disabled,
        ]}
        value={value}
      />
    </View>
  );
}
function Empty({ colors }: { colors: MediCareColors }) {
  return (
    <View style={[styles.empty, cardSurface(colors)]}>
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
function toAppointmentDateTime(value: string): AppointmentDateTimeInput {
  const date = new Date(value);
  if (!Number.isFinite(date.getTime())) return { date: '', time: '' };
  const pad = (part: number) => String(part).padStart(2, '0');
  return {
    date: `${pad(date.getDate())}/${pad(
      date.getMonth() + 1,
    )}/${date.getFullYear()}`,
    time: `${pad(date.getHours())}:${pad(date.getMinutes())}`,
  };
}
function isFuture(value: string) {
  const time = Date.parse(value);
  return Number.isFinite(time) && time > Date.now();
}
function formatDate(value: string) {
  const time = Date.parse(value);
  if (!Number.isFinite(time)) return value;
  const date = new Date(time);
  return `${formatDisplayDate(date)} · ${date.toLocaleTimeString('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
  })}`;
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
  fieldLabelRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  fieldLabel: typography.label,
  keyboardDismissButton: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
  },
  keyboardDismissText: typography.bodySmall,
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
    borderRadius: radius.sm,
    borderWidth: StyleSheet.hairlineWidth,
    padding: spacing.sm,
    gap: spacing.xs,
  },
  cardTop: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  cardDate: { ...typography.label, flexShrink: 1 },
  cardHeader: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  cardTitle: { ...typography.section, flex: 1 },
  cardText: typography.body,
  cardMeta: typography.bodySmall,
  cardNote: {
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    gap: spacing.xxs,
  },
  resultNote: { borderLeftWidth: 3 },
  noteLabel: typography.overline,
  status: {
    ...typography.overline,
    borderRadius: radius.pill,
    overflow: 'hidden',
    paddingHorizontal: spacing.xs,
    paddingVertical: spacing.xxs,
  },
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
  profilePicker: {
    borderTopWidth: StyleSheet.hairlineWidth,
    paddingTop: spacing.sm,
    gap: spacing.xs,
  },
  profileOption: {
    minHeight: 48,
    borderWidth: StyleSheet.hairlineWidth,
    borderRadius: radius.md,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  assignButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  loadMoreButton: {
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
    marginVertical: spacing.sm,
  },
  notesSection: { gap: spacing.xs },
  notesToggle: {
    minHeight: 48,
    justifyContent: 'center',
    alignSelf: 'flex-start',
  },
  notesEditor: { gap: spacing.sm },
  notesInput: {
    minHeight: 96,
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.sm,
    textAlignVertical: 'top',
  },
  notesSave: {
    minHeight: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    alignSelf: 'flex-start',
    paddingHorizontal: spacing.lg,
  },
  link: typography.label,
  empty: { borderRadius: radius.md, padding: spacing.lg },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, marginTop: spacing.xs },
});

/** Results belong to a visit that has happened, so hide the editor before its day. */
function isAfterToday(value: string) {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return false;
  const endOfToday = new Date();
  endOfToday.setHours(23, 59, 59, 999);
  return date.getTime() > endOfToday.getTime();
}
