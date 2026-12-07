import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Pressable,
  RefreshControl,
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
  completeBooking,
  confirmBookingSchedule,
  createBooking,
  getDoctorBookings,
  getDoctors,
  getPatientBookings,
  rejectBooking,
  restrictBooking,
  unrestrictBooking,
  type Booking,
  type CreateBookingRequest,
  type DoctorSummary,
} from '../api/booking';
import type { AuthSession } from '../api/auth';
import { ApiError } from '../api/http';
import { CareContextBanner } from '../components/CareContextBanner';
import { RetryBanner } from '../components/RetryBanner';
import { PickerShortcut } from '../components/PickerShortcut';
import {
  defaultAppointmentDateTime,
  formatAppointmentDateTime,
  maskAppointmentTime,
  parseAppointmentDateTime,
  type AppointmentDateTimeInput,
} from './appointmentDateTime';
import { maskDisplayDate } from './localCalendarDate';
import { DoctorProfileScreen } from './DoctorProfileScreen';
import {
  cardSurface,
  domainColors,
  getColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

// Static button fill for StyleSheet; the app ships one tested light palette.
const lightColors = getColors('light');

type BookingAction =
  | 'approve'
  | 'reject'
  | 'cancel'
  | 'confirm'
  | 'complete'
  | 'restrict'
  | 'unrestrict';
type BookingActionDraft = {
  bookingId: number;
  type: 'reject' | 'cancel' | 'confirm';
  reason: string;
  dateTime: AppointmentDateTimeInput;
  location: string;
  note: string;
};

export function BookingScreen({
  colors,
  accessToken,
  profileId,
  profileName,
  familyName,
  familyId,
  canEdit,
  role,
  startWithRequest = false,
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
  startWithRequest?: boolean;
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
  const [bookingsPage, setBookingsPage] = useState(0);
  const [moreBookings, setMoreBookings] = useState(false);
  const [doctorsPage, setDoctorsPage] = useState(0);
  const [moreDoctors, setMoreDoctors] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [isLoading, setLoading] = useState(true);
  const [isSaving, setSaving] = useState(false);
  const [isFormOpen, setFormOpen] = useState(
    startWithRequest && canCreatePatientBooking,
  );
  const [selectedDoctorProfileId, setSelectedDoctorProfileId] = useState<
    number | null
  >(null);
  const [actionId, setActionId] = useState<number | null>(null);
  const [actionDraft, setActionDraft] = useState<BookingActionDraft | null>(
    null,
  );
  const [error, setError] = useState<string | null>(null);
  const [created, setCreated] = useState(false);
  const scroll = useRef<React.ElementRef<typeof ScrollView>>(null);
  const [draft, setDraft] = useState<CreateBookingRequest>(() =>
    emptyDraft(profileId),
  );

  useEffect(() => {
    setFormOpen(startWithRequest && canCreatePatientBooking);
    setSelectedDoctorProfileId(null);
    setDraft(emptyDraft(profileId));
    setError(null);
    setCreated(false);
  }, [canCreatePatientBooking, profileId, startWithRequest]);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      if (isDoctor) {
        const result = await getDoctorBookings(accessToken);
        setBookings(result.content);
        setBookingsPage(0);
        setMoreBookings(result.last === false);
      } else {
        const [doctorPage, bookingPage] = await Promise.all([
          getDoctors(accessToken),
          getPatientBookings(accessToken),
        ]);
        setDoctors(doctorPage.content);
        setDoctorsPage(0);
        setMoreDoctors(doctorPage.last === false);
        setBookings(bookingPage.content);
        setBookingsPage(0);
        setMoreBookings(bookingPage.last === false);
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

  async function loadMoreBookings() {
    if (!moreBookings || loadingMore) return;
    setLoadingMore(true);
    try {
      const next = bookingsPage + 1;
      const result = isDoctor
        ? await getDoctorBookings(accessToken, next)
        : await getPatientBookings(accessToken, next);
      setBookings(current => [...current, ...result.content]);
      setBookingsPage(next);
      setMoreBookings(result.last === false);
    } catch (cause) {
      setError(
        cause instanceof ApiError
          ? cause.message
          : 'Không thể tải thêm yêu cầu tư vấn.',
      );
    } finally {
      setLoadingMore(false);
    }
  }

  async function loadMoreDoctors() {
    if (!moreDoctors || loadingMore) return;
    setLoadingMore(true);
    try {
      const next = doctorsPage + 1;
      const result = await getDoctors(accessToken, next);
      setDoctors(current => [...current, ...result.content]);
      setDoctorsPage(next);
      setMoreDoctors(result.last === false);
    } catch (cause) {
      setError(
        cause instanceof ApiError
          ? cause.message
          : 'Không thể tải thêm bác sĩ.',
      );
    } finally {
      setLoadingMore(false);
    }
  }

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
      setCreated(true);
      scroll.current?.scrollTo({ y: 0, animated: false });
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

  async function runAction(item: Booking, action: BookingAction) {
    if (actionId !== null) return;
    const input = actionDraft?.bookingId === item.id ? actionDraft : null;
    if (
      action === 'reject' &&
      (!input?.reason.trim() || input.reason.trim().length > 2000)
    ) {
      setError('Nhập lý do từ chối (tối đa 2000 ký tự).');
      return;
    }
    if (action === 'confirm' && !input) return;
    const scheduledAt =
      action === 'confirm' && input
        ? parseAppointmentDateTime(input.dateTime)
        : null;
    if (
      action === 'confirm' &&
      (!scheduledAt ||
        (item.requestType === 'OFFLINE_CLINIC' && !input?.location.trim()))
    ) {
      setError('Chọn ngày giờ tương lai và nhập địa điểm nếu khám trực tiếp.');
      return;
    }
    setActionId(item.id);
    setError(null);
    try {
      if (action === 'approve') await approveBooking(accessToken, item.id);
      else if (action === 'reject')
        await rejectBooking(accessToken, item.id, input!.reason.trim());
      else if (action === 'cancel')
        await cancelBooking(accessToken, item.id, input?.reason.trim());
      else if (action === 'confirm')
        await confirmBookingSchedule(accessToken, item.id, {
          scheduledAt: scheduledAt!,
          confirmedLocation: input?.location.trim() || undefined,
          confirmedNote: input?.note.trim() || undefined,
        });
      else if (action === 'complete')
        await completeBooking(accessToken, item.id);
      else if (action === 'restrict')
        await restrictBooking(accessToken, item.id);
      else await unrestrictBooking(accessToken, item.id);
      setActionDraft(null);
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

  const visibleBookings = isDoctor
    ? [
        ...bookings.filter(item => item.status === 'PENDING'),
        ...bookings.filter(item => item.status !== 'PENDING'),
      ]
    : bookings;

  return (
    <ScrollView
      ref={scroll}
      contentContainerStyle={styles.content}
      style={{ backgroundColor: colors.background }}
      keyboardShouldPersistTaps="handled"
      refreshControl={
        <RefreshControl
          refreshing={isLoading}
          onRefresh={load}
          colors={[colors.primary]}
        />
      }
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
              {isDoctor ? 'Quản lý yêu cầu khám' : 'Yêu cầu và lịch tư vấn'}
            </Text>
          ) : null}
        </View>
        {canCreatePatientBooking && !isFormOpen ? (
          <Pressable
            accessibilityLabel="Tạo yêu cầu tư vấn"
            accessibilityRole="button"
            onPress={() => {
              if (!canCreatePatientBooking) return;
              setFormOpen(true);
              setCreated(false);
              setError(null);
            }}
            style={[styles.addButton, { backgroundColor: colors.primary }]}
          >
            <Text style={[styles.addText, { color: colors.onPrimary }]}>+</Text>
          </Pressable>
        ) : null}
      </View>
      {!isDoctor && profileId && !canEdit ? (
        <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
          Hồ sơ này chỉ có quyền xem; không thể gửi yêu cầu tư vấn.
        </Text>
      ) : null}
      {error ? (
        <RetryBanner colors={colors} message={error} onRetry={load} />
      ) : null}
      {created ? (
        <Text
          accessibilityLiveRegion="polite"
          style={[styles.subtitle, { color: colors.success }]}
        >
          Đã gửi yêu cầu. Bạn sẽ nhận thông báo khi bác sĩ phản hồi.
        </Text>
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
            <>
              <CareContextBanner
                colors={colors}
                familyName={familyName}
                profileName={profileName}
                canEdit={canEdit}
              />
              <BookingForm
                colors={colors}
                profileName={profileName}
                doctors={doctors}
                hasMoreDoctors={moreDoctors}
                loadingMore={loadingMore}
                draft={draft}
                isSaving={isSaving}
                onCancel={() =>
                  startWithRequest ? onBack() : setFormOpen(false)
                }
                onChange={setDraft}
                onOpenDoctorProfile={setSelectedDoctorProfileId}
                onLoadMoreDoctors={loadMoreDoctors}
                onSave={save}
              />
            </>
          ) : null}
          {!isFormOpen && !isDoctor && bookings.length > 0 ? (
            <Text
              accessibilityRole="header"
              style={[styles.formTitle, { color: colors.text }]}
            >
              Yêu cầu của tất cả hồ sơ
            </Text>
          ) : null}
          {!isFormOpen &&
            visibleBookings.map((item, index) => (
              <React.Fragment key={item.id}>
                {isDoctor &&
                (index === 0 ||
                  (item.status !== 'PENDING' &&
                    visibleBookings[index - 1]?.status === 'PENDING')) ? (
                  <Text
                    accessibilityRole="header"
                    style={[styles.formTitle, { color: colors.text }]}
                  >
                    {item.status === 'PENDING'
                      ? 'Cần phản hồi'
                      : 'Lịch và yêu cầu đã xử lý'}
                  </Text>
                ) : null}
                <BookingCard
                  booking={item}
                  colors={colors}
                  isDoctor={isDoctor}
                  actionId={actionId}
                  onAction={runAction}
                  onOpenAction={type => {
                    const scheduled = item.scheduledAt
                      ? new Date(item.scheduledAt)
                      : null;
                    setActionDraft({
                      bookingId: item.id,
                      type,
                      reason: '',
                      dateTime:
                        scheduled && scheduled.getTime() > Date.now()
                          ? formatAppointmentDateTime(scheduled)
                          : defaultAppointmentDateTime(),
                      location: item.confirmedLocation || '',
                      note: item.confirmedNote || '',
                    });
                  }}
                  onOpenConsultation={onOpenConsultation}
                />
                {actionDraft?.bookingId === item.id ? (
                  <BookingActionForm
                    colors={colors}
                    booking={item}
                    draft={actionDraft}
                    busy={actionId !== null}
                    onChange={setActionDraft}
                    onCancel={() => setActionDraft(null)}
                    onSubmit={() => runAction(item, actionDraft.type)}
                  />
                ) : null}
              </React.Fragment>
            ))}
          {!isFormOpen && bookings.length === 0 && !error ? (
            <Empty
              colors={colors}
              text={
                isDoctor
                  ? 'Chưa có yêu cầu tư vấn.'
                  : 'Chưa có yêu cầu tư vấn nào.'
              }
            />
          ) : null}
          {!isFormOpen && moreBookings ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Tải thêm yêu cầu tư vấn"
              disabled={loadingMore}
              onPress={loadMoreBookings}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                {loadingMore ? 'Đang tải...' : 'Tải thêm yêu cầu'}
              </Text>
            </Pressable>
          ) : null}
        </>
      )}
    </ScrollView>
  );
}

