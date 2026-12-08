import React, {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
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
import { RetryBanner } from '../components/RetryBanner';
import { PickerShortcut } from '../components/PickerShortcut';
import {
  defaultAppointmentDateTime,
  formatAppointmentDateTime,
  maskAppointmentTime,
  parseAppointmentDateTime,
  type AppointmentDateTimeInput,
} from './appointmentDateTime';
import { formatDisplayDate, maskDisplayDate } from './localCalendarDate';
import { DoctorProfileScreen } from './DoctorProfileScreen';
import {
  preferredDateTime,
  preferredTimeNote,
  preferredTimes,
  requestTypeText,
  upcomingDays,
  type DayOption,
} from './bookingTime';
import {
  cardSurface,
  domainColors,
  getColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { formatRelativeTime } from '../ui/relativeTime';
import { AVATAR_TEXT_MAX_SCALE } from '../ui/a11y';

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
  doctorView,
  doctorName,
  contactName,
  onBack,
  onChangePerson,
  onOpenConsultation,
  onOpenNotifications,
  initialDoctorId,
  initialNote,
  initialDoctorProfileId,
  onOpenArticle,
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
  /** Doctor tabs: the queue (needs a reply, today) or the working schedule. */
  doctorView?: 'queue' | 'schedule';
  doctorName?: string;
  /** The signed-in account, shown as the contact on a new request. */
  contactName?: string;
  onBack?: () => void;
  /** Opens the person switcher from the booking form. */
  onChangePerson?: () => void;
  onOpenConsultation: (booking: Booking) => void;
  onOpenNotifications?: () => void;
  /** Prefills the request form, e.g. "Đặt khám" from an article's author card. */
  initialDoctorId?: number;
  initialNote?: string;
  /** Opens straight on this doctor's profile; Back then leaves the screen. */
  initialDoctorProfileId?: number;
  /** Opens one of the doctor's articles from the profile. */
  onOpenArticle?: (articleId: number) => void;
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
  >(initialDoctorProfileId ?? null);
  // The profile was the entry point, so Back goes to where the user came from.
  const profileIsEntry = useRef(Boolean(initialDoctorProfileId));
  const [actionId, setActionId] = useState<number | null>(null);
  const [actionDraft, setActionDraft] = useState<BookingActionDraft | null>(
    null,
  );
  const [error, setError] = useState<string | null>(null);
  // Problems with the form stay beside the send button, where the user is.
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [created, setCreated] = useState(false);
  const scroll = useRef<React.ElementRef<typeof ScrollView>>(null);
  const [draft, setDraft] = useState<CreateBookingRequest>(() =>
    emptyDraft(profileId, initialDoctorId, initialNote),
  );
  const firstReset = useRef(true);

  useEffect(() => {
    // The first run would only undo the initial state above.
    if (firstReset.current) {
      firstReset.current = false;
      return;
    }
    profileIsEntry.current = false;
    setFormOpen(startWithRequest && canCreatePatientBooking);
    setSelectedDoctorProfileId(null);
    setDraft(emptyDraft(profileId, initialDoctorId, initialNote));
    setError(null);
    setCreated(false);
  }, [
    canCreatePatientBooking,
    initialDoctorId,
    initialNote,
    profileId,
    startWithRequest,
  ]);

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

  useEffect(() => {
    setSubmitError(null);
  }, [draft.doctorId, draft.note, isFormOpen]);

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
    if (!draft.doctorId) {
      setSubmitError('Chọn một bác sĩ trước khi gửi yêu cầu.');
      return;
    }
    if (!draft.note.trim()) {
      setSubmitError(
        'Nhập lý do khám, ví dụ triệu chứng và từ khi nào, để bác sĩ nắm tình hình.',
      );
      return;
    }
    setSaving(true);
    setSubmitError(null);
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
      setSubmitError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể gửi yêu cầu tư vấn. Hãy thử lại.',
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
      setActionError('Nhập lý do từ chối (tối đa 2000 ký tự).');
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
      setActionError(
        item.requestType === 'OFFLINE_CLINIC'
          ? 'Chọn ngày giờ trong tương lai và nhập địa điểm khám.'
          : 'Chọn ngày giờ trong tương lai.',
      );
      return;
    }
    setActionId(item.id);
    setError(null);
    setActionError(null);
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
      const message =
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể cập nhật yêu cầu tư vấn.';
      // Errors from an open form show inside it; others at the top.
      if (input) setActionError(message);
      else setError(message);
    } finally {
      setActionId(null);
    }
  }

  if (
    selectedDoctorProfileId !== null &&
    (canCreatePatientBooking || profileIsEntry.current)
  ) {
    return (
      <DoctorProfileScreen
        accessToken={accessToken}
        doctorId={selectedDoctorProfileId}
        colors={colors}
        onBack={() => {
          if (profileIsEntry.current && onBack) {
            onBack();
            return;
          }
          setSelectedDoctorProfileId(null);
        }}
        onSelect={
          canCreatePatientBooking
            ? () => {
                profileIsEntry.current = false;
                setDraft(current => ({
                  ...current,
                  doctorId: selectedDoctorProfileId,
                }));
                setSelectedDoctorProfileId(null);
                setFormOpen(true);
              }
            : undefined
        }
        onOpenArticle={onOpenArticle}
      />
    );
  }

  const tabView = isDoctor ? doctorView : undefined;
  const pendingBookings = bookings.filter(item => item.status === 'PENDING');
  const todayBookings = bookings
    .filter(item => isTodayVisit(item))
    .sort(byScheduledAt);
  const upcomingBookings = bookings
    .filter(item => isUpcomingVisit(item))
    .sort(byScheduledAt);
  const visibleBookings =
    tabView === 'queue'
      ? pendingBookings
      : tabView === 'schedule'
      ? [
          ...upcomingBookings,
          ...bookings.filter(
            item => item.status !== 'PENDING' && !isUpcomingVisit(item),
          ),
        ]
      : isDoctor
      ? [
          ...pendingBookings,
          ...bookings.filter(item => item.status !== 'PENDING'),
        ]
      : bookings;
  const sectionOf = (item: Booking) =>
    tabView === 'schedule'
      ? isUpcomingVisit(item)
        ? 'Sắp tới'
        : 'Đã xử lý'
      : item.status === 'PENDING'
      ? 'Cần phản hồi'
      : 'Lịch và yêu cầu đã xử lý';

  const formVisible =
    isFormOpen && canCreatePatientBooking && !isLoading && !!profileId;
  const closeForm = () =>
    startWithRequest && onBack ? onBack() : setFormOpen(false);

  return (
    <View style={[styles.screen, { backgroundColor: colors.background }]}>
      <ScrollView
        ref={scroll}
        contentContainerStyle={styles.content}
        style={styles.screen}
        keyboardShouldPersistTaps="handled"
        refreshControl={
          <RefreshControl
            refreshing={isLoading}
            onRefresh={load}
            colors={[colors.primary]}
          />
        }
      >
        {tabView ? (
          <View style={styles.header}>
            <View style={styles.headerBody}>
              {doctorName ? (
                <Text
                  numberOfLines={1}
                  style={[styles.eyebrow, { color: colors.textSecondary }]}
                >
                  BS. {doctorName.replace(/^(BS\.?|Bác sĩ)\s+/i, '')}
                </Text>
              ) : null}
              <Text
                accessibilityRole="header"
                style={[styles.tabTitle, { color: colors.text }]}
              >
                {tabView === 'queue' ? 'Hàng đợi khám' : 'Lịch làm việc'}
              </Text>
            </View>
            {onOpenNotifications ? (
              <Pressable
                accessibilityLabel="Thông báo"
                accessibilityRole="button"
                onPress={onOpenNotifications}
                style={({ pressed }) => [
                  styles.bellButton,
                  {
                    backgroundColor: colors.surface,
                    borderColor: colors.border,
                  },
                  pressed && styles.pressed,
                ]}
              >
                <Glyph name="bell" color={colors.text} size={22} />
              </Pressable>
            ) : null}
          </View>
        ) : (
          <View style={styles.header}>
            <Pressable
              accessibilityLabel="Quay lại"
              accessibilityRole="button"
              onPress={formVisible ? closeForm : onBack}
              style={styles.backButton}
            >
              <Glyph name="arrowLeft" color={colors.text} size={22} />
            </Pressable>
            <View style={styles.headerBody}>
              <Text style={[styles.title, { color: colors.text }]}>
                {formVisible
                  ? 'Đặt khám'
                  : isDoctor
                  ? 'Yêu cầu tư vấn'
                  : 'Tư vấn bác sĩ'}
              </Text>
              {!compact ? (
                <Text
                  style={[styles.subtitle, { color: colors.textSecondary }]}
                >
                  {formVisible
                    ? 'Chọn bác sĩ và thời gian'
                    : isDoctor
                    ? 'Quản lý yêu cầu khám'
                    : 'Yêu cầu và lịch tư vấn'}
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
                <Text style={[styles.addText, { color: colors.onPrimary }]}>
                  +
                </Text>
              </Pressable>
            ) : null}
          </View>
        )}
        {tabView === 'queue' && !isLoading ? (
          <View style={styles.statRow}>
            <StatTile
              colors={colors}
              value={pendingBookings.length}
              label="Cần phản hồi"
              tone={domainColors.appointment.primary}
            />
            <StatTile
              colors={colors}
              value={todayBookings.length}
              label="Lịch hôm nay"
              tone={colors.primary}
            />
            <StatTile
              colors={colors}
              value={bookings.filter(item => item.status === 'ACTIVE').length}
              label="Đang tư vấn"
              tone={colors.success}
            />
          </View>
        ) : null}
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
              <BookingForm
                colors={colors}
                profileName={profileName}
                familyName={familyName}
                contactName={contactName}
                doctors={doctors}
                hasMoreDoctors={moreDoctors}
                loadingMore={loadingMore}
                draft={draft}
                onChange={setDraft}
                onChangePerson={onChangePerson}
                onOpenDoctorProfile={setSelectedDoctorProfileId}
                onLoadMoreDoctors={loadMoreDoctors}
              />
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
                    sectionOf(item) !==
                      sectionOf(visibleBookings[index - 1])) ? (
                    <Text
                      accessibilityRole="header"
                      style={[styles.formTitle, { color: colors.text }]}
                    >
                      {sectionOf(item)}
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
                      const preferred = preferredDateTime(
                        item.preferredTimeNote,
                      );
                      setActionError(null);
                      setActionDraft({
                        bookingId: item.id,
                        type,
                        reason: '',
                        dateTime:
                          scheduled && scheduled.getTime() > Date.now()
                            ? formatAppointmentDateTime(scheduled)
                            : preferred
                            ? formatAppointmentDateTime(preferred)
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
                      error={actionError}
                      busy={actionId !== null}
                      onChange={setActionDraft}
                      onCancel={() => setActionDraft(null)}
                      onSubmit={() => runAction(item, actionDraft.type)}
                    />
                  ) : null}
                </React.Fragment>
              ))}
            {tabView === 'queue' && pendingBookings.length === 0 && !error ? (
              <>
                <Text
                  accessibilityRole="header"
                  style={[styles.formTitle, { color: colors.text }]}
                >
                  Cần phản hồi
                </Text>
                <Empty colors={colors} text="Không có yêu cầu đang chờ." />
              </>
            ) : null}
            {tabView === 'queue' && !error ? (
              <>
                <Text
                  accessibilityRole="header"
                  style={[styles.formTitle, { color: colors.text }]}
                >
                  Hôm nay
                </Text>
                {todayBookings.length === 0 ? (
                  <Empty colors={colors} text="Hôm nay chưa có lịch hẹn." />
                ) : (
                  <View style={[styles.todayList, cardSurface(colors)]}>
                    {todayBookings.map((item, index) => (
                      <TodayVisitRow
                        key={item.id}
                        booking={item}
                        colors={colors}
                        showDivider={index < todayBookings.length - 1}
                        onOpenConsultation={onOpenConsultation}
                      />
                    ))}
                  </View>
                )}
              </>
            ) : null}
            {!isFormOpen && bookings.length === 0 && !error && !tabView ? (
              <Empty
                colors={colors}
                text={
                  isDoctor
                    ? 'Chưa có yêu cầu tư vấn.'
                    : 'Chưa có yêu cầu tư vấn nào.'
                }
              />
            ) : null}
            {tabView === 'schedule' &&
            visibleBookings.length === 0 &&
            !error ? (
              <Empty
                colors={colors}
                text="Chưa có lịch hẹn hay yêu cầu đã xử lý."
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
      {formVisible ? (
        <BookingSubmitBar
          colors={colors}
          draft={draft}
          error={submitError}
          isSaving={isSaving}
          onSave={save}
        />
      ) : null}
    </View>
  );
}

