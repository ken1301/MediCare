import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
} from 'react-native';
import {
  approveBooking,
  cancelBooking,
  createBooking,
  getDoctorBookings,
  getDoctors,
  getPatientBookings,
  rejectBooking,
  type Booking,
  type CreateBookingRequest,
  type DoctorSummary,
} from '../api/booking';
import type { AuthSession } from '../api/auth';
import { ApiError } from '../api/http';
import { CareContextBanner } from '../components/CareContextBanner';
import { RetryBanner } from '../components/RetryBanner';
import { DoctorProfileScreen } from './DoctorProfileScreen';
import {
  radius,
  spacing,
  typography,
  uiColors,
  type MediCareColors,
} from '../theme/tokens';

export function BookingScreen({
  colors,
  accessToken,
  profileId,
  profileName,
  familyName,
  familyId,
  canEdit,
  role,
  onBack,
  onOpenConsultation,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId?: number | null;
  profileName?: string;
  familyName?: string;
  familyId?: number | null;
  canEdit: boolean;
  role: AuthSession['user']['role'];
  onBack: () => void;
  onOpenConsultation: (booking: Booking) => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compact = width < 390 || fontScale >= 1.3;
  const isDoctor = role === 'DOCTOR';
  const canCreatePatientBooking =
    !isDoctor && canEdit && typeof profileId === 'number' && profileId > 0;
  const [doctors, setDoctors] = useState<DoctorSummary[]>([]);
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [isSaving, setSaving] = useState(false);
  const [isFormOpen, setFormOpen] = useState(false);
  const [selectedDoctorProfileId, setSelectedDoctorProfileId] = useState<
    number | null
  >(null);
  const [actionId, setActionId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [draft, setDraft] = useState<CreateBookingRequest>(() =>
    emptyDraft(profileId),
  );

  useEffect(() => {
    setFormOpen(false);
    setSelectedDoctorProfileId(null);
    setDraft(emptyDraft(profileId));
    setError(null);
  }, [canEdit, profileId]);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      if (isDoctor) {
        setBookings((await getDoctorBookings(accessToken)).content);
      } else {
        const [doctorPage, bookingPage] = await Promise.all([
          getDoctors(accessToken),
          getPatientBookings(accessToken),
        ]);
        setDoctors(doctorPage.content);
        setBookings(bookingPage.content);
      }
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải dữ liệu tư vấn.',
      );
    } finally {
      setLoading(false);
    }
  }, [accessToken, isDoctor]);

  useEffect(() => {
    load();
  }, [load]);

  async function save() {
    if (
      !canCreatePatientBooking ||
      !profileId ||
      draft.healthProfileId !== profileId
    ) {
      setFormOpen(false);
      setDraft(emptyDraft(profileId));
      setError('Hồ sơ này không có quyền gửi yêu cầu tư vấn.');
      return;
    }
    if (!draft.doctorId || !draft.healthProfileId || !draft.note.trim()) {
      setError('Vui lòng chọn bác sĩ, hồ sơ và nhập nội dung tư vấn.');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await createBooking(accessToken, {
        ...draft,
        healthProfileId: profileId,
        familyId: familyId ?? undefined,
        note: draft.note.trim(),
        preferredTimeNote: draft.preferredTimeNote?.trim() || undefined,
      });
      setFormOpen(false);
      setDraft(current =>
        current.healthProfileId === profileId ? emptyDraft(profileId) : current,
      );
      await load();
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể gửi yêu cầu tư vấn.',
      );
    } finally {
      setSaving(false);
    }
  }

  async function runAction(
    item: Booking,
    action: 'approve' | 'reject' | 'cancel',
  ) {
    if (actionId !== null) return;
    setActionId(item.id);
    setError(null);
    try {
      if (action === 'approve') await approveBooking(accessToken, item.id);
      else if (action === 'reject')
        await rejectBooking(accessToken, item.id, 'Từ chối từ ứng dụng');
      else await cancelBooking(accessToken, item.id);
      await load();
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể cập nhật yêu cầu tư vấn.',
      );
    } finally {
      setActionId(null);
    }
  }

  if (selectedDoctorProfileId !== null && canCreatePatientBooking) {
    return (
      <DoctorProfileScreen
        accessToken={accessToken}
        doctorId={selectedDoctorProfileId}
        colors={colors}
        onBack={() => setSelectedDoctorProfileId(null)}
        onSelect={() => {
          setDraft(current => ({
            ...current,
            doctorId: selectedDoctorProfileId,
          }));
          setSelectedDoctorProfileId(null);
        }}
      />
    );
  }

  return (
    <ScrollView
      contentContainerStyle={styles.content}
      style={{ backgroundColor: colors.background }}
    >
      <View style={styles.header}>
        <Pressable
          accessibilityLabel="Quay lại"
          accessibilityRole="button"
          onPress={onBack}
          style={styles.backButton}
        >
          <Text style={[styles.backText, { color: colors.text }]}>‹</Text>
        </Pressable>
        <View style={styles.headerBody}>
          <Text style={[styles.title, { color: colors.text }]}>
            {isDoctor ? 'Yêu cầu tư vấn' : 'Tư vấn bác sĩ'}
          </Text>
          {!compact ? (
            <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
              {isDoctor ? 'Quản lý yêu cầu khám' : 'Kết nối với bác sĩ'}
            </Text>
          ) : null}
        </View>
        {canCreatePatientBooking ? (
          <Pressable
            accessibilityLabel="Tạo yêu cầu tư vấn"
            accessibilityRole="button"
            onPress={() => {
              if (!canCreatePatientBooking) return;
              setFormOpen(true);
              setError(null);
            }}
            style={[styles.addButton, { backgroundColor: colors.primary }]}
          >
            <Text style={[styles.addText, { color: colors.onPrimary }]}>+</Text>
          </Pressable>
        ) : null}
      </View>
      {!isDoctor ? (
        <CareContextBanner
          colors={colors}
          familyName={familyName}
          profileName={profileName}
          canEdit={canEdit}
        />
      ) : null}
      {!isDoctor && profileId && !canEdit ? (
        <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
          Hồ sơ này chỉ có quyền xem; không thể gửi yêu cầu tư vấn.
        </Text>
      ) : null}
      {error ? (
        <RetryBanner colors={colors} message={error} onRetry={load} />
      ) : null}
      {!profileId && !isDoctor ? (
        <Empty
          colors={colors}
          text="Hoàn tất hồ sơ y tế trước khi gửi yêu cầu tư vấn."
        />
      ) : isLoading ? (
        <ActivityIndicator
          accessibilityLabel="Đang tải yêu cầu tư vấn"
          color={colors.primary}
          style={styles.loader}
        />
      ) : (
        <>
          {isFormOpen && canCreatePatientBooking ? (
            <BookingForm
              colors={colors}
              doctors={doctors}
              draft={draft}
              isSaving={isSaving}
              onCancel={() => setFormOpen(false)}
              onChange={setDraft}
              onOpenDoctorProfile={setSelectedDoctorProfileId}
              onSave={save}
            />
          ) : null}
          {bookings.map(item => (
            <BookingCard
              key={item.id}
              booking={item}
              colors={colors}
              isDoctor={isDoctor}
              actionId={actionId}
              onAction={runAction}
              onOpenConsultation={onOpenConsultation}
            />
          ))}
          {bookings.length === 0 ? (
            <Empty
              colors={colors}
              text={
                isDoctor
                  ? 'Chưa có yêu cầu tư vấn.'
                  : 'Chưa có yêu cầu tư vấn nào.'
              }
            />
          ) : null}
        </>
      )}
    </ScrollView>
  );
}