function BookingForm({
  colors,
  profileName,
  doctors,
  hasMoreDoctors,
  loadingMore,
  draft,
  isSaving,
  onCancel,
  onChange,
  onOpenDoctorProfile,
  onLoadMoreDoctors,
  onSave,
}: {
  colors: MediCareColors;
  profileName?: string;
  doctors: DoctorSummary[];
  hasMoreDoctors: boolean;
  loadingMore: boolean;
  draft: CreateBookingRequest;
  isSaving: boolean;
  onCancel: () => void;
  onChange: React.Dispatch<React.SetStateAction<CreateBookingRequest>>;
  onOpenDoctorProfile: (id: number) => void;
  onLoadMoreDoctors: () => void;
  onSave: () => void;
}) {
  const timeChips = [
    'Sáng mai',
    'Chiều mai',
    'Cuối tuần này',
    'Càng sớm càng tốt',
  ];
  return (
    <View style={styles.formStack}>
      <View
        style={[
          styles.formContext,
          { backgroundColor: colors.warningSoft, borderColor: colors.border },
        ]}
      >
        <Text style={[styles.formContextText, { color: colors.text }]}>
          {profileName ? `Khám cho ${profileName}` : 'Đặt khám với bác sĩ'}
        </Text>
      </View>

      <View style={styles.formSection}>
        <Text
          accessibilityRole="header"
          style={[styles.formSectionTitle, { color: colors.textSecondary }]}
        >
          Chọn bác sĩ
        </Text>
        {doctors.map(doctor => {
          const selected = draft.doctorId === doctor.id;
          return (
            <View
              key={doctor.id}
              style={[
                styles.doctorCard,
                {
                  backgroundColor: selected
                    ? colors.primarySoft
                    : colors.surface,
                  borderColor: selected ? colors.primary : colors.border,
                },
              ]}
            >
              <Pressable
                accessibilityLabel={`Chọn bác sĩ ${doctor.fullName}`}
                accessibilityRole="radio"
                accessibilityState={{ selected }}
                onPress={() =>
                  onChange(current => ({ ...current, doctorId: doctor.id }))
                }
                style={styles.doctorPick}
              >
                <View
                  style={[
                    styles.doctorAvatar,
                    { backgroundColor: colors.surface },
                  ]}
                >
                  <Text
                    style={[styles.doctorInitials, { color: colors.primary }]}
                  >
                    {doctorInitials(doctor.fullName)}
                  </Text>
                </View>
                <View style={styles.doctorCopy}>
                  <Text style={[styles.doctorName, { color: colors.text }]}>
                    {doctor.fullName}
                  </Text>
                  <Text
                    style={[styles.doctorMeta, { color: colors.textSecondary }]}
                  >
                    {[doctor.specialty, doctor.hospitalName]
                      .filter(Boolean)
                      .join(' · ') || 'Bác sĩ đã xác minh'}
                  </Text>
                </View>
                <View
                  style={[
                    styles.radio,
                    { borderColor: selected ? colors.primary : colors.outline },
                  ]}
                >
                  {selected ? (
                    <View
                      style={[
                        styles.radioDot,
                        { backgroundColor: colors.primary },
                      ]}
                    />
                  ) : null}
                </View>
              </Pressable>
              <Pressable
                accessibilityRole="button"
                accessibilityLabel={`Xem hồ sơ bác sĩ ${doctor.fullName}`}
                onPress={() => onOpenDoctorProfile(doctor.id)}
                style={styles.profileLink}
              >
                <Text style={[styles.link, { color: colors.primary }]}>
                  Xem hồ sơ bác sĩ
                </Text>
              </Pressable>
            </View>
          );
        })}
        {hasMoreDoctors ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Tải thêm bác sĩ"
            disabled={loadingMore}
            onPress={onLoadMoreDoctors}
            style={styles.actionButton}
          >
            <Text style={[styles.link, { color: colors.primary }]}>
              {loadingMore ? 'Đang tải...' : 'Xem thêm bác sĩ'}
            </Text>
          </Pressable>
        ) : null}
      </View>

      <View style={styles.formSection}>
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
        <View style={styles.timeChips}>
          {timeChips.map(chip => {
            const selected = draft.preferredTimeNote === chip;
            return (
              <Pressable
                key={chip}
                accessibilityRole="button"
                accessibilityState={{ selected }}
                accessibilityLabel={`Chọn thời gian ${chip}`}
                onPress={() =>
                  onChange(current => ({ ...current, preferredTimeNote: chip }))
                }
                style={[
                  styles.timeChip,
                  {
                    backgroundColor: selected
                      ? colors.primarySoft
                      : colors.surface,
                    borderColor: selected ? colors.primary : colors.outline,
                  },
                ]}
              >
                <Text
                  style={[
                    styles.timeChipText,
                    { color: selected ? colors.primary : colors.text },
                  ]}
                >
                  {chip}
                </Text>
              </Pressable>
            );
          })}
        </View>
      </View>

      <View style={styles.formFooter}>
        <Pressable
          accessibilityLabel="Gửi yêu cầu tư vấn"
          accessibilityRole="button"
          disabled={isSaving}
          onPress={onSave}
          style={[
            styles.submitButton,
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
        <Pressable
          accessibilityLabel="Hủy yêu cầu tư vấn mới"
          accessibilityRole="button"
          onPress={onCancel}
          style={[styles.secondaryButton, { borderColor: colors.outline }]}
        >
          <Text style={[styles.cancelText, { color: colors.text }]}>Hủy</Text>
        </Pressable>
      </View>
    </View>
  );
}

function doctorInitials(name: string) {
  const words = name
    .replace(/^(BS\.?|Bác sĩ)\s+/i, '')
    .trim()
    .split(/\s+/);
  const last = words[words.length - 1] ?? '';
  const first = words.length > 1 ? words[words.length - 2] : '';
  return ((first[0] ?? '') + (last[0] ?? '')).toUpperCase() || 'BS';
}

function BookingCard({
  booking,
  colors,
  isDoctor,
  actionId,
  onAction,
  onOpenAction,
  onOpenConsultation,
}: {
  booking: Booking;
  colors: MediCareColors;
  isDoctor: boolean;
  actionId: number | null;
  onAction: (booking: Booking, action: BookingAction) => void;
  onOpenAction: (type: BookingActionDraft['type']) => void;
  onOpenConsultation: (booking: Booking) => void;
}) {
  const pending = booking.status === 'PENDING';
  const online = booking.requestType === 'ONLINE_CHAT';
  const approved = booking.status === 'APPROVED';
  const canOpen = online && (approved || booking.status === 'ACTIVE');
  const canViewHistory =
    online && ['RESTRICTED', 'COMPLETED', 'CANCELLED'].includes(booking.status);
  const timeLabel = bookingTimeLabel(booking);
  const canComplete =
    isDoctor && ['APPROVED', 'ACTIVE', 'RESTRICTED'].includes(booking.status);
  const canCancel = ['PENDING', 'APPROVED', 'ACTIVE', 'RESTRICTED'].includes(
    booking.status,
  );
  return (
    <View style={[styles.card, cardSurface(colors)]}>
      <Text style={[styles.cardTitle, { color: colors.text }]}>
        {isDoctor
          ? `Hồ sơ · ${booking.healthProfileName || booking.patientFullName}`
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
      {!isDoctor && booking.healthProfileName ? (
        <Text style={[styles.profileContext, { color: colors.primaryStrong }]}>
          Hồ sơ · {booking.healthProfileName}
        </Text>
      ) : null}
      {isDoctor && booking.contactFullName ? (
        <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
          Người liên hệ · {booking.contactFullName}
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
      {booking.confirmedLocation ? (
        <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
          Địa điểm · {booking.confirmedLocation}
        </Text>
      ) : null}
      {booking.confirmedNote ? (
        <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
          Ghi chú xác nhận · {booking.confirmedNote}
        </Text>
      ) : null}
      {booking.rejectReason ? (
        <Text style={[styles.cardMeta, { color: colors.error }]}>
          Lý do từ chối · {booking.rejectReason}
        </Text>
      ) : null}
      {booking.cancellationReason ? (
        <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
          Lý do hủy · {booking.cancellationReason}
        </Text>
      ) : null}
      <Text style={[styles.cardNote, { color: colors.text }]}>
        {booking.note}
      </Text>
      <Text
        style={[
          styles.status,
          {
            color: statusColor(colors, booking.status),
            backgroundColor: statusSurface(colors, booking.status),
          },
        ]}
      >
        {approved && booking.scheduledAt
          ? 'Đã xác nhận lịch'
          : statusLabel(booking.status)}
      </Text>
      {pending && !isDoctor ? (
        <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
          Bạn sẽ nhận thông báo khi bác sĩ phản hồi.
        </Text>
      ) : null}
      {canCancel || canViewHistory ? (
        <View style={styles.actions}>
          {pending && isDoctor ? (
            <>
              <Pressable
                accessibilityLabel="Từ chối yêu cầu tư vấn"
                accessibilityRole="button"
                disabled={actionId !== null}
                onPress={() => onOpenAction('reject')}
                style={styles.actionButton}
              >
                <Text style={[styles.link, { color: colors.error }]}>
                  Từ chối
                </Text>
              </Pressable>
              <Pressable
                accessibilityLabel="Xác nhận lịch tư vấn"
                accessibilityRole="button"
                disabled={actionId !== null}
                onPress={() => onOpenAction('confirm')}
                style={styles.actionButton}
              >
                <Text style={[styles.link, { color: colors.primary }]}>
                  {online ? 'Hẹn giờ' : 'Xác nhận lịch khám'}
                </Text>
              </Pressable>
              {online ? (
                <Pressable
                  accessibilityLabel="Chấp nhận yêu cầu tư vấn"
                  accessibilityRole="button"
                  disabled={actionId !== null}
                  onPress={() => onAction(booking, 'approve')}
                  style={[
                    styles.actionButton,
                    { backgroundColor: colors.primary },
                  ]}
                >
                  <Text style={[styles.link, { color: colors.onPrimary }]}>
                    Chấp nhận
                  </Text>
                </Pressable>
              ) : null}
            </>
          ) : null}
          {canOpen || canViewHistory ? (
            <Pressable
              accessibilityLabel={
                canOpen ? 'Mở phòng tư vấn' : 'Xem lịch sử tư vấn'
              }
              accessibilityRole="button"
              onPress={() => onOpenConsultation(booking)}
              style={[
                styles.actionButton,
                canOpen && { backgroundColor: colors.primary },
              ]}
            >
              <Text
                style={[
                  styles.link,
                  { color: canOpen ? colors.onPrimary : colors.primary },
                ]}
              >
                {canOpen ? 'Mở phòng tư vấn' : 'Xem lịch sử tư vấn'}
              </Text>
            </Pressable>
          ) : null}
          {isDoctor && booking.status === 'APPROVED' ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Xác nhận giờ tư vấn"
              onPress={() => onOpenAction('confirm')}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                Đổi giờ hẹn
              </Text>
            </Pressable>
          ) : null}
          {isDoctor && canOpen ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Hạn chế nhắn tin tư vấn"
              onPress={() => onAction(booking, 'restrict')}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                Hạn chế chat
              </Text>
            </Pressable>
          ) : null}
          {isDoctor && online && booking.status === 'RESTRICTED' ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Mở lại nhắn tin tư vấn"
              onPress={() => onAction(booking, 'unrestrict')}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                Mở lại chat
              </Text>
            </Pressable>
          ) : null}
          {canComplete ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Hoàn tất tư vấn"
              onPress={() =>
                Alert.alert(
                  online ? 'Hoàn tất tư vấn?' : 'Hoàn tất lịch khám?',
                  online
                    ? 'Phiên tư vấn sẽ chuyển sang lịch sử.'
                    : 'Lịch khám sẽ chuyển sang lịch sử.',
                  [
                    { text: 'Quay lại', style: 'cancel' },
                    {
                      text: 'Hoàn tất',
                      onPress: () => onAction(booking, 'complete'),
                    },
                  ],
                )
              }
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                Hoàn tất
              </Text>
            </Pressable>
          ) : null}
          {canCancel ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Hủy yêu cầu tư vấn"
              onPress={() => onOpenAction('cancel')}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.error }]}>
                Hủy yêu cầu
              </Text>
            </Pressable>
          ) : null}
        </View>
      ) : null}
    </View>
  );
}

