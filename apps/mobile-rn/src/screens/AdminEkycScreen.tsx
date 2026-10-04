import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  FlatList,
  Image,
  Modal,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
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
import { API_BASE_URL } from '../config/runtime';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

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
  const [tab, setTab] = useState<Tab>('pending');
  const [pending, setPending] = useState<DoctorVerification[]>([]);
  const [verified, setVerified] = useState<VerifiedDoctor[]>([]);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(false);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [rejectTarget, setRejectTarget] = useState<DoctorVerification | null>(
    null,
  );
  const [rejectionReason, setRejectionReason] = useState('');
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [previewError, setPreviewError] = useState(false);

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

  async function approve(item: DoctorVerification) {
    setBusyId(item.id);
    setError(null);
    try {
      await approveDoctorVerification(accessToken, item.id);
      setMessage(
        `Đã phê duyệt hồ sơ của ${item.userFullName || item.userEmail}.`,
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
          Xác thực bác sĩ
        </Text>
        <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
          Kiểm tra chứng chỉ hành nghề trước khi cấp quyền bác sĩ.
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
          label="Bác sĩ đã xác thực"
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
      {error ? (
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
              onApprove={() =>
                Alert.alert(
                  'Phê duyệt bác sĩ',
                  `Xác nhận cấp quyền bác sĩ cho ${
                    item.verification.userFullName ||
                    item.verification.userEmail
                  }?`,
                  [
                    { text: 'Hủy', style: 'cancel' },
                    {
                      text: 'Phê duyệt',
                      onPress: () => approve(item.verification),
                    },
                  ],
                )
              }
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
              <Text style={[styles.emptyTitle, { color: colors.text }]}>
                {error
                  ? 'Chưa tải được danh sách'
                  : tab === 'pending'
                  ? 'Không có hồ sơ chờ duyệt'
                  : 'Chưa có bác sĩ đã xác thực'}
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
  selected,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  selected: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityLabel={label}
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
  label,
  variant,
  disabled,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  variant: 'primary' | 'outline' | 'danger';
  disabled?: boolean;
  onPress: () => void;
}) {
  const textColor = variant === 'outline' ? colors.primary : colors.onPrimary;
  return (
    <Pressable
      accessibilityLabel={label}
      accessibilityRole="button"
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
  return (
    <View style={styles.detail}>
      <Text style={[styles.detailLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <Text style={[styles.detailValue, { color: colors.text }]}>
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
  return (
    <View style={[styles.card, { backgroundColor: colors.surface }]}>
      <Text style={[styles.cardTitle, { color: colors.text }]}>
        {item.userFullName || item.userEmail || `Hồ sơ #${item.id}`}
      </Text>
      {item.userFullName ? (
        <Text style={[styles.cardSub, { color: colors.textSecondary }]}>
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
      {item.documentUrl ? (
        <Pressable
          accessibilityLabel="Xem ảnh chứng chỉ hành nghề"
          accessibilityRole="button"
          onPress={() => onOpenDocument(item.documentUrl)}
          style={({ pressed }) => [styles.document, pressed && styles.pressed]}
        >
          <Image
            accessibilityLabel="Ảnh chứng chỉ hành nghề"
            onError={() => setImageError(true)}
            resizeMode="cover"
            source={documentSource(item.documentUrl, accessToken)}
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
      <Text style={[styles.cardSub, { color: colors.textSecondary }]}>
        {item.email}
      </Text>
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

const styles = StyleSheet.create({
  container: { flex: 1 },
  header: {
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.sm,
    paddingBottom: spacing.lg,
  },
  backButton: {
    minWidth: 48,
    minHeight: 48,
    alignSelf: 'flex-start',
    justifyContent: 'center',
  },
  backText: { fontSize: 36, lineHeight: 40 },
  title: typography.headline,
  subtitle: { ...typography.body, marginTop: spacing.xs },
  tabs: { flexDirection: 'row' },
  tab: {
    flex: 1,
    minHeight: 52,
    borderBottomWidth: 3,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
  },
  tabText: { ...typography.label, textAlign: 'center' },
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
    padding: spacing.xl,
    borderRadius: radius.lg,
    gap: spacing.xs,
    marginTop: spacing.lg,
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
  detailLabel: { ...typography.bodySmall, flexShrink: 0 },
  detailValue: { ...typography.label, flex: 1, textAlign: 'right' },
  document: { marginTop: spacing.sm, minHeight: 176 },
  documentImage: { width: '100%', height: 144, borderRadius: radius.sm },
  documentHint: {
    ...typography.label,
    marginTop: spacing.xs,
    textAlign: 'center',
  },
  actions: {
    flexDirection: 'row',
    gap: spacing.sm,
    justifyContent: 'flex-end',
    marginTop: spacing.sm,
  },
  actionButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  actionText: typography.label,
  revokeButton: { alignItems: 'flex-end', marginTop: spacing.sm },
  pressed: { opacity: 0.76 },
  disabled: { opacity: 0.52 },
  scrim: {
    flex: 1,
    backgroundColor: 'rgba(0,0,0,0.60)',
    justifyContent: 'center',
    padding: spacing.lg,
  },
  dialog: { borderRadius: radius.md, padding: spacing.lg, gap: spacing.md },
  dialogTitle: typography.title,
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