function BookingForm({
  colors,
  doctors,
  draft,
  isSaving,
  onCancel,
  onChange,
  onOpenDoctorProfile,
  onSave,
}: {
  colors: MediCareColors;
  doctors: DoctorSummary[];
  draft: CreateBookingRequest;
  isSaving: boolean;
  onCancel: () => void;
  onChange: React.Dispatch<React.SetStateAction<CreateBookingRequest>>;
  onOpenDoctorProfile: (id: number) => void;
  onSave: () => void;
}) {
  return (
    <View style={[styles.form, { backgroundColor: colors.surface }]}>
      <Text style={[styles.formTitle, { color: colors.text }]}>
        Yêu cầu tư vấn
      </Text>
      <Text style={[styles.fieldLabel, { color: colors.textSecondary }]}>
        Chọn bác sĩ
      </Text>
      <ScrollView
        horizontal
        showsHorizontalScrollIndicator={false}
        contentContainerStyle={styles.doctorRow}
      >
        {doctors.map(doctor => (
          <View key={doctor.id} style={styles.doctorOption}>
            <Pressable
              accessibilityLabel={`Chọn bác sĩ ${doctor.fullName}`}
              accessibilityRole="radio"
              accessibilityState={{ selected: draft.doctorId === doctor.id }}
              onPress={() =>
                onChange(current => ({ ...current, doctorId: doctor.id }))
              }
              style={[
                styles.doctorChip,
                {
                  backgroundColor:
                    draft.doctorId === doctor.id
                      ? colors.primary
                      : colors.surfaceLow,
                },
              ]}
            >
              <Text
                style={[
                  styles.doctorName,
                  {
                    color:
                      draft.doctorId === doctor.id
                        ? colors.onPrimary
                        : colors.text,
                  },
                ]}
              >
                {doctor.fullName}
              </Text>
              <Text
                style={[
                  styles.doctorMeta,
                  {
                    color:
                      draft.doctorId === doctor.id
                        ? colors.primarySoft
                        : colors.textSecondary,
                  },
                ]}
              >
                {doctor.specialty || doctor.hospitalName || 'Bác sĩ'}
              </Text>
            </Pressable>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={`Xem hồ sơ bác sĩ ${doctor.fullName}`}
              onPress={() => onOpenDoctorProfile(doctor.id)}
              style={styles.profileLink}
            >
              <Text style={[styles.doctorMeta, { color: colors.primary }]}>
                Xem hồ sơ
              </Text>
            </Pressable>
          </View>
        ))}
      </ScrollView>
      <Field
        colors={colors}
        label="Nội dung cần tư vấn *"
        multiline
        value={draft.note}
        onChangeText={value =>
          onChange(current => ({ ...current, note: value }))
        }
      />
      <Field
        colors={colors}
        label="Thời gian mong muốn"
        value={draft.preferredTimeNote || ''}
        onChangeText={value =>
          onChange(current => ({ ...current, preferredTimeNote: value }))
        }
      />
      <View style={styles.formActions}>
        <Pressable
          accessibilityLabel="Hủy yêu cầu tư vấn mới"
          accessibilityRole="button"
          onPress={onCancel}
        >
          <Text style={[styles.cancelText, { color: colors.textSecondary }]}>
            Hủy
          </Text>
        </Pressable>
        <Pressable
          accessibilityLabel="Gửi yêu cầu tư vấn"
          accessibilityRole="button"
          disabled={isSaving}
          onPress={onSave}
          style={[
            styles.saveButton,
            { backgroundColor: colors.primary },
            isSaving && styles.disabled,
          ]}
        >
          {isSaving ? (
            <ActivityIndicator color={colors.onPrimary} />
          ) : (
            <Text style={[styles.saveText, { color: colors.onPrimary }]}>
              Gửi yêu cầu
            </Text>
          )}
        </Pressable>
      </View>
    </View>
  );
}