function BookingActionForm({
  colors,
  booking,
  draft,
  busy,
  onChange,
  onCancel,
  onSubmit,
}: {
  colors: MediCareColors;
  booking: Booking;
  draft: BookingActionDraft;
  busy: boolean;
  onChange: React.Dispatch<React.SetStateAction<BookingActionDraft | null>>;
  onCancel: () => void;
  onSubmit: () => void;
}) {
  const update = (patch: Partial<BookingActionDraft>) =>
    onChange(current => (current ? { ...current, ...patch } : current));
  return (
    <View style={[styles.form, { backgroundColor: colors.surface }]}>
      <Text style={[styles.formTitle, { color: colors.text }]}>
        {draft.type === 'confirm'
          ? 'Xác nhận lịch tư vấn'
          : draft.type === 'reject'
          ? 'Từ chối yêu cầu'
          : 'Hủy yêu cầu'}
      </Text>
      {draft.type === 'confirm' ? (
        <>
          <PickerShortcut
            colors={colors}
            label="Ngày xác nhận *"
            mode="date"
            format="display-date"
            value={draft.dateTime.date}
            minimumDate={new Date(new Date().setHours(0, 0, 0, 0))}
            onChange={date => update({ dateTime: { ...draft.dateTime, date } })}
            onChangeText={value =>
              update({
                dateTime: {
                  ...draft.dateTime,
                  date: maskDisplayDate(value, draft.dateTime.date),
                },
              })
            }
            placeholder="DD/MM/YYYY"
            keyboardType="numeric"
            maxLength={10}
          />
          <PickerShortcut
            colors={colors}
            label="Giờ xác nhận *"
            mode="time"
            format="time"
            value={draft.dateTime.time}
            onChange={time => update({ dateTime: { ...draft.dateTime, time } })}
            onChangeText={value =>
              update({
                dateTime: {
                  ...draft.dateTime,
                  time: maskAppointmentTime(value, draft.dateTime.time),
                },
              })
            }
            placeholder="HH:mm"
            keyboardType="numeric"
            maxLength={5}
          />
          {booking.requestType === 'OFFLINE_CLINIC' ? (
            <Field
              colors={colors}
              label="Địa điểm khám *"
              value={draft.location}
              onChangeText={location => update({ location })}
              maxLength={300}
            />
          ) : null}
          <Field
            colors={colors}
            label="Ghi chú xác nhận"
            value={draft.note}
            onChangeText={note => update({ note })}
            multiline
            maxLength={2000}
          />
        </>
      ) : (
        <Field
          colors={colors}
          label={
            draft.type === 'reject'
              ? 'Lý do từ chối *'
              : 'Lý do hủy (không bắt buộc)'
          }
          value={draft.reason}
          onChangeText={reason => update({ reason })}
          multiline
          maxLength={2000}
        />
      )}
      <View style={styles.formActions}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Đóng thao tác tư vấn"
          onPress={onCancel}
          disabled={busy}
          style={styles.actionButton}
        >
          <Text style={[styles.link, { color: colors.textSecondary }]}>
            Quay lại
          </Text>
        </Pressable>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Lưu thao tác tư vấn"
          onPress={onSubmit}
          disabled={busy}
          style={[
            styles.saveButton,
            { backgroundColor: colors.primary },
            busy && styles.disabled,
          ]}
        >
          <Text style={[styles.saveText, { color: colors.onPrimary }]}>
            {busy
              ? 'Đang lưu...'
              : draft.type === 'confirm'
              ? 'Xác nhận'
              : draft.type === 'reject'
              ? 'Từ chối'
              : 'Hủy yêu cầu'}
          </Text>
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
  multiline,
  maxLength,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  multiline?: boolean;
  maxLength?: number;
}) {
  return (
    <View style={styles.field}>
      <Text style={[styles.fieldLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={label}
        multiline={multiline}
        maxLength={maxLength}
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
    ? colors.success
    : status === 'PENDING' || status === 'APPROVED' || status === 'RESTRICTED'
    ? domainColors.appointment.primary
    : domainColors.communication.primary;
}
function statusSurface(colors: MediCareColors, status: string) {
  return status === 'REJECTED' || status === 'CANCELLED'
    ? domainColors.danger.surface
    : status === 'COMPLETED'
    ? domainColors.growth.surface
    : status === 'PENDING' || status === 'APPROVED' || status === 'RESTRICTED'
    ? domainColors.appointment.surface
    : colors.primarySoft;
}

const styles = StyleSheet.create({
  formStack: { gap: spacing.md },
  formContext: {
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
  },
  formContextText: { ...typography.label, fontSize: 15 },
  formSection: { gap: spacing.xs },
  formSectionTitle: { ...typography.label },
  doctorCard: { borderWidth: 1, borderRadius: radius.card, overflow: 'hidden' },
  doctorPick: {
    minHeight: 68,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingHorizontal: spacing.sm,
    paddingTop: spacing.sm,
  },
  doctorAvatar: {
    width: 48,
    height: 48,
    borderRadius: 24,
    alignItems: 'center',
    justifyContent: 'center',
  },
  doctorInitials: { ...typography.label, fontSize: 15 },
  doctorCopy: { flex: 1, gap: 2 },
  radio: {
    width: 24,
    height: 24,
    borderRadius: 12,
    borderWidth: 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  radioDot: { width: 12, height: 12, borderRadius: 6 },
  timeChips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  timeChip: {
    minHeight: 44,
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
    borderRadius: radius.pill,
    borderWidth: 1,
  },
  timeChipText: { ...typography.bodySmall },
  formFooter: { gap: spacing.xs, marginTop: spacing.xs },
  submitButton: {
    minHeight: 52,
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  secondaryButton: {
    minHeight: 48,
    borderRadius: radius.md,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.md },
  header: {
    minHeight: 56,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  backButton: { width: 48, height: 48, justifyContent: 'center' },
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
    minHeight: 48,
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
    padding: spacing.md,
    gap: spacing.xs,
  },
  cardTitle: typography.title,
  cardMeta: typography.bodySmall,
  profileContext: typography.label,
  cardNote: { ...typography.body, marginTop: spacing.xs },
  status: {
    ...typography.bodySmall,
    alignSelf: 'flex-start',
    overflow: 'hidden',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xxs,
    marginTop: spacing.xs,
  },
  actions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'flex-start',
    gap: spacing.xs,
    marginTop: spacing.xs,
  },
  actionButton: {
    minHeight: 48,
    minWidth: 48,
    flexGrow: 1,
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: lightColors.surfaceLow,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  link: typography.label,
  empty: { borderRadius: radius.md, padding: spacing.lg },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, marginTop: spacing.xs },
});
