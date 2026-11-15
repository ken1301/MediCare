import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  FlatList,
  Image,
  KeyboardAvoidingView,
  Modal,
  Pressable,
  Platform,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
} from 'react-native';
import {
  PickerShortcut,
  type PickerShortcutHandle,
} from '../components/PickerShortcut';
import {
  approveDoctorVerification,
  getPendingDoctorVerifications,
  getVerifiedDoctors,
  rejectDoctorVerification,
  revokeDoctorRights,
  type DoctorVerification,
  type VerifiedDoctor,
} from '../api/doctorVerification';
import { ApiError } from '../api/http';
import { Glyph } from '../ui/Glyph';
import { API_BASE_URL } from '../config/runtime';
import {
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { parseDisplayDate, todayLocalIsoDate } from './localCalendarDate';

type Tab = 'pending' | 'verified';
type ListItem =
  | { kind: 'pending'; verification: DoctorVerification }
  | { kind: 'verified'; doctor: VerifiedDoctor };

function documentSource(url: string, accessToken: string) {
  // Media is private. The backend's stored URL can name a different host from
  // the device's adb-reversed localhost, so retain only the authorized path.
  const marker = '/media/files/';
  const index = url.indexOf(marker);
  // Never forward an admin bearer token to an arbitrary URL from API data.
  const uri = index >= 0 ? `${API_BASE_URL}${url.slice(index)}` : '';
  return { uri, headers: { Authorization: `Bearer ${accessToken}` } };
}

function errorMessage(error: unknown, fallback: string) {
  return error instanceof ApiError ? error.message : fallback;
}

export function AdminEkycScreen({
  colors,
  accessToken,
  onBack,
}: {
  colors: MediCareColors;
  accessToken: string;
  onBack: () => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compactHeader = width < 390 || fontScale >= 1.3;
  const [tab, setTab] = useState<Tab>('pending');
  const [pending, setPending] = useState<DoctorVerification[]>([]);
  const [verified, setVerified] = useState<VerifiedDoctor[]>([]);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(false);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [approveTarget, setApproveTarget] = useState<DoctorVerification | null>(
    null,
  );
  const [verifiedScope, setVerifiedScope] = useState('');
  const [reviewNotes, setReviewNotes] = useState('');
  const [credentialValidUntil, setCredentialValidUntil] = useState('');
  const [credentialNoExpiryConfirmed, setCredentialNoExpiryConfirmed] =
    useState(false);
  const [credentialNoExpiryReason, setCredentialNoExpiryReason] = useState('');
  const [verifiedScopeError, setVerifiedScopeError] = useState<string | null>(
    null,
  );
  const [reviewNotesError, setReviewNotesError] = useState<string | null>(null);
  const [credentialDateError, setCredentialDateError] = useState<string | null>(
    null,
  );
  const [noExpiryReasonError, setNoExpiryReasonError] = useState<string | null>(
    null,
  );
  const [rejectTarget, setRejectTarget] = useState<DoctorVerification | null>(
    null,
  );
  const [rejectionReason, setRejectionReason] = useState('');
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [previewError, setPreviewError] = useState(false);
  const reviewScrollRef = useRef<React.ElementRef<typeof ScrollView> | null>(
    null,
  );
  const verifiedScopeRef = useRef<React.ElementRef<typeof TextInput> | null>(
    null,
  );
  const reviewNotesRef = useRef<React.ElementRef<typeof TextInput> | null>(
    null,
  );
  const credentialDatePickerRef = useRef<PickerShortcutHandle | null>(null);
  const noExpiryReasonRef = useRef<React.ElementRef<typeof TextInput> | null>(
    null,
  );

  const load = useCallback(
    async (selectedTab: Tab, nextPage = 0) => {
      setLoading(true);
      setError(null);
      try {
        if (selectedTab === 'pending') {
          const result = await getPendingDoctorVerifications(
            accessToken,
            nextPage,
          );
          setPending(current =>
            nextPage === 0 ? result.content : [...current, ...result.content],
          );
          setHasMore(!result.last);
        } else {
          const result = await getVerifiedDoctors(accessToken, nextPage);
          setVerified(current =>
            nextPage === 0 ? result.content : [...current, ...result.content],
          );
          setHasMore(!result.last);
        }
        setPage(nextPage);
      } catch (requestError) {
        setError(
          errorMessage(
            requestError,
            'Không thể tải danh sách xác thực bác sĩ.',
          ),
        );
      } finally {
        setLoading(false);
      }
    },
    [accessToken],
  );

  useEffect(() => {
    load(tab);
  }, [load, tab]);

  async function approve() {
    if (!approveTarget) return;
    const target = approveTarget;
    const scope = verifiedScope.trim();
    const notes = reviewNotes.trim();
    const validUntil = credentialValidUntil
      ? parseDisplayDate(credentialValidUntil)
      : null;
    const credentialAlreadyExpired = Boolean(
      validUntil && validUntil < todayLocalIsoDate(),
    );
    const noExpiryReason = credentialNoExpiryReason.trim();
    const nextScopeError = scope
      ? null
      : compactHeader
      ? 'Thiếu phạm vi.'
      : 'Vui lòng nhập phạm vi đã xác minh.';
    const nextNotesError = notes
      ? null
      : compactHeader
      ? 'Thiếu ghi chú.'
      : 'Vui lòng nhập ghi chú rà soát.';
    const nextCredentialDateError =
      !credentialNoExpiryConfirmed && !validUntil
        ? 'Chọn ngày hết hạn trên chứng chỉ hoặc xác nhận rõ chứng chỉ không có thời hạn.'
        : credentialAlreadyExpired
        ? 'Ngày hết hạn phải là hôm nay hoặc một ngày trong tương lai.'
        : null;
    const nextNoExpiryReasonError =
      credentialNoExpiryConfirmed && !noExpiryReason
        ? 'Vui lòng ghi căn cứ xác nhận chứng chỉ không có thời hạn.'
        : null;
    setVerifiedScopeError(nextScopeError);
    setReviewNotesError(nextNotesError);
    setCredentialDateError(nextCredentialDateError);
    setNoExpiryReasonError(nextNoExpiryReasonError);
    if (
      nextScopeError ||
      nextNotesError ||
      nextCredentialDateError ||
      nextNoExpiryReasonError
    ) {
      if (nextScopeError) verifiedScopeRef.current?.focus();
      else if (nextNotesError) reviewNotesRef.current?.focus();
      else if (nextCredentialDateError) {
        reviewScrollRef.current?.scrollToEnd({ animated: true });
        credentialDatePickerRef.current?.focusForAccessibility();
      } else if (nextNoExpiryReasonError) noExpiryReasonRef.current?.focus();
      return;
    }

    setBusyId(target.id);
    setError(null);
    try {
      await approveDoctorVerification(accessToken, target.id, {
        verifiedScope: scope,
        reviewNotes: notes,
        credentialValidUntil: credentialNoExpiryConfirmed ? null : validUntil,
        credentialNoExpiryConfirmed,
        credentialNoExpiryReason: credentialNoExpiryConfirmed
          ? noExpiryReason
          : null,
      });
      setApproveTarget(null);
      setVerifiedScope('');
      setReviewNotes('');
      setCredentialValidUntil('');
      setCredentialNoExpiryConfirmed(false);
      setCredentialNoExpiryReason('');
      setMessage(
        `Đã phê duyệt hồ sơ của ${target.userFullName || target.userEmail}.`,
      );
      await load('pending');
    } catch (requestError) {
      setError(errorMessage(requestError, 'Không thể phê duyệt hồ sơ.'));
    } finally {
      setBusyId(null);
    }
  }

  async function reject() {
    if (!rejectTarget || !rejectionReason.trim()) {
      return;
    }
    const target = rejectTarget;
    setBusyId(target.id);
    setError(null);
    try {
      await rejectDoctorVerification(
        accessToken,
        target.id,
        rejectionReason.trim(),
      );
      setRejectTarget(null);
      setRejectionReason('');
      setMessage(
        `Đã từ chối hồ sơ của ${target.userFullName || target.userEmail}.`,
      );
      await load('pending');
    } catch (requestError) {
      setError(errorMessage(requestError, 'Không thể từ chối hồ sơ.'));
    } finally {
      setBusyId(null);
    }
  }

  async function revoke(item: VerifiedDoctor) {
    setBusyId(item.id);
    setError(null);
    try {
      await revokeDoctorRights(accessToken, item.id);
      setMessage(`Đã thu hồi quyền bác sĩ của ${item.fullName}.`);
      await load('verified');
    } catch (requestError) {
      setError(errorMessage(requestError, 'Không thể thu hồi quyền bác sĩ.'));
    } finally {
      setBusyId(null);
    }
  }

  function selectTab(nextTab: Tab) {
    if (nextTab !== tab) {
      setMessage(null);
      setError(null);
      setTab(nextTab);
    }
  }

  const items: ListItem[] =
    tab === 'pending'
      ? pending.map(verification => ({ kind: 'pending', verification }))
      : verified.map(doctor => ({ kind: 'verified', doctor }));

  return (
    <View style={[styles.container, { backgroundColor: colors.background }]}>
      <View style={styles.header}>
        <View style={styles.headerRow}>
          <Pressable
            accessibilityLabel="Quay lại khu vực quản trị"
            accessibilityRole="button"
            onPress={onBack}
            style={({ pressed }) => [
              styles.backButton,
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.backText, { color: colors.text }]}>‹</Text>
          </Pressable>
          <Text style={[styles.title, { color: colors.text }]}>
            {compactHeader ? 'Hồ sơ bác sĩ' : 'Rà soát hồ sơ bác sĩ'}
          </Text>
        </View>
        <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
          Duyệt nội bộ hồ sơ bác sĩ tải lên.
        </Text>
      </View>

      <View style={[styles.tabs, { backgroundColor: colors.surface }]}>
        <TabButton
          colors={colors}
          label="Chờ duyệt"
          selected={tab === 'pending'}
          onPress={() => selectTab('pending')}
        />
        <TabButton
          colors={colors}
          label={compactHeader ? 'Đã duyệt' : 'Hồ sơ bác sĩ đã duyệt'}
          accessibilityLabel="Hồ sơ bác sĩ đã duyệt"
          selected={tab === 'verified'}
          onPress={() => selectTab('verified')}
        />
      </View>

      {message ? (
        <Text
          accessibilityLiveRegion="polite"
          style={[styles.feedback, { color: colors.success }]}
        >
          {message}
        </Text>
      ) : null}
      {error && items.length > 0 ? (
        <Text
          accessibilityRole="alert"
          style={[styles.feedback, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : null}

      <FlatList
        contentContainerStyle={styles.list}
        data={items}
        keyExtractor={item =>
          item.kind === 'pending'
            ? `pending-${item.verification.id}`
            : `verified-${item.doctor.id}`
        }
        renderItem={({ item }) =>
          item.kind === 'pending' ? (
            <VerificationCard
              accessToken={accessToken}
              colors={colors}
              item={item.verification}
              busy={busyId === item.verification.id}
              onOpenDocument={url => {
                setPreviewError(false);
                setPreviewUrl(url);
              }}
              onApprove={() => {
                setVerifiedScope('');
                setReviewNotes('');
                setCredentialValidUntil('');
                setCredentialNoExpiryConfirmed(false);
                setCredentialNoExpiryReason('');
                setVerifiedScopeError(null);
                setReviewNotesError(null);
                setCredentialDateError(null);
                setNoExpiryReasonError(null);
                setApproveTarget(item.verification);
              }}
              onReject={() => {
                setRejectionReason('');
                setRejectTarget(item.verification);
              }}
            />
          ) : (
            <VerifiedDoctorCard
              colors={colors}
              item={item.doctor}
              busy={busyId === item.doctor.id}
              onRevoke={() =>
                Alert.alert(
                  'Thu hồi quyền bác sĩ',
                  `Xác nhận thu hồi quyền bác sĩ của ${item.doctor.fullName}?`,
                  [
                    { text: 'Hủy', style: 'cancel' },
                    {
                      text: 'Thu hồi',
                      style: 'destructive',
                      onPress: () => revoke(item.doctor),
                    },
                  ],
                )
              }
            />
          )
        }
        ListEmptyComponent={
          loading ? (
            <ActivityIndicator color={colors.primary} style={styles.loader} />
          ) : (
            <View style={[styles.empty, { backgroundColor: colors.surface }]}>
              <View
                style={[
                  styles.emptyIcon,
                  {
                    backgroundColor: error
                      ? domainColors.danger.surface
                      : colors.primarySoft,
                  },
                ]}
              >
                <Glyph
                  name={error ? 'flag' : 'shield'}
                  color={error ? colors.error : colors.primary}
                  size={24}
                />
              </View>
              <Text style={[styles.emptyTitle, { color: colors.text }]}>
                {error
                  ? 'Chưa tải được danh sách'
                  : tab === 'pending'
                  ? 'Không có hồ sơ chờ duyệt'
                  : 'Chưa có hồ sơ bác sĩ đã duyệt'}
              </Text>
              <Text style={[styles.body, { color: colors.textSecondary }]}>
                {error
                  ? 'Kiểm tra kết nối và thử lại.'
                  : 'Danh sách sẽ cập nhật khi có thay đổi.'}
              </Text>
            </View>
          )
        }
        ListFooterComponent={
          <View style={styles.footer}>
            {loading && items.length > 0 ? (
              <ActivityIndicator color={colors.primary} />
            ) : null}
            {hasMore && !loading ? (
              <ActionButton
                colors={colors}
                label="Tải thêm"
                variant="outline"
                onPress={() => load(tab, page + 1)}
              />
            ) : null}
            <ActionButton
              colors={colors}
              label="Tải lại"
              variant="outline"
              disabled={loading || busyId !== null}
              onPress={() => load(tab)}
            />
          </View>
        }
      />

      <Modal
        animationType="fade"
        onRequestClose={() => setApproveTarget(null)}
        transparent
        visible={approveTarget !== null}
      >
        <KeyboardAvoidingView
          behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
          style={styles.reviewKeyboardAvoid}
        >
          <View style={styles.scrim}>
            <View
              style={[styles.reviewDialog, { backgroundColor: colors.surface }]}
            >
              <ScrollView
                ref={reviewScrollRef}
                contentContainerStyle={styles.reviewContent}
                keyboardDismissMode="on-drag"
                keyboardShouldPersistTaps="handled"
                style={styles.reviewScroll}
              >
                <Text style={[styles.dialogTitle, { color: colors.text }]}>
                  {compactHeader ? 'Phê duyệt bác sĩ' : 'Rà soát và phê duyệt'}
                </Text>
                {approveTarget ? (
                  <Text style={[styles.body, { color: colors.textSecondary }]}>
                    Hồ sơ của{' '}
                    {approveTarget.userFullName || approveTarget.userEmail}.
                  </Text>
                ) : null}
                <Text style={[styles.body, { color: colors.textSecondary }]}>
                  {compactHeader
                    ? 'Chỉ rà soát tài liệu tải lên; chưa tra cứu nguồn ngoài.'
                    : 'Rà soát nội bộ dựa trên tài liệu đã tải lên; chưa tra cứu với cơ quan đăng ký bên ngoài.'}
                </Text>

                <Text style={[styles.fieldLabel, { color: colors.text }]}>
                  {compactHeader
                    ? 'Phạm vi đã xác minh *'
                    : 'Phạm vi đã xác minh (bắt buộc)'}
                </Text>
                <TextInput
                  ref={verifiedScopeRef}
                  accessibilityHint={
                    verifiedScopeError || 'Nhập nội dung phạm vi đã rà soát.'
                  }
                  accessibilityLabel="Phạm vi đã xác minh (bắt buộc)"
                  multiline
                  onChangeText={value => {
                    setVerifiedScope(value);
                    if (value.trim()) setVerifiedScopeError(null);
                  }}
                  placeholder={
                    compactHeader
                      ? 'Phạm vi từ tài liệu'
                      : 'Nhập phạm vi đã xác minh từ tài liệu'
                  }
                  placeholderTextColor={colors.textMuted}
                  style={[
                    styles.reviewInput,
                    { borderColor: colors.outline, color: colors.text },
                  ]}
                  value={verifiedScope}
                />
                {verifiedScopeError ? (
                  <Text
                    accessibilityRole="alert"
                    style={[styles.fieldError, { color: colors.error }]}
                  >
                    {verifiedScopeError}
                  </Text>
                ) : null}

                <Text style={[styles.fieldLabel, { color: colors.text }]}>
                  {compactHeader
                    ? 'Ghi chú rà soát *'
                    : 'Ghi chú rà soát (bắt buộc)'}
                </Text>
                <TextInput
                  ref={reviewNotesRef}
                  accessibilityHint={
                    reviewNotesError || 'Nhập ghi chú cho lần rà soát này.'
                  }
                  accessibilityLabel="Ghi chú rà soát (bắt buộc)"
                  multiline
                  onChangeText={value => {
                    setReviewNotes(value);
                    if (value.trim()) setReviewNotesError(null);
                  }}
                  placeholder="Nhập ghi chú rà soát tài liệu"
                  placeholderTextColor={colors.textMuted}
                  style={[
                    styles.reviewInput,
                    { borderColor: colors.outline, color: colors.text },
                  ]}
                  value={reviewNotes}
                />
                {reviewNotesError ? (
                  <Text
                    accessibilityRole="alert"
                    style={[styles.fieldError, { color: colors.error }]}
                  >
                    {reviewNotesError}
                  </Text>
                ) : null}

                <Text style={[styles.fieldLabel, { color: colors.text }]}>
                  Thời hạn chứng chỉ (bắt buộc chọn một phương án)
                </Text>
                <Text style={[styles.body, { color: colors.textSecondary }]}>
                  Ngày hết hạn có hiệu lực đến hết ngày được ghi trên chứng chỉ.
                </Text>
                {!credentialNoExpiryConfirmed ? (
                  <>
                    <PickerShortcut
                      ref={credentialDatePickerRef}
                      colors={colors}
                      label="Chọn ngày hết hạn trên chứng chỉ"
                      mode="date"
                      format="display-date"
                      value={credentialValidUntil}
                      minimumDate={localStartOfToday()}
                      onChange={value => {
                        setCredentialValidUntil(value);
                        if (value) setCredentialDateError(null);
                      }}
                    />
                    {credentialValidUntil ? (
                      <ActionButton
                        colors={colors}
                        label="Xóa ngày"
                        variant="outline"
                        onPress={() => setCredentialValidUntil('')}
                      />
                    ) : null}
                  </>
                ) : null}
                {credentialDateError ? (
                  <Text
                    accessibilityRole="alert"
                    style={[styles.fieldError, { color: colors.error }]}
                  >
                    {credentialDateError}
                  </Text>
                ) : null}
                <Pressable
                  accessibilityHint="Chỉ chọn nếu tài liệu chứng chỉ không ghi ngày hết hạn. Khi chọn, phải ghi căn cứ bên dưới."
                  accessibilityLabel="Xác nhận chứng chỉ không có thời hạn"
                  accessibilityRole="checkbox"
                  accessibilityState={{ checked: credentialNoExpiryConfirmed }}
                  onPress={() => {
                    const nextValue = !credentialNoExpiryConfirmed;
                    setCredentialNoExpiryConfirmed(nextValue);
                    setCredentialDateError(null);
                    if (nextValue) {
                      setCredentialValidUntil('');
                    } else {
                      setCredentialNoExpiryReason('');
                      setNoExpiryReasonError(null);
                    }
                  }}
                  style={({ pressed }) => [
                    styles.noExpiryToggle,
                    { borderColor: colors.outline },
                    pressed && styles.pressed,
                  ]}
                >
                  <View
                    style={[
                      styles.checkbox,
                      {
                        borderColor: credentialNoExpiryConfirmed
                          ? colors.primary
                          : colors.outline,
                        backgroundColor: credentialNoExpiryConfirmed
                          ? colors.primary
                          : colors.surface,
                      },
                    ]}
                  >
                    {credentialNoExpiryConfirmed ? (
                      <Text
                        accessibilityElementsHidden
                        importantForAccessibility="no"
                        style={[
                          styles.checkboxMark,
                          { color: colors.onPrimary },
                        ]}
                      >
                        ✓
                      </Text>
                    ) : null}
                  </View>
                  <Text style={[styles.noExpiryText, { color: colors.text }]}>
                    ADMIN xác nhận rõ: chứng chỉ không ghi ngày hết hạn
                  </Text>
                </Pressable>
                {credentialNoExpiryConfirmed ? (
                  <>
                    <Text style={[styles.fieldLabel, { color: colors.text }]}>
                      Căn cứ xác nhận không thời hạn (bắt buộc)
                    </Text>
                    <TextInput
                      ref={noExpiryReasonRef}
                      accessibilityHint={
                        noExpiryReasonError ||
                        'Ghi căn cứ cụ thể dựa trên tài liệu đã tải lên.'
                      }
                      accessibilityLabel="Căn cứ xác nhận chứng chỉ không thời hạn (bắt buộc)"
                      maxLength={1000}
                      multiline
                      onChangeText={value => {
                        setCredentialNoExpiryReason(value);
                        if (value.trim()) setNoExpiryReasonError(null);
                      }}
                      placeholder="Nêu phần tài liệu thể hiện chứng chỉ không có thời hạn"
                      placeholderTextColor={colors.textMuted}
                      style={[
                        styles.reviewInput,
                        { borderColor: colors.outline, color: colors.text },
                      ]}
                      value={credentialNoExpiryReason}
                    />
                    {noExpiryReasonError ? (
                      <Text
                        accessibilityRole="alert"
                        style={[styles.fieldError, { color: colors.error }]}
                      >
                        {noExpiryReasonError}
                      </Text>
                    ) : null}
                  </>
                ) : null}
              </ScrollView>
              <View
                style={[
                  styles.reviewFooter,
                  { borderTopColor: colors.outline },
                ]}
              >
                <View style={styles.reviewActions}>
                  <ActionButton
                    colors={colors}
                    label="Hủy"
                    variant="outline"
                    disabled={busyId !== null}
                    onPress={() => setApproveTarget(null)}
                  />
                  <ActionButton
                    colors={colors}
                    accessibilityLabel="Xác nhận phê duyệt"
                    label={
                      busyId === approveTarget?.id
                        ? 'Đang xử lý...'
                        : compactHeader
                        ? 'Duyệt hồ sơ'
                        : 'Xác nhận phê duyệt'
                    }
                    variant="primary"
                    disabled={busyId !== null}
                    onPress={approve}
                  />
                </View>
              </View>
            </View>
          </View>
        </KeyboardAvoidingView>
      </Modal>

      <Modal
        animationType="fade"
        onRequestClose={() => setRejectTarget(null)}
        transparent
        visible={rejectTarget !== null}
      >
        <View style={styles.scrim}>
          <View style={[styles.dialog, { backgroundColor: colors.surface }]}>
            <Text style={[styles.dialogTitle, { color: colors.text }]}>
              Từ chối hồ sơ
            </Text>
            <Text style={[styles.body, { color: colors.textSecondary }]}>
              Nêu rõ lý do để người đăng ký có thể sửa hồ sơ.
            </Text>
            <TextInput
              accessibilityLabel="Lý do từ chối hồ sơ"
              maxLength={1000}
              multiline
              onChangeText={setRejectionReason}
              placeholder="Lý do từ chối"
              placeholderTextColor={colors.textMuted}
              style={[
                styles.reasonInput,
                { borderColor: colors.outline, color: colors.text },
              ]}
              value={rejectionReason}
            />
            <View style={styles.actions}>
              <ActionButton
                colors={colors}
                label="Hủy"
                variant="outline"
                onPress={() => setRejectTarget(null)}
              />
              <ActionButton
                colors={colors}
                label="Gửi từ chối"
                variant="danger"
                disabled={!rejectionReason.trim() || busyId !== null}
                onPress={reject}
              />
            </View>
          </View>
        </View>
      </Modal>

      <Modal
        animationType="fade"
        onRequestClose={() => setPreviewUrl(null)}
        transparent
        visible={previewUrl !== null}
      >
        <View style={styles.scrim}>
          <View
            style={[styles.previewDialog, { backgroundColor: colors.surface }]}
          >
            <Text style={[styles.dialogTitle, { color: colors.text }]}>
              Ảnh chứng chỉ hành nghề
            </Text>
            {previewUrl ? (
              <Image
                accessibilityLabel="Ảnh chứng chỉ hành nghề phóng to"
                onError={() => setPreviewError(true)}
                resizeMode="contain"
                source={documentSource(previewUrl, accessToken)}
                style={[
                  styles.previewImage,
                  { backgroundColor: colors.surfaceLow },
                ]}
              />
            ) : null}
            {previewError ? (
              <Text style={[styles.body, { color: colors.error }]}>
                Không thể tải ảnh chứng chỉ. Vui lòng thử lại.
              </Text>
            ) : null}
            <ActionButton
              colors={colors}
              label="Đóng"
              variant="outline"
              onPress={() => setPreviewUrl(null)}
            />
          </View>
        </View>
      </Modal>
    </View>
  );
}

function TabButton({
  colors,
  label,
  accessibilityLabel,
  selected,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  accessibilityLabel?: string;
  selected: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityLabel={accessibilityLabel ?? label}
      accessibilityRole="tab"
      accessibilityState={{ selected }}
      onPress={onPress}
      style={({ pressed }) => [
        styles.tab,
        { borderBottomColor: selected ? colors.primary : colors.surface },
        pressed && styles.pressed,
      ]}
    >
      <Text
        style={[
          styles.tabText,
          { color: selected ? colors.primary : colors.textSecondary },
        ]}
      >
        {label}
      </Text>
    </Pressable>
  );
}

function ActionButton({
  colors,
  accessibilityLabel,
  label,
  variant,
  disabled,
  onPress,
}: {
  colors: MediCareColors;
  accessibilityLabel?: string;
  label: string;
  variant: 'primary' | 'outline' | 'danger';
  disabled?: boolean;
  onPress: () => void;
}) {
  const textColor = variant === 'outline' ? colors.primary : colors.onPrimary;
  return (
    <Pressable
      accessibilityLabel={accessibilityLabel ?? label}
      accessibilityRole="button"
      accessibilityState={{ disabled: Boolean(disabled) }}
      disabled={disabled}
      onPress={onPress}
      style={({ pressed }) => [
        styles.actionButton,
        {
          backgroundColor:
            variant === 'outline'
              ? colors.surface
              : variant === 'danger'
              ? colors.error
              : colors.primary,
          borderColor: variant === 'outline' ? colors.primary : 'transparent',
        },
        disabled && styles.disabled,
        pressed && styles.pressed,
      ]}
    >
      <Text style={[styles.actionText, { color: textColor }]}>{label}</Text>
    </Pressable>
  );
}

function Detail({
  colors,
  label,
  value,
}: {
  colors: MediCareColors;
  label: string;
  value?: string | null;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compact = width < 390 || fontScale >= 1.3;
  return (
    <View style={[styles.detail, compact && styles.detailCompact]}>
      <Text style={[styles.detailLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <Text
        style={[
          styles.detailValue,
          compact && styles.detailValueCompact,
          { color: colors.text },
        ]}
      >
        {value || 'Chưa cập nhật'}
      </Text>
    </View>
  );
}

function VerificationCard({
  colors,
  accessToken,
  item,
  busy,
  onOpenDocument,
  onApprove,
  onReject,
}: {
  colors: MediCareColors;
  accessToken: string;
  item: DoctorVerification;
  busy: boolean;
  onOpenDocument: (url: string) => void;
  onApprove: () => void;
  onReject: () => void;
}) {
  const [imageError, setImageError] = useState(false);
  const documentUrl = item.documentUrl;
  return (
    <View style={[styles.card, { backgroundColor: colors.surface }]}>
      <Text style={[styles.cardTitle, { color: colors.text }]}>
        {item.userFullName || item.userEmail || `Hồ sơ #${item.id}`}
      </Text>
      {item.userFullName ? (
        <Text
          selectable
          style={[styles.cardSub, { color: colors.textSecondary }]}
        >
          {item.userEmail}
        </Text>
      ) : null}
      <View
        style={[styles.divider, { backgroundColor: colors.surfaceMuted }]}
      />
      <Detail colors={colors} label="Chuyên khoa" value={item.specialty} />
      <Detail colors={colors} label="Nơi công tác" value={item.hospitalName} />
      <Detail
        colors={colors}
        label="Số chứng chỉ"
        value={item.certificationNumber}
      />
      {documentUrl ? (
        <Pressable
          accessibilityLabel="Xem ảnh chứng chỉ hành nghề"
          accessibilityRole="button"
          onPress={() => onOpenDocument(documentUrl)}
          style={({ pressed }) => [styles.document, pressed && styles.pressed]}
        >
          <Image
            accessibilityLabel="Ảnh chứng chỉ hành nghề"
            onError={() => setImageError(true)}
            resizeMode="cover"
            source={documentSource(documentUrl, accessToken)}
            style={[
              styles.documentImage,
              { backgroundColor: colors.surfaceLow },
            ]}
          />
          <Text
            style={[
              styles.documentHint,
              { color: imageError ? colors.error : colors.primary },
            ]}
          >
            {imageError
              ? 'Không thể tải ảnh — chạm để thử xem'
              : 'Chạm để phóng to chứng chỉ'}
          </Text>
        </Pressable>
      ) : (
        <Text style={[styles.body, { color: colors.error }]}>
          Hồ sơ chưa có ảnh chứng chỉ.
        </Text>
      )}
      <View style={styles.actions}>
        <ActionButton
          colors={colors}
          label="Từ chối"
          variant="outline"
          disabled={busy}
          onPress={onReject}
        />
        <ActionButton
          colors={colors}
          label={busy ? 'Đang xử lý...' : 'Phê duyệt'}
          variant="primary"
          disabled={busy || !item.documentUrl}
          onPress={onApprove}
        />
      </View>
    </View>
  );
}

function VerifiedDoctorCard({
  colors,
  item,
  busy,
  onRevoke,
}: {
  colors: MediCareColors;
  item: VerifiedDoctor;
  busy: boolean;
  onRevoke: () => void;
}) {
  return (
    <View style={[styles.card, { backgroundColor: colors.surface }]}>
      <Text style={[styles.cardTitle, { color: colors.text }]}>
        {item.fullName}
      </Text>
      <Text
        selectable
        style={[styles.cardSub, { color: colors.textSecondary }]}
      >
        {item.email}
      </Text>
      <View
        style={[styles.divider, { backgroundColor: colors.surfaceMuted }]}
      />
      <Detail colors={colors} label="Chuyên khoa" value={item.specialty} />
      <Detail colors={colors} label="Nơi công tác" value={item.hospitalName} />
      <Detail
        colors={colors}
        label="Phạm vi xác minh"
        value={item.verifiedScope}
      />
      <Detail
        colors={colors}
        label="Số chứng chỉ"
        value={item.certificationNumber}
      />
      <Detail
        colors={colors}
        label="Hiệu lực chứng chỉ"
        value={
          item.credentialNoExpiryConfirmed
            ? 'Không thời hạn · ADMIN đã xác nhận'
            : item.credentialValidUntil
            ? `Đến hết ${item.credentialValidUntil
                .split('-')
                .reverse()
                .join('/')}`
            : 'Chưa có thông tin'
        }
      />
      <View style={styles.revokeButton}>
        <ActionButton
          colors={colors}
          label={busy ? 'Đang xử lý...' : 'Thu hồi quyền bác sĩ'}
          variant="danger"
          disabled={busy}
          onPress={onRevoke}
        />
      </View>
    </View>
  );
}

function localStartOfToday() {
  const now = new Date();
  return new Date(now.getFullYear(), now.getMonth(), now.getDate());
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  header: {
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.xs,
    paddingBottom: spacing.md,
  },
  headerRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  backButton: {
    minWidth: 48,
    minHeight: 48,
    justifyContent: 'center',
  },
  backText: { fontSize: 36, lineHeight: 40 },
  title: { ...typography.title, flexShrink: 1, minWidth: 0 },
  subtitle: { ...typography.bodySmall, marginTop: spacing.xxs },
  tabs: { flexDirection: 'row' },
  tab: {
    flex: 1,
    minWidth: 0,
    minHeight: 52,
    borderBottomWidth: 3,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
  },
  tabText: {
    ...typography.label,
    flexShrink: 1,
    minWidth: 0,
    width: '100%',
    textAlign: 'center',
  },
  feedback: {
    ...typography.bodySmall,
    marginHorizontal: spacing.lg,
    marginTop: spacing.sm,
  },
  list: {
    padding: spacing.lg,
    paddingBottom: spacing.xxl,
    flexGrow: 1,
    gap: spacing.md,
  },
  loader: { marginTop: spacing.xxl },
  empty: {
    padding: spacing.lg,
    borderRadius: radius.lg,
    gap: spacing.xs,
    marginTop: spacing.xs,
  },
  emptyIcon: {
    width: 48,
    height: 48,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  emptyTitle: typography.title,
  body: typography.bodySmall,
  footer: { alignItems: 'center', gap: spacing.sm, paddingTop: spacing.sm },
  card: { padding: spacing.lg, borderRadius: radius.lg, gap: spacing.sm },
  cardTitle: typography.title,
  cardSub: typography.bodySmall,
  divider: { height: 1, marginVertical: spacing.xs },
  detail: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    gap: spacing.md,
    paddingVertical: 4,
  },
  detailCompact: { flexDirection: 'column', gap: spacing.xxs },
  detailLabel: { ...typography.bodySmall, flexShrink: 0 },
  detailValue: {
    ...typography.label,
    flex: 1,
    minWidth: 0,
    flexShrink: 1,
    textAlign: 'right',
  },
  detailValueCompact: {
    flex: 0,
    width: '100%',
    textAlign: 'left',
  },
  document: { marginTop: spacing.sm, minHeight: 176 },
  documentImage: { width: '100%', height: 144, borderRadius: radius.sm },
  documentHint: {
    ...typography.label,
    marginTop: spacing.xs,
    textAlign: 'center',
  },
  actions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.sm,
    justifyContent: 'flex-end',
    marginTop: spacing.sm,
  },
  actionButton: {
    minHeight: 48,
    maxWidth: '100%',
    minWidth: 0,
    flexShrink: 1,
    borderRadius: radius.pill,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  actionText: { ...typography.label, flexShrink: 1, textAlign: 'center' },
  revokeButton: { alignItems: 'flex-end', marginTop: spacing.sm },
  pressed: { opacity: 0.76 },
  disabled: { opacity: 0.52 },
  scrim: {
    flex: 1,
    backgroundColor: 'rgba(0,0,0,0.60)',
    justifyContent: 'center',
    padding: spacing.lg,
  },
  reviewKeyboardAvoid: { flex: 1 },
  dialog: { borderRadius: radius.md, padding: spacing.lg, gap: spacing.md },
  reviewDialog: {
    width: '100%',
    borderRadius: radius.md,
    padding: spacing.lg,
    maxHeight: '90%',
  },
  reviewScroll: { flexShrink: 1 },
  reviewContent: { gap: spacing.md, paddingBottom: spacing.xs },
  reviewFooter: {
    borderTopWidth: StyleSheet.hairlineWidth,
    paddingTop: spacing.sm,
    marginTop: spacing.xs,
  },
  reviewActions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.sm,
    justifyContent: 'flex-end',
  },
  dialogTitle: typography.title,
  fieldLabel: { ...typography.label, marginTop: spacing.xs },
  fieldError: typography.bodySmall,
  noExpiryToggle: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  checkbox: {
    width: 24,
    height: 24,
    borderWidth: 2,
    borderRadius: 4,
    alignItems: 'center',
    justifyContent: 'center',
  },
  checkboxMark: { fontSize: 16, lineHeight: 18, fontWeight: '700' },
  noExpiryText: { ...typography.bodySmall, flex: 1, minWidth: 0 },
  reviewInput: {
    borderWidth: 1,
    borderRadius: radius.sm,
    minHeight: 88,
    textAlignVertical: 'top',
    padding: spacing.md,
    ...typography.body,
  },
  reasonInput: {
    borderWidth: 1,
    borderRadius: radius.sm,
    minHeight: 100,
    textAlignVertical: 'top',
    padding: spacing.md,
    ...typography.body,
  },
  previewDialog: {
    borderRadius: radius.md,
    padding: spacing.lg,
    gap: spacing.md,
    maxHeight: '90%',
  },
  previewImage: { width: '100%', height: 380, borderRadius: radius.sm },
});