function BookingCard({
  booking,
  colors,
  isDoctor,
  actionId,
  onAction,
  onOpenConsultation,
}: {
  booking: Booking;
  colors: MediCareColors;
  isDoctor: boolean;
  actionId: number | null;
  onAction: (booking: Booking, action: 'approve' | 'reject' | 'cancel') => void;
  onOpenConsultation: (booking: Booking) => void;
}) {
  const pending = booking.status === 'PENDING';
  const canOpen = booking.status === 'APPROVED' || booking.status === 'ACTIVE';
  const canViewHistory =
    !isDoctor &&
    booking.requestType === 'ONLINE_CHAT' &&
    ['RESTRICTED', 'COMPLETED', 'CANCELLED'].includes(booking.status);
  const timeLabel = bookingTimeLabel(booking);
  return (
    <View style={[styles.card, { backgroundColor: colors.surface }]}>
      <Text style={[styles.cardTitle, { color: colors.text }]}>
        {isDoctor
          ? booking.patientFullName
          : booking.doctorFullName || 'Bác sĩ MediCare'}
      </Text>
      <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
        {isDoctor
          ? booking.requestType === 'ONLINE_CHAT'
            ? 'Tư vấn trực tuyến'
            : 'Khám tại cơ sở'
          : booking.doctorSpecialty ||
            booking.doctorHospitalName ||
            (booking.requestType === 'ONLINE_CHAT'
              ? 'Tư vấn trực tuyến'
              : 'Khám tại cơ sở')}
      </Text>
      {booking.healthProfileName ? (
        <Text style={[styles.profileContext, { color: colors.primaryStrong }]}>
          Hồ sơ · {booking.healthProfileName}
        </Text>
      ) : null}
      {booking.familyName ? (
        <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
          Gia đình · {booking.familyName}
        </Text>
      ) : null}
      {timeLabel ? (
        <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
          {timeLabel}
        </Text>
      ) : null}
      <Text style={[styles.cardNote, { color: colors.text }]}>
        {booking.note}
      </Text>
      <Text
        style={[styles.status, { color: statusColor(colors, booking.status) }]}
      >
        {statusLabel(booking.status)}
      </Text>
      {pending || canOpen || canViewHistory ? (
        <View style={styles.actions}>
          {pending && isDoctor ? (
            <>
              <Pressable
                accessibilityLabel="Từ chối yêu cầu tư vấn"
                accessibilityRole="button"
                disabled={actionId !== null}
                onPress={() => onAction(booking, 'reject')}
                style={styles.actionButton}
              >
                <Text style={[styles.link, { color: colors.error }]}>
                  Từ chối
                </Text>
              </Pressable>
              <Pressable
                accessibilityLabel="Chấp nhận yêu cầu tư vấn"
                accessibilityRole="button"
                disabled={actionId !== null}
                onPress={() => onAction(booking, 'approve')}
                style={styles.actionButton}
              >
                <Text style={[styles.link, { color: colors.primary }]}>
                  Chấp nhận
                </Text>
              </Pressable>
            </>
          ) : pending ? (
            <Pressable
              accessibilityLabel="Hủy yêu cầu tư vấn"
              accessibilityRole="button"
              disabled={actionId !== null}
              onPress={() => onAction(booking, 'cancel')}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.error }]}>
                Hủy yêu cầu
              </Text>
            </Pressable>
          ) : (
            <Pressable
              accessibilityLabel={
                canOpen ? 'Mở phòng tư vấn' : 'Xem lịch sử tư vấn'
              }
              accessibilityRole="button"
              onPress={() => onOpenConsultation(booking)}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                {canOpen ? 'Mở phòng tư vấn' : 'Xem lịch sử tư vấn'}
              </Text>
            </Pressable>
          )}
        </View>
      ) : null}
    </View>
  );
}