function BookingForm({
  colors,
  profileName,
  familyName,
  contactName,
  doctors,
  hasMoreDoctors,
  loadingMore,
  draft,
  onChange,
  onChangePerson,
  onOpenDoctorProfile,
  onLoadMoreDoctors,
}: {
  colors: MediCareColors;
  profileName?: string;
  familyName?: string;
  contactName?: string;
  doctors: DoctorSummary[];
  hasMoreDoctors: boolean;
  loadingMore: boolean;
  draft: CreateBookingRequest;
  onChange: React.Dispatch<React.SetStateAction<CreateBookingRequest>>;
  onChangePerson?: () => void;
  onOpenDoctorProfile: (id: number) => void;
  onLoadMoreDoctors: () => void;
}) {
  const [pickingDoctor, setPickingDoctor] = useState(false);
  const days = useMemo(() => upcomingDays(), []);
  const [pickedDayLabel, pickedTime] = splitPreferredTime(
    draft.preferredTimeNote,
    days,
  );
  const pickedDay = days.find(day => day.label === pickedDayLabel);
  const selectedDoctor = doctors.find(doctor => doctor.id === draft.doctorId);
  const shownDoctors =
    selectedDoctor && !pickingDoctor ? [selectedDoctor] : doctors;
  const contactLine = [
    familyName,
    contactName ? `người liên hệ: ${contactName}` : undefined,
  ]
    .filter(Boolean)
    .join(' · ');

  function pickTime(day?: DayOption, time?: string) {
    onChange(current => ({
      ...current,
      preferredTimeNote: preferredTimeNote(day, time),
    }));
  }

  return (
    <View style={styles.formStack}>
      <View style={[styles.forBanner, cardSurface(colors)]}>
        <View
          style={[styles.forAvatar, { backgroundColor: colors.primarySoft }]}
        >
          <Text
            maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
            style={[styles.doctorInitials, { color: colors.primary }]}
          >
            {doctorInitials(profileName || '?')}
          </Text>
        </View>
        <View style={styles.doctorCopy}>
          <Text style={[styles.forEyebrow, { color: colors.textSecondary }]}>
            Khám cho
          </Text>
          <Text style={[styles.doctorName, { color: colors.text }]}>
            {profileName || 'Hồ sơ đang chọn'}
          </Text>
          {contactLine ? (
            <Text style={[styles.doctorMeta, { color: colors.textSecondary }]}>
              {contactLine}
            </Text>
          ) : null}
        </View>
        {onChangePerson ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Đổi người được khám"
            onPress={onChangePerson}
            hitSlop={8}
          >
            <Text style={[styles.link, { color: colors.primary }]}>Đổi</Text>
          </Pressable>
        ) : null}
      </View>

      <View style={styles.formSection}>
        <Text
          accessibilityRole="header"
          style={[styles.formSectionTitle, { color: colors.textSecondary }]}
        >
          Hình thức
        </Text>
        <View
          accessibilityRole="radiogroup"
          style={[styles.segment, { backgroundColor: colors.surfaceMuted }]}
        >
          {(['ONLINE_CHAT', 'OFFLINE_CLINIC'] as const).map(type => {
            const selected = draft.requestType === type;
            return (
              <Pressable
                key={type}
                accessibilityRole="radio"
                accessibilityState={{ selected }}
                accessibilityLabel={requestTypeText(type)}
                onPress={() =>
                  onChange(current => ({ ...current, requestType: type }))
                }
                style={[
                  styles.segmentItem,
                  selected && [
                    styles.segmentSelected,
                    { backgroundColor: colors.surface },
                  ],
                ]}
              >
                <Text
                  style={[
                    styles.segmentText,
                    { color: selected ? colors.primary : colors.textSecondary },
                  ]}
                >
                  {requestTypeText(type)}
                </Text>
              </Pressable>
            );
          })}
        </View>
      </View>

      <View style={styles.formSection}>
        <Text
          accessibilityRole="header"
          style={[styles.formSectionTitle, { color: colors.textSecondary }]}
        >
          Bác sĩ
        </Text>
        {shownDoctors.map(doctor => {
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
                onPress={() => {
                  onChange(current => ({ ...current, doctorId: doctor.id }));
                  setPickingDoctor(false);
                }}
                style={styles.doctorPick}
              >
                <View
                  style={[
                    styles.doctorAvatar,
                    { backgroundColor: colors.surface },
                  ]}
                >
                  <Text
                    maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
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
                    {[doctor.specialty, doctor.hospitalName, 'Đã xác minh']
                      .filter(Boolean)
                      .join(' · ')}
                  </Text>
                </View>
                {selected && !pickingDoctor ? null : (
                  <View
                    style={[
                      styles.radio,
                      {
                        borderColor: selected ? colors.primary : colors.outline,
                      },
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
                )}
              </Pressable>
              <View style={styles.doctorLinks}>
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
                {selected && !pickingDoctor && doctors.length > 1 ? (
                  <Pressable
                    accessibilityRole="button"
                    accessibilityLabel="Đổi bác sĩ"
                    onPress={() => setPickingDoctor(true)}
                    style={styles.profileLink}
                  >
                    <Text style={[styles.link, { color: colors.primary }]}>
                      Đổi
                    </Text>
                  </Pressable>
                ) : null}
              </View>
            </View>
          );
        })}
        {hasMoreDoctors && (pickingDoctor || !selectedDoctor) ? (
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
        <Text
          accessibilityRole="header"
          style={[styles.formSectionTitle, { color: colors.textSecondary }]}
        >
          Ngày mong muốn
        </Text>
        <ScrollView
          keyboardShouldPersistTaps="handled"
          horizontal
          showsHorizontalScrollIndicator={false}
          contentContainerStyle={styles.dayRow}
        >
          {days.map(day => {
            const selected = pickedDay?.key === day.key;
            return (
              <Pressable
                key={day.key}
                accessibilityRole="button"
                accessibilityState={{ selected }}
                accessibilityLabel={`Chọn ngày ${day.label}`}
                onPress={() => pickTime(selected ? undefined : day, pickedTime)}
                style={[
                  styles.dayChip,
                  {
                    backgroundColor: selected ? colors.primary : colors.surface,
                    borderColor: selected ? colors.primary : colors.border,
                  },
                ]}
              >
                <Text
                  style={[
                    styles.dayShort,
                    {
                      color: selected ? colors.onPrimary : colors.textSecondary,
                    },
                  ]}
                >
                  {day.short}
                </Text>
                <Text
                  style={[
                    styles.dayNumber,
                    { color: selected ? colors.onPrimary : colors.text },
                  ]}
                >
                  {day.day}
                </Text>
              </Pressable>
            );
          })}
        </ScrollView>
        <Text
          accessibilityRole="header"
          style={[styles.formSectionTitle, { color: colors.textSecondary }]}
        >
          Giờ mong muốn
        </Text>
        <View style={styles.timeChips}>
          {preferredTimes.map(time => {
            const selected = pickedTime === time;
            return (
              <Pressable
                key={time}
                accessibilityRole="button"
                accessibilityState={{ selected }}
                accessibilityLabel={`Chọn giờ ${time}`}
                onPress={() => pickTime(pickedDay, selected ? undefined : time)}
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
                  {time}
                </Text>
              </Pressable>
            );
          })}
        </View>
        <Text style={[styles.fieldHint, { color: colors.textMuted }]}>
          Bác sĩ sẽ xác nhận giờ khám chính thức.
        </Text>
      </View>

      <Field
        colors={colors}
        label="Lý do khám *"
        placeholder="Triệu chứng, thời gian bị, điều bạn muốn hỏi…"
        multiline
        value={draft.note}
        onChangeText={value =>
          onChange(current => ({ ...current, note: value }))
        }
      />
    </View>
  );
}

function BookingSubmitBar({
  colors,
  draft,
  error,
  isSaving,
  onSave,
}: {
  colors: MediCareColors;
  draft: CreateBookingRequest;
  error: string | null;
  isSaving: boolean;
  onSave: () => void;
}) {
  const summary = [draft.preferredTimeNote, requestTypeText(draft.requestType)]
    .filter(Boolean)
    .join(' · ');
  return (
    <View
      style={[
        styles.submitBar,
        { backgroundColor: colors.surface, borderTopColor: colors.border },
      ]}
    >
      <Text
        numberOfLines={1}
        style={[styles.submitSummary, { color: colors.textSecondary }]}
      >
        {summary}
      </Text>
      {error ? (
        <Text
          accessibilityRole="alert"
          accessibilityLiveRegion="polite"
          style={[styles.submitError, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : null}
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
    </View>
  );
}

/** Reads the chips back out of the composed preferred-time text. */
function splitPreferredTime(
  note: string | undefined,
  days: DayOption[],
): [string | undefined, string | undefined] {
  if (!note) return [undefined, undefined];
  const parts = note.split(' · ');
  const day = days.some(option => option.label === parts[0])
    ? parts[0]
    : undefined;
  const last = parts[parts.length - 1];
  const time = preferredTimes.includes(last) ? last : undefined;
  return [day, time];
}

/** Red text buttons get a soft red outline, readable but quieter than the fill. */
const dangerOutline = '#E8B4B0';

function isSameLocalDay(left: Date, right: Date) {
  return (
    left.getFullYear() === right.getFullYear() &&
    left.getMonth() === right.getMonth() &&
    left.getDate() === right.getDate()
  );
}
function isTodayVisit(booking: Booking, now = new Date()) {
  if (!booking.scheduledAt) return false;
  if (!['APPROVED', 'ACTIVE'].includes(booking.status)) return false;
  const at = new Date(booking.scheduledAt);
  return !Number.isNaN(at.getTime()) && isSameLocalDay(at, now);
}
function isUpcomingVisit(booking: Booking, now = new Date()) {
  if (!booking.scheduledAt) return false;
  if (!['APPROVED', 'ACTIVE'].includes(booking.status)) return false;
  const at = new Date(booking.scheduledAt);
  return (
    !Number.isNaN(at.getTime()) &&
    (at.getTime() >= now.getTime() || isSameLocalDay(at, now))
  );
}
function byScheduledAt(left: Booking, right: Booking) {
  return (
    new Date(left.scheduledAt ?? 0).getTime() -
    new Date(right.scheduledAt ?? 0).getTime()
  );
}

function StatTile({
  colors,
  value,
  label,
  tone,
}: {
  colors: MediCareColors;
  value: number;
  label: string;
  tone: string;
}) {
  return (
    <View
      accessible
      accessibilityLabel={`${label}: ${value}`}
      style={[styles.statTile, cardSurface(colors)]}
    >
      <Text style={[styles.statValue, { color: tone }]}>{value}</Text>
      <Text style={[styles.statLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
    </View>
  );
}

function TodayVisitRow({
  booking,
  colors,
  showDivider,
  onOpenConsultation,
}: {
  booking: Booking;
  colors: MediCareColors;
  showDivider: boolean;
  onOpenConsultation: (booking: Booking) => void;
}) {
  const at = new Date(booking.scheduledAt ?? '');
  const time = Number.isNaN(at.getTime())
    ? '--:--'
    : at.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
  const online = booking.requestType === 'ONLINE_CHAT';
  const meta = [
    booking.contactFullName ? `Liên hệ: ${booking.contactFullName}` : null,
    online ? 'Trực tuyến' : booking.confirmedLocation || 'Tại cơ sở',
  ]
    .filter(Boolean)
    .join(' · ');
  return (
    <View
      style={[
        styles.todayRow,
        showDivider && {
          borderBottomColor: colors.divider,
          borderBottomWidth: StyleSheet.hairlineWidth,
        },
      ]}
    >
      <Text style={[styles.todayTime, { color: colors.text }]}>{time}</Text>
      <View style={[styles.todayDivider, { backgroundColor: colors.border }]} />
      <View style={styles.todayBody}>
        <Text style={[styles.link, { color: colors.text }]}>
          {booking.healthProfileName || booking.patientFullName}
        </Text>
        <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
          {meta}
        </Text>
      </View>
      {online ? (
        <Pressable
          accessibilityLabel={`Mở phòng tư vấn ${
            booking.healthProfileName || booking.patientFullName
          }`}
          accessibilityRole="button"
          onPress={() => onOpenConsultation(booking)}
          style={({ pressed }) => [
            styles.todayAction,
            { borderColor: colors.primary },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.link, { color: colors.primary }]}>Mở phòng</Text>
        </Pressable>
      ) : null}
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
  const { fontScale } = useWindowDimensions();
  // A fixed label column leaves one word per line once text is large.
  const stackDetails = fontScale >= 1.3;
  const pending = booking.status === 'PENDING';
  const online = booking.requestType === 'ONLINE_CHAT';
  const approved = booking.status === 'APPROVED';
  const canOpen = online && (approved || booking.status === 'ACTIVE');
  const canViewHistory =
    online && ['RESTRICTED', 'COMPLETED', 'CANCELLED'].includes(booking.status);
  const canComplete =
    isDoctor && ['APPROVED', 'ACTIVE', 'RESTRICTED'].includes(booking.status);
  const canCancel = ['PENDING', 'APPROVED', 'ACTIVE', 'RESTRICTED'].includes(
    booking.status,
  );
  const title = isDoctor
    ? booking.healthProfileName || booking.patientFullName
    : booking.doctorFullName || 'Bác sĩ MediCare';
  const sentAt = formatRelativeTime(booking.createdAt);
  const subtitle = isDoctor
    ? sentAt
      ? `Gửi ${sentAt.toLocaleLowerCase('vi-VN')}`
      : requestTypeLabel(booking.requestType)
    : booking.doctorSpecialty ||
      booking.doctorHospitalName ||
      requestTypeLabel(booking.requestType);
  const details = bookingDetails(booking, isDoctor);
  const decisionBusy = actionId !== null;
  return (
    <View style={[styles.card, cardSurface(colors)]}>
      <View style={styles.cardHead}>
        <View style={styles.cardHeadText}>
          <Text style={[styles.cardTitle, { color: colors.text }]}>
            {title}
          </Text>
          <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
            {subtitle}
          </Text>
        </View>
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
            : statusLabel(booking.status, isDoctor)}
        </Text>
      </View>
      {details.length > 0 ? (
        <View
          style={[styles.detailBox, { backgroundColor: colors.surfaceLow }]}
        >
          {details.map(detail => (
            <View
              key={detail.label}
              style={[styles.detailRow, stackDetails && styles.detailStacked]}
            >
              <Text
                style={[
                  styles.detailLabel,
                  stackDetails && styles.detailLabelStacked,
                  { color: colors.textMuted },
                ]}
              >
                {detail.label}
              </Text>
              <Text
                style={[
                  styles.detailValue,
                  {
                    color:
                      detail.tone === 'danger' ? colors.error : colors.text,
                  },
                ]}
              >
                {detail.value}
              </Text>
            </View>
          ))}
        </View>
      ) : null}
      {pending && !isDoctor ? (
        <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
          Bạn sẽ nhận thông báo khi bác sĩ phản hồi.
        </Text>
      ) : null}
      {pending && isDoctor ? (
        <View style={styles.decision}>
          <Pressable
            accessibilityLabel={
              online ? 'Chấp nhận yêu cầu tư vấn' : 'Xác nhận lịch tư vấn'
            }
            accessibilityRole="button"
            accessibilityState={{ disabled: decisionBusy }}
            disabled={decisionBusy}
            onPress={() =>
              online ? onAction(booking, 'approve') : onOpenAction('confirm')
            }
            style={({ pressed }) => [
              styles.primaryDecision,
              { backgroundColor: colors.primary },
              (pressed || decisionBusy) && styles.pressed,
            ]}
          >
            <Text style={[styles.link, { color: colors.onPrimary }]}>
              {online ? 'Chấp nhận' : 'Xác nhận lịch khám'}
            </Text>
          </Pressable>
          <View style={styles.decisionRow}>
            {online ? (
              <Pressable
                accessibilityLabel="Xác nhận lịch tư vấn"
                accessibilityRole="button"
                disabled={decisionBusy}
                onPress={() => onOpenAction('confirm')}
                style={({ pressed }) => [
                  styles.secondaryDecision,
                  { borderColor: colors.outline },
                  pressed && styles.pressed,
                ]}
              >
                <Text style={[styles.link, { color: colors.text }]}>
                  Hẹn giờ
                </Text>
              </Pressable>
            ) : null}
            <Pressable
              accessibilityLabel="Từ chối yêu cầu tư vấn"
              accessibilityRole="button"
              disabled={decisionBusy}
              onPress={() => onOpenAction('reject')}
              style={({ pressed }) => [
                styles.secondaryDecision,
                { borderColor: dangerOutline },
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.link, { color: colors.error }]}>
                Từ chối
              </Text>
            </Pressable>
          </View>
        </View>
      ) : null}
      {(canCancel && !(pending && isDoctor)) || canViewHistory ? (
        <View style={styles.actions}>
          {canOpen || canViewHistory ? (
            <Pressable
              accessibilityLabel={
                canOpen ? 'Mở phòng tư vấn' : 'Xem lịch sử tư vấn'
              }
              accessibilityRole="button"
              onPress={() => onOpenConsultation(booking)}
              style={[
                styles.actionButton,
                canOpen && {
                  backgroundColor: colors.primary,
                  borderColor: colors.primary,
                },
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
          {canCancel && !(pending && isDoctor) ? (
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
  error,
  busy,
  onChange,
  onCancel,
  onSubmit,
}: {
  colors: MediCareColors;
  booking: Booking;
  draft: BookingActionDraft;
  error: string | null;
  busy: boolean;
  onChange: React.Dispatch<React.SetStateAction<BookingActionDraft | null>>;
  onCancel: () => void;
  onSubmit: () => void;
}) {
  const update = (patch: Partial<BookingActionDraft>) =>
    onChange(current => (current ? { ...current, ...patch } : current));
  return (
    <View style={[styles.form, cardSurface(colors)]}>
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
      {error ? (
        <Text
          accessibilityRole="alert"
          accessibilityLiveRegion="polite"
          style={[styles.submitError, { color: colors.error }]}
        >
          {error}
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
  multiline,
  maxLength,
  placeholder,
}: {
  colors: MediCareColors;
  label: string;
  placeholder?: string;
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
function Empty({ colors, text }: { colors: MediCareColors; text: string }) {
  return (
    <View style={[styles.empty, cardSurface(colors)]}>
      <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
        {text}
      </Text>
    </View>
  );
}
function emptyDraft(
  profileId?: number | null,
  doctorId?: number,
  note?: string,
): CreateBookingRequest {
  return {
    doctorId: doctorId || 0,
    healthProfileId: profileId || 0,
    requestType: 'ONLINE_CHAT',
    note: note || '',
  };
}
function statusLabel(status: string, isDoctor = false) {
  return status === 'PENDING'
    ? isDoctor
      ? 'Chờ phản hồi'
      : 'Đang chờ'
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
function requestTypeLabel(type: Booking['requestType']) {
  return type === 'ONLINE_CHAT' ? 'Tư vấn trực tuyến' : 'Khám tại cơ sở';
}
function formatBookingDateTime(value: string) {
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime())
    ? value
    : `${formatDisplayDate(parsed)} · ${parsed.toLocaleTimeString('vi-VN', {
        hour: '2-digit',
        minute: '2-digit',
      })}`;
}
type BookingDetail = { label: string; value: string; tone?: 'danger' };
/** Everything about one request in a single label–value box, in reading order. */
export function bookingDetails(
  booking: Booking,
  isDoctor: boolean,
): BookingDetail[] {
  const rows: Array<BookingDetail | null> = [
    isDoctor
      ? booking.contactFullName
        ? { label: 'Người liên hệ', value: booking.contactFullName }
        : null
      : booking.healthProfileName
      ? { label: 'Hồ sơ', value: booking.healthProfileName }
      : null,
    booking.familyName
      ? { label: 'Gia đình', value: booking.familyName }
      : null,
    { label: 'Hình thức', value: requestTypeLabel(booking.requestType) },
    booking.scheduledAt
      ? { label: 'Lịch hẹn', value: formatBookingDateTime(booking.scheduledAt) }
      : booking.preferredTimeNote?.trim()
      ? { label: 'Mong muốn', value: booking.preferredTimeNote.trim() }
      : null,
    booking.confirmedLocation
      ? { label: 'Địa điểm', value: booking.confirmedLocation }
      : null,
    booking.confirmedNote
      ? { label: 'Ghi chú', value: booking.confirmedNote }
      : null,
    booking.note?.trim()
      ? { label: 'Lý do', value: booking.note.trim() }
      : null,
    booking.rejectReason
      ? { label: 'Lý do từ chối', value: booking.rejectReason, tone: 'danger' }
      : null,
    booking.cancellationReason
      ? { label: 'Lý do hủy', value: booking.cancellationReason }
      : null,
  ];
  return rows.filter((row): row is BookingDetail => row !== null);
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
  screen: { flex: 1 },
  forBanner: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    padding: spacing.md,
  },
  forAvatar: {
    width: 44,
    height: 44,
    borderRadius: 22,
    alignItems: 'center',
    justifyContent: 'center',
  },
  forEyebrow: { ...typography.bodySmall, fontSize: 12, lineHeight: 16 },
  segment: { flexDirection: 'row', borderRadius: radius.md, padding: 4 },
  segmentItem: {
    flex: 1,
    minHeight: 44,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
  },
  segmentSelected: {
    shadowColor: '#000',
    shadowOpacity: 0.08,
    shadowRadius: 4,
    shadowOffset: { width: 0, height: 1 },
    elevation: 1,
  },
  segmentText: { ...typography.label, textAlign: 'center' },
  doctorLinks: { flexDirection: 'row', justifyContent: 'space-between' },
  dayRow: { gap: spacing.xs, paddingVertical: 2 },
  dayChip: {
    width: 56,
    minHeight: 64,
    borderWidth: 1,
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
    gap: 2,
  },
  dayShort: { ...typography.bodySmall, fontSize: 12, lineHeight: 16 },
  dayNumber: { ...typography.section },
  fieldHint: { ...typography.bodySmall, fontSize: 12, lineHeight: 16 },
  submitBar: {
    borderTopWidth: 1,
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.sm,
    paddingBottom: spacing.md,
    gap: spacing.xs,
  },
  submitSummary: { ...typography.bodySmall, textAlign: 'center' },
  submitError: { ...typography.bodySmall, textAlign: 'center' },
  formStack: { gap: spacing.md },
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
  submitButton: {
    minHeight: 52,
    borderRadius: radius.md,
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
  cardHead: { flexDirection: 'row', alignItems: 'flex-start', gap: spacing.sm },
  cardHeadText: { flex: 1, minWidth: 0, gap: 2 },
  cardTitle: { ...typography.title, fontSize: 17, lineHeight: 24 },
  cardMeta: typography.bodySmall,
  status: {
    ...typography.overline,
    overflow: 'hidden',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xxs,
  },
  detailBox: {
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    gap: spacing.xxs,
    marginTop: spacing.xs,
  },
  detailRow: { flexDirection: 'row', gap: spacing.sm },
  detailStacked: { flexDirection: 'column', gap: 0 },
  detailLabel: { ...typography.bodySmall, width: 104 },
  detailLabelStacked: { width: 'auto' },
  detailValue: { ...typography.bodySmall, flex: 1, minWidth: 0 },
  decision: { gap: spacing.xs, marginTop: spacing.sm },
  eyebrow: typography.bodySmall,
  tabTitle: { ...typography.title, fontSize: 24, lineHeight: 32 },
  bellButton: {
    width: 48,
    height: 48,
    borderRadius: radius.md,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  statRow: { flexDirection: 'row', gap: spacing.xs },
  statTile: {
    flex: 1,
    minWidth: 0,
    borderRadius: radius.md,
    padding: spacing.sm,
    gap: 2,
  },
  statValue: { ...typography.title, fontSize: 24, lineHeight: 30 },
  statLabel: typography.bodySmall,
  todayList: { borderRadius: radius.card, paddingHorizontal: spacing.md },
  todayRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingVertical: spacing.sm,
  },
  todayTime: { ...typography.title, fontSize: 17, minWidth: 52 },
  todayDivider: { width: 1, alignSelf: 'stretch' },
  todayBody: { flex: 1, minWidth: 0, gap: 2 },
  todayAction: {
    minHeight: 44,
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  primaryDecision: {
    minHeight: 48,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  decisionRow: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  secondaryDecision: {
    minHeight: 48,
    flexGrow: 1,
    flexBasis: 120,
    borderWidth: 1,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  pressed: { opacity: 0.78 },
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
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: lightColors.outline,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: lightColors.surface,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  link: typography.label,
  empty: { borderRadius: radius.md, padding: spacing.md },
  emptyTitle: typography.title,
  emptyText: typography.body,
});