function Field({
  colors,
  label,
  value,
  onChangeText,
  multiline,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  multiline?: boolean;
}) {
  return (
    <View style={styles.field}>
      <Text style={[styles.fieldLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={label}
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
function Empty({ colors, text }: { colors: MediCareColors; text: string }) {
  return (
    <View style={[styles.empty, { backgroundColor: colors.surface }]}>
      <Text style={[styles.emptyTitle, { color: colors.text }]}>
        Chưa có dữ liệu
      </Text>
      <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
        {text}
      </Text>
    </View>
  );
}
function emptyDraft(profileId?: number | null): CreateBookingRequest {
  return {
    doctorId: 0,
    healthProfileId: profileId || 0,
    requestType: 'ONLINE_CHAT',
    note: '',
  };
}
function statusLabel(status: string) {
  return status === 'PENDING'
    ? 'Đang chờ'
    : status === 'APPROVED'
    ? 'Đã chấp nhận'
    : status === 'REJECTED'
    ? 'Đã từ chối'
    : status === 'CANCELLED'
    ? 'Đã hủy'
    : status === 'COMPLETED'
    ? 'Đã hoàn tất'
    : status === 'ACTIVE'
    ? 'Đang tư vấn'
    : status === 'RESTRICTED'
    ? 'Đã hạn chế'
    : 'Trạng thái chưa xác định';
}
function bookingTimeLabel(booking: Booking) {
  if (booking.preferredTimeNote?.trim() && !booking.scheduledAt) {
    return `Giờ mong muốn · ${booking.preferredTimeNote.trim()}`;
  }
  const value = booking.scheduledAt || booking.createdAt;
  if (value) {
    const parsed = new Date(value);
    const display = Number.isNaN(parsed.getTime())
      ? value
      : `${parsed.toLocaleDateString('vi-VN')} · ${parsed.toLocaleTimeString(
          'vi-VN',
          { hour: '2-digit', minute: '2-digit' },
        )}`;
    return `${booking.scheduledAt ? 'Hẹn' : 'Gửi lúc'} · ${display}`;
  }
  return null;
}
function statusColor(colors: MediCareColors, status: string) {
  return status === 'REJECTED' || status === 'CANCELLED'
    ? colors.error
    : status === 'COMPLETED'
    ? colors.textSecondary
    : colors.primary;
}

const styles = StyleSheet.create({
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.md },
  header: {
    minHeight: 56,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  backButton: { width: 44, height: 44, justifyContent: 'center' },
  backText: { fontSize: 36, lineHeight: 40 },
  headerBody: { flex: 1 },
  title: typography.headline,
  subtitle: typography.bodySmall,
  addButton: {
    width: 46,
    height: 46,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  addText: { fontSize: 28, lineHeight: 30 },
  loader: { marginVertical: spacing.xl },
  form: { borderRadius: radius.lg, padding: spacing.md, gap: spacing.sm },
  formTitle: typography.title,
  doctorRow: { gap: spacing.sm },
  doctorOption: { gap: spacing.xs },
  doctorChip: { borderRadius: radius.md, padding: spacing.sm, minWidth: 150 },
  profileLink: {
    minHeight: 44,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  doctorName: typography.label,
  doctorMeta: { ...typography.bodySmall, marginTop: 2 },
  field: { gap: spacing.xs },
  fieldLabel: typography.label,
  input: {
    minHeight: 48,
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.sm,
    fontSize: 15,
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
  cancelText: typography.label,
  saveButton: {
    minHeight: 44,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  saveText: typography.label,
  disabled: { opacity: 0.65 },
  card: {
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.xs,
    shadowColor: uiColors.shadow,
    shadowOpacity: 0.06,
    shadowRadius: 4,
    shadowOffset: { width: 0, height: 2 },
    elevation: 2,
  },
  cardTitle: typography.title,
  cardMeta: typography.bodySmall,
  profileContext: typography.label,
  cardNote: { ...typography.body, marginTop: spacing.xs },
  status: { ...typography.bodySmall, marginTop: spacing.xs },
  actions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'flex-end',
    gap: spacing.xs,
    marginTop: spacing.sm,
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
