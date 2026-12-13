import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  Alert,
  Keyboard,
  KeyboardAvoidingView,
  Modal,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import {
  getAdminUserAuditLogs,
  getAdminUsers,
  updateAdminUserRole,
  updateAdminUserStatus,
  type AdminManagedRole,
  type AdminUserAuditLog,
  type AdminUserStatus,
  type AdminUserSummary,
} from '../api/adminUsers';
import { ApiError } from '../api/http';
import { Glyph } from '../ui/Glyph';
import {
  cardSurface,
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { formatDisplayDateTime } from './localCalendarDate';

type AdminUsersTab = 'users' | 'audit';
type AdminAction =
  | {
      kind: 'status';
      target: AdminUserSummary;
      value: AdminUserStatus;
    }
  | {
      kind: 'role';
      target: AdminUserSummary;
      value: AdminManagedRole;
    };

const USER_PAGE_SIZE = 20;
const AUDIT_PAGE_SIZE = 30;

function displayName(user: AdminUserSummary) {
  if (isDeleted(user.status)) return 'Tài khoản đã xóa';
  return user.fullName?.trim() || user.email;
}

function isBanned(status: string) {
  return status.toUpperCase() === 'BANNED';
}

function isDeleted(status: string) {
  return status.toUpperCase() === 'DELETED';
}

function roleLabel(role: string) {
  switch (role.toUpperCase()) {
    case 'ADMIN':
      return 'Quản trị viên';
    case 'DOCTOR':
      return 'Bác sĩ';
    default:
      return 'Người dùng';
  }
}

function statusLabel(status: string) {
  if (isDeleted(status)) return 'Đã xóa';
  return isBanned(status) ? 'Đã khóa' : 'Đang hoạt động';
}

/** The audit trail stores raw codes; show them as the rest of the screen does. */
function auditValueLabel(value?: string | null) {
  if (!value) return '—';
  switch (value.toUpperCase()) {
    case 'ACTIVE':
    case 'BANNED':
    case 'DELETED':
      return statusLabel(value);
    case 'USER':
      return 'Người dùng';
    case 'DOCTOR':
    case 'ADMIN':
      return roleLabel(value);
    default:
      return value;
  }
}

function auditActionLabel(action: string) {
  switch (action.toUpperCase()) {
    case 'USER_BANNED':
      return 'Khóa tài khoản';
    case 'USER_REACTIVATED':
      return 'Mở khóa tài khoản';
    case 'ADMIN_ROLE_GRANTED':
      return 'Cấp quyền quản trị';
    case 'ADMIN_ROLE_REVOKED':
      return 'Gỡ quyền quản trị';
    case 'ROLE_UPDATED':
      return 'Đổi quyền';
    default:
      return 'Thay đổi người dùng';
  }
}

function formatDate(value?: string | null) {
  if (!value) return 'Không rõ thời gian';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return formatDisplayDateTime(date);
}

function errorMessage(error: unknown, fallback: string) {
  return error instanceof ApiError ? error.message : fallback;
}

export function AdminUsersScreen({
  colors,
  accessToken,
  currentAdminId,
}: {
  colors: MediCareColors;
  accessToken: string;
  currentAdminId: number | null;
  /** Kept for callers; the admin tab bar handles leaving this screen. */
  onBack?: () => void;
}) {
  const { width } = useWindowDimensions();
  const compactModal = width < 360;
  const [tab, setTab] = useState<AdminUsersTab>('users');
  const [users, setUsers] = useState<AdminUserSummary[]>([]);
  const [auditLogs, setAuditLogs] = useState<AdminUserAuditLog[]>([]);
  const [searchInput, setSearchInput] = useState('');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [reloadVersion, setReloadVersion] = useState(0);
  const [pendingAction, setPendingAction] = useState<AdminAction | null>(null);
  const [reason, setReason] = useState('');
  const [actionError, setActionError] = useState<string | null>(null);
  const [busyUserId, setBusyUserId] = useState<number | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const requestId = useRef(0);
  const loadingRef = useRef(false);
  const searchInputRef = useRef('');
  const submittingRef = useRef(false);
  const keyboardVisibleRef = useRef(false);
  const currentAdminIsKnown =
    Number.isSafeInteger(currentAdminId) && (currentAdminId ?? 0) > 0;

  useEffect(() => {
    const showSubscription = Keyboard.addListener('keyboardDidShow', () => {
      keyboardVisibleRef.current = true;
    });
    const hideSubscription = Keyboard.addListener('keyboardDidHide', () => {
      keyboardVisibleRef.current = false;
    });
    return () => {
      showSubscription.remove();
      hideSubscription.remove();
    };
  }, []);

  useEffect(() => {
    const timeout = setTimeout(() => setSearch(searchInput.trim()), 300);
    return () => clearTimeout(timeout);
  }, [searchInput]);

  useEffect(() => {
    const activeRequestId = ++requestId.current;
    let mounted = true;
    loadingRef.current = true;
    setLoading(true);
    setError(null);
    setMessage(null);
    setPage(0);
    setHasMore(false);

    if (tab === 'users') {
      setUsers([]);
      getAdminUsers(accessToken, 0, USER_PAGE_SIZE, search)
        .then(result => {
          if (mounted && requestId.current === activeRequestId) {
            setUsers(result.content);
            setPage(result.page);
            setHasMore(!result.last);
          }
        })
        .catch(requestError => {
          if (mounted && requestId.current === activeRequestId) {
            setError(
              errorMessage(requestError, 'Không thể tải danh sách người dùng.'),
            );
          }
        })
        .finally(() => {
          if (mounted && requestId.current === activeRequestId) {
            loadingRef.current = false;
            setLoading(false);
          }
        });
    } else {
      setAuditLogs([]);
      getAdminUserAuditLogs(accessToken, 0, AUDIT_PAGE_SIZE)
        .then(result => {
          if (mounted && requestId.current === activeRequestId) {
            setAuditLogs(result.content);
            setPage(result.page);
            setHasMore(!result.last);
          }
        })
        .catch(requestError => {
          if (mounted && requestId.current === activeRequestId) {
            setError(
              errorMessage(requestError, 'Không thể tải lịch sử quản trị.'),
            );
          }
        })
        .finally(() => {
          if (mounted && requestId.current === activeRequestId) {
            loadingRef.current = false;
            setLoading(false);
          }
        });
    }

    return () => {
      mounted = false;
      if (requestId.current === activeRequestId) {
        requestId.current += 1;
        loadingRef.current = false;
      }
    };
  }, [accessToken, reloadVersion, search, tab]);

  const loadMore = useCallback(async () => {
    if (loadingRef.current || loading || !hasMore) return;
    loadingRef.current = true;
    setLoading(true);
    setError(null);
    const activeRequestId = requestId.current;
    const nextPage = page + 1;
    try {
      if (tab === 'users') {
        const result = await getAdminUsers(
          accessToken,
          nextPage,
          USER_PAGE_SIZE,
          search,
        );
        if (requestId.current === activeRequestId) {
          setUsers(current => [...current, ...result.content]);
          setPage(result.page);
          setHasMore(!result.last);
        }
      } else {
        const result = await getAdminUserAuditLogs(
          accessToken,
          nextPage,
          AUDIT_PAGE_SIZE,
        );
        if (requestId.current === activeRequestId) {
          setAuditLogs(current => [...current, ...result.content]);
          setPage(result.page);
          setHasMore(!result.last);
        }
      }
    } catch (requestError) {
      if (requestId.current === activeRequestId) {
        setError(
          errorMessage(
            requestError,
            tab === 'users'
              ? 'Không thể tải thêm người dùng.'
              : 'Không thể tải thêm lịch sử quản trị.',
          ),
        );
      }
    } finally {
      if (requestId.current === activeRequestId) {
        loadingRef.current = false;
        setLoading(false);
      }
    }
  }, [accessToken, hasMore, loading, page, search, tab]);

  function openStatusAction(user: AdminUserSummary) {
    if (!currentAdminIsKnown || user.id === currentAdminId) return;
    Keyboard.dismiss();
    setReason('');
    setActionError(null);
    setPendingAction({
      kind: 'status',
      target: user,
      value: isBanned(user.status) ? 'ACTIVE' : 'BANNED',
    });
  }

  function openRoleAction(user: AdminUserSummary) {
    if (
      !currentAdminIsKnown ||
      user.id === currentAdminId ||
      isBanned(user.status) ||
      user.role.toUpperCase() === 'DOCTOR'
    ) {
      return;
    }
    Keyboard.dismiss();
    setReason('');
    setActionError(null);
    setPendingAction({
      kind: 'role',
      target: user,
      value: user.role.toUpperCase() === 'ADMIN' ? 'USER' : 'ADMIN',
    });
  }

  async function submitAction() {
    if (!pendingAction || submittingRef.current) return;
    if (!currentAdminIsKnown) {
      setActionError('Không thể xác minh tài khoản quản trị hiện tại.');
      return;
    }
    if (pendingAction.target.id === currentAdminId) {
      setActionError('Không thể thay đổi tài khoản quản trị hiện tại.');
      return;
    }
    const normalizedReason = reason.trim();
    if (!normalizedReason) {
      setActionError('Vui lòng nhập lý do thao tác.');
      return;
    }

    submittingRef.current = true;
    setSubmitting(true);
    setBusyUserId(pendingAction.target.id);
    setActionError(null);
    setError(null);
    try {
      if (pendingAction.kind === 'status') {
        const updated = await updateAdminUserStatus(
          accessToken,
          pendingAction.target.id,
          pendingAction.value,
          normalizedReason,
        );
        setUsers(current =>
          current.map(user =>
            user.id === updated.id ? { ...user, status: updated.status } : user,
          ),
        );
        setMessage(
          updated.status === 'BANNED'
            ? `Đã khóa tài khoản ${displayName(pendingAction.target)}.`
            : `Đã mở khóa tài khoản ${displayName(pendingAction.target)}.`,
        );
      } else {
        const updated = await updateAdminUserRole(
          accessToken,
          pendingAction.target.id,
          pendingAction.value,
          normalizedReason,
        );
        setUsers(current =>
          current.map(user =>
            user.id === updated.id ? { ...user, role: updated.role } : user,
          ),
        );
        setMessage(
          updated.role === 'ADMIN'
            ? `Đã cấp quyền quản trị cho ${displayName(pendingAction.target)}.`
            : `Đã gỡ quyền quản trị của ${displayName(pendingAction.target)}.`,
        );
      }
      setPendingAction(null);
      setReason('');
      Keyboard.dismiss();
    } catch (requestError) {
      setActionError(
        errorMessage(requestError, 'Không thể hoàn tất thao tác quản trị.'),
      );
    } finally {
      submittingRef.current = false;
      setSubmitting(false);
      setBusyUserId(null);
    }
  }

  function actionTitle(action: AdminAction) {
    if (action.kind === 'status') {
      return action.value === 'BANNED' ? 'Khóa tài khoản' : 'Mở khóa tài khoản';
    }
    return action.value === 'ADMIN'
      ? 'Cấp quyền quản trị'
      : 'Gỡ quyền quản trị';
  }

  function closeAction() {
    if (submitting) return;
    Keyboard.dismiss();
    setPendingAction(null);
    setReason('');
    setActionError(null);
  }

  function confirmCloseAction() {
    if (submitting) return;
    if (!reason.trim()) {
      closeAction();
      return;
    }

    Alert.alert(
      'Bỏ thao tác quản trị?',
      'Lý do đã nhập sẽ bị xóa nếu bạn hủy.',
      [
        { text: 'Tiếp tục nhập', style: 'cancel' },
        {
          text: 'Bỏ thao tác',
          style: 'destructive',
          onPress: closeAction,
        },
      ],
    );
  }

  function handleModalRequestClose() {
    if (submitting) return;
    if (Keyboard.isVisible() || keyboardVisibleRef.current) {
      Keyboard.dismiss();
      return;
    }
    confirmCloseAction();
  }

  const header = (
    <View style={styles.headerContent}>
      <View style={styles.headingRow}>
        <View style={styles.headingText}>
          <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
            Tìm tài khoản, quản lý quyền và xem lịch sử thay đổi.
          </Text>
        </View>
        <Pressable
          accessibilityLabel="Làm mới danh sách"
          accessibilityRole="button"
          accessibilityState={{ disabled: loading }}
          disabled={loading}
          onPress={() => setReloadVersion(value => value + 1)}
          style={({ pressed }) => [
            styles.refreshButton,
            { borderColor: colors.outline },
            pressed && styles.pressed,
            loading && styles.disabled,
          ]}
        >
          <Text style={[styles.refreshText, { color: colors.primary }]}>↻</Text>
        </Pressable>
      </View>

      <View style={[styles.tabs, { backgroundColor: colors.surface }]}>
        <TabButton
          colors={colors}
          label="Tài khoản"
          selected={tab === 'users'}
          onPress={() => setTab('users')}
        />
        <TabButton
          colors={colors}
          label="Lịch sử"
          selected={tab === 'audit'}
          onPress={() => setTab('audit')}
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
      {error && (tab === 'users' ? users.length > 0 : auditLogs.length > 0) ? (
        <Text
          accessibilityRole="alert"
          style={[styles.feedback, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : null}
      {!currentAdminIsKnown ? (
        <Text
          accessibilityRole="alert"
          style={[styles.feedback, { color: colors.error }]}
        >
          Không xác minh được tài khoản quản trị hiện tại. Các thay đổi tài
          khoản đã bị khóa.
        </Text>
      ) : null}

      {tab === 'users' ? (
        <View
          style={[
            styles.searchField,
            { backgroundColor: colors.surface, borderColor: colors.outline },
          ]}
        >
          <Glyph name="search" color={colors.textMuted} size={20} />
          <TextInput
            accessibilityLabel="Tìm theo tên hoặc email"
            autoCapitalize="none"
            autoCorrect={false}
            onChangeText={value => {
              searchInputRef.current = value;
              setSearchInput(value);
            }}
            onSubmitEditing={() => setSearch(searchInputRef.current.trim())}
            placeholder="Tên hoặc email"
            placeholderTextColor={colors.textMuted}
            returnKeyType="search"
            style={[styles.searchInput, { color: colors.text }]}
            value={searchInput}
          />
        </View>
      ) : null}
    </View>
  );

  const footer = (
    <View style={styles.footer}>
      {loading && (users.length > 0 || auditLogs.length > 0) ? (
        <ActivityIndicator color={colors.primary} />
      ) : null}
      {hasMore && !loading ? (
        <Pressable
          accessibilityLabel="Tải thêm"
          accessibilityRole="button"
          onPress={loadMore}
          style={({ pressed }) => [
            styles.loadMoreButton,
            { borderColor: colors.primary },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.loadMoreText, { color: colors.primary }]}>
            Tải thêm
          </Text>
        </Pressable>
      ) : null}
    </View>
  );

  const emptyState = (
    <View style={[styles.empty, cardSurface(colors)]}>
      {loading ? (
        <ActivityIndicator color={colors.primary} />
      ) : (
        <>
          <Text style={[styles.emptyTitle, { color: colors.text }]}>
            {error
              ? 'Chưa tải được danh sách'
              : tab === 'users'
              ? search
                ? 'Không tìm thấy tài khoản'
                : 'Chưa có tài khoản'
              : 'Chưa có lịch sử quản trị'}
          </Text>
          <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
            {error
              ? 'Kiểm tra kết nối rồi tải lại danh sách.'
              : tab === 'users'
              ? 'Thử tìm bằng tên hoặc email khác.'
              : 'Các thao tác khóa tài khoản và đổi quyền sẽ được ghi tại đây.'}
          </Text>
          {error ? (
            <Pressable
              accessibilityLabel="Tải lại danh sách quản trị"
              accessibilityRole="button"
              onPress={() => setReloadVersion(value => value + 1)}
              style={[styles.retryButton, { backgroundColor: colors.primary }]}
            >
              <Text style={[styles.retryText, { color: colors.onPrimary }]}>
                Tải lại
              </Text>
            </Pressable>
          ) : null}
        </>
      )}
    </View>
  );

  return (
    <View style={[styles.container, { backgroundColor: colors.background }]}>
      {tab === 'users' ? (
        <FlatList
          contentContainerStyle={styles.listContent}
          data={users}
          keyExtractor={item => String(item.id)}
          keyboardShouldPersistTaps="handled"
          ListEmptyComponent={emptyState}
          ListFooterComponent={footer}
          ListHeaderComponent={header}
          renderItem={({ item }) => {
            const isCurrentAdmin = item.id === currentAdminId;
            const locked = isBanned(item.status);
            const busy = busyUserId === item.id;
            const canChange =
              currentAdminIsKnown &&
              !isCurrentAdmin &&
              !busy &&
              !isDeleted(item.status);
            const canChangeRole =
              canChange && !locked && item.role.toUpperCase() !== 'DOCTOR';
            return (
              <UserCard
                colors={colors}
                user={item}
                isCurrentAdmin={isCurrentAdmin}
                isBusy={busy}
                canChangeStatus={canChange}
                canChangeRole={canChangeRole}
                onChangeStatus={() => openStatusAction(item)}
                onChangeRole={() => openRoleAction(item)}
              />
            );
          }}
          style={styles.list}
        />
      ) : (
        <FlatList
          contentContainerStyle={styles.listContent}
          data={auditLogs}
          keyExtractor={item => String(item.id)}
          ListEmptyComponent={emptyState}
          ListFooterComponent={footer}
          ListHeaderComponent={header}
          renderItem={({ item }) => <AuditCard colors={colors} item={item} />}
          style={styles.list}
        />
      )}

      <Modal
        animationType="fade"
        onRequestClose={handleModalRequestClose}
        transparent
        visible={pendingAction !== null}
      >
        <KeyboardAvoidingView behavior="padding" style={styles.modalKeyboard}>
          <SafeAreaView
            edges={['top', 'left', 'right']}
            style={styles.modalBackdrop}
          >
            <View
              style={[
                styles.modalCard,
                compactModal && styles.modalCardCompact,
                { backgroundColor: colors.surface },
              ]}
            >
              <Text
                accessibilityRole="header"
                style={[styles.modalTitle, { color: colors.text }]}
              >
                {pendingAction ? actionTitle(pendingAction) : ''}
              </Text>
              <ScrollView
                keyboardShouldPersistTaps="handled"
                style={styles.modalBody}
                contentContainerStyle={styles.modalBodyContent}
              >
                <Text
                  style={[
                    styles.modalDescription,
                    { color: colors.textSecondary },
                  ]}
                >
                  {pendingAction
                    ? `${displayName(pendingAction.target)} · ${
                        pendingAction.target.email
                      }`
                    : ''}
                </Text>
                <Text style={[styles.reasonLabel, { color: colors.text }]}>
                  Lý do thao tác <Text style={{ color: colors.error }}>*</Text>
                </Text>
                <TextInput
                  accessibilityLabel="Lý do thao tác bắt buộc"
                  accessibilityHint="Tối đa 500 ký tự. Lý do sẽ được lưu trong lịch sử quản trị."
                  editable={!submitting}
                  maxLength={500}
                  multiline
                  onChangeText={value => {
                    setReason(value);
                    setActionError(null);
                  }}
                  placeholder="Nhập lý do để lưu cùng lịch sử quản trị"
                  placeholderTextColor={colors.textMuted}
                  style={[
                    styles.reasonInput,
                    {
                      backgroundColor: colors.background,
                      borderColor: actionError ? colors.error : colors.outline,
                      color: colors.text,
                    },
                  ]}
                  textAlignVertical="top"
                  value={reason}
                />
                <Text style={[styles.reasonHint, { color: colors.textMuted }]}>
                  Bắt buộc · tối đa 500 ký tự
                </Text>
                {actionError ? (
                  <Text
                    accessibilityRole="alert"
                    style={[styles.feedback, { color: colors.error }]}
                  >
                    {actionError}
                  </Text>
                ) : null}
              </ScrollView>
              <View style={styles.modalActions}>
                <Pressable
                  accessibilityLabel="Hủy thao tác quản trị"
                  accessibilityRole="button"
                  disabled={submitting}
                  onPress={confirmCloseAction}
                  style={({ pressed }) => [
                    styles.modalSecondary,
                    { borderColor: colors.outline },
                    pressed && styles.pressed,
                    submitting && styles.disabled,
                  ]}
                >
                  <Text
                    style={[styles.buttonText, { color: colors.textSecondary }]}
                  >
                    Hủy
                  </Text>
                </Pressable>
                <Pressable
                  accessibilityLabel="Xác nhận thao tác quản trị"
                  accessibilityHint={
                    pendingAction
                      ? `${actionTitle(pendingAction)} · ${displayName(pendingAction.target)}`
                      : undefined
                  }
                  accessibilityRole="button"
                  accessibilityState={{
                    disabled:
                      submitting || !reason.trim() || !currentAdminIsKnown,
                  }}
                  disabled={
                    submitting || !reason.trim() || !currentAdminIsKnown
                  }
                  onPress={submitAction}
                  style={({ pressed }) => [
                    styles.modalPrimary,
                    { backgroundColor: colors.primary },
                    pressed && styles.pressed,
                    (submitting || !reason.trim() || !currentAdminIsKnown) &&
                      styles.disabled,
                  ]}
                >
                  {submitting ? (
                    <ActivityIndicator color={colors.onPrimary} />
                  ) : (
                    <Text
                      style={[styles.buttonText, { color: colors.onPrimary }]}
                    >
                      Xác nhận
                    </Text>
                  )}
                </Pressable>
              </View>
            </View>
          </SafeAreaView>
        </KeyboardAvoidingView>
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
      accessibilityLabel={`Tab ${label}`}
      accessibilityRole="tab"
      accessibilityState={{ selected }}
      onPress={onPress}
      style={styles.tabButton}
    >
      <Text
        style={[
          styles.tabText,
          { color: selected ? colors.primary : colors.textSecondary },
        ]}
      >
        {label}
      </Text>
      {selected ? (
        <View
          style={[styles.tabIndicator, { backgroundColor: colors.primary }]}
        />
      ) : null}
    </Pressable>
  );
}

function UserCard({
  colors,
  user,
  isCurrentAdmin,
  isBusy,
  canChangeStatus,
  canChangeRole,
  onChangeStatus,
  onChangeRole,
}: {
  colors: MediCareColors;
  user: AdminUserSummary;
  isCurrentAdmin: boolean;
  isBusy: boolean;
  canChangeStatus: boolean;
  canChangeRole: boolean;
  onChangeStatus: () => void;
  onChangeRole: () => void;
}) {
  const locked = isBanned(user.status);
  const deleted = isDeleted(user.status);
  const doctor = user.role.toUpperCase() === 'DOCTOR';
  return (
    <View style={[styles.card, cardSurface(colors)]}>
      <View style={styles.userHeader}>
        <View
          style={[
            styles.userAvatar,
            user.role.toUpperCase() === 'DOCTOR'
              ? styles.doctorAvatar
              : { backgroundColor: colors.primarySoft },
          ]}
        >
          <Text style={[styles.userAvatarText, { color: colors.primary }]}>
            {displayName(user).trim().charAt(0).toLocaleUpperCase('vi-VN') ||
              '?'}
          </Text>
        </View>
        <View style={styles.userIdentity}>
          <Text
            numberOfLines={2}
            style={[styles.userName, { color: colors.text }]}
          >
            {displayName(user)}
          </Text>
          <Text
            selectable
            style={[styles.userEmail, { color: colors.textSecondary }]}
          >
            {user.email}
          </Text>
        </View>
        {isBusy ? <ActivityIndicator color={colors.primary} /> : null}
      </View>
      <View style={styles.badgeRow}>
        <Badge
          colors={colors}
          label={roleLabel(user.role)}
          background={
            user.role.toUpperCase() === 'ADMIN'
              ? colors.primarySoft
              : colors.surfaceLow
          }
          foreground={
            user.role.toUpperCase() === 'ADMIN'
              ? colors.primary
              : colors.textSecondary
          }
        />
        <Badge
          colors={colors}
          label={statusLabel(user.status)}
          background={locked || deleted ? colors.errorSoft : colors.successSoft}
          foreground={locked || deleted ? colors.error : colors.success}
        />
        {isCurrentAdmin ? (
          <Badge
            colors={colors}
            label="Tài khoản hiện tại"
            background={colors.surfaceLow}
            foreground={colors.textSecondary}
          />
        ) : null}
      </View>
      {deleted ? (
        <Text style={[styles.guardHint, { color: colors.textMuted }]}>
          Tài khoản đã xóa, không thể khóa, mở khóa hay đổi quyền.
        </Text>
      ) : (
        <View style={styles.userActions}>
          <Pressable
            accessibilityLabel={`${
              locked ? 'Mở khóa' : 'Khóa'
            } tài khoản của ${displayName(user)}`}
            accessibilityRole="button"
            accessibilityState={{ disabled: !canChangeStatus }}
            disabled={!canChangeStatus}
            onPress={onChangeStatus}
            style={({ pressed }) => [
              styles.actionButton,
              {
                backgroundColor: locked ? colors.primary : colors.errorSoft,
                borderColor: locked ? colors.primary : colors.error,
              },
              pressed && styles.pressed,
              !canChangeStatus && styles.disabled,
            ]}
          >
            <Text
              style={[
                styles.actionText,
                { color: locked ? colors.onPrimary : colors.error },
              ]}
            >
              {locked ? 'Mở khóa' : 'Khóa tài khoản'}
            </Text>
          </Pressable>
          {doctor ? (
            <View
              style={[
                styles.actionButton,
                styles.actionDisabled,
                { borderColor: colors.outline },
              ]}
            >
              <Text style={[styles.actionText, { color: colors.textMuted }]}>
                Quyền bác sĩ qua eKYC
              </Text>
            </View>
          ) : (
            <Pressable
              accessibilityLabel={`${
                user.role.toUpperCase() === 'ADMIN' ? 'Gỡ' : 'Cấp'
              } quyền quản trị cho ${displayName(user)}`}
              accessibilityRole="button"
              accessibilityState={{ disabled: !canChangeRole }}
              disabled={!canChangeRole}
              onPress={onChangeRole}
              style={({ pressed }) => [
                styles.actionButton,
                { borderColor: colors.primary },
                pressed && styles.pressed,
                !canChangeRole && styles.disabled,
              ]}
            >
              <Text style={[styles.actionText, { color: colors.primary }]}>
                {user.role.toUpperCase() === 'ADMIN'
                  ? 'Gỡ quyền admin'
                  : 'Cấp quyền admin'}
              </Text>
            </Pressable>
          )}
        </View>
      )}
      {isCurrentAdmin ? (
        <Text style={[styles.guardHint, { color: colors.textMuted }]}>
          Không thể khóa hoặc hạ quyền tài khoản quản trị đang đăng nhập.
        </Text>
      ) : null}
    </View>
  );
}

function Badge({
  colors: _colors,
  label,
  background,
  foreground,
}: {
  colors: MediCareColors;
  label: string;
  background: string;
  foreground: string;
}) {
  return (
    <View style={[styles.badge, { backgroundColor: background }]}>
      <Text style={[styles.badgeText, { color: foreground }]}>{label}</Text>
    </View>
  );
}

function AuditCard({
  colors,
  item,
}: {
  colors: MediCareColors;
  item: AdminUserAuditLog;
}) {
  const target =
    item.targetUserName?.trim() || item.targetUserEmail || 'Người dùng';
  return (
    <View
      style={[
        styles.card,
        styles.auditCard,
        { backgroundColor: colors.surface },
      ]}
    >
      <View style={styles.auditHeader}>
        <Text style={[styles.auditTitle, { color: colors.primary }]}>
          {auditActionLabel(item.action)}
        </Text>
        <Text style={[styles.auditDate, { color: colors.textMuted }]}>
          {formatDate(item.createdAt)}
        </Text>
      </View>
      <Text style={[styles.auditTarget, { color: colors.text }]}>
        {target}
        {item.targetUserName && item.targetUserEmail
          ? ` · ${item.targetUserEmail}`
          : ''}
      </Text>
      <Text style={[styles.auditMeta, { color: colors.textSecondary }]}>
        Thực hiện bởi {item.actorName?.trim() || 'quản trị viên'}
      </Text>
      {(item.previousStatus || item.newStatus) &&
      item.previousStatus !== item.newStatus ? (
        <Text style={[styles.auditMeta, { color: colors.textSecondary }]}>
          Trạng thái: {auditValueLabel(item.previousStatus)} →{' '}
          {auditValueLabel(item.newStatus)}
        </Text>
      ) : null}
      {(item.previousRole || item.newRole) &&
      item.previousRole !== item.newRole ? (
        <Text style={[styles.auditMeta, { color: colors.textSecondary }]}>
          Quyền: {auditValueLabel(item.previousRole)} →{' '}
          {auditValueLabel(item.newRole)}
        </Text>
      ) : null}
      <Text style={[styles.auditReason, { color: colors.textSecondary }]}>
        Lý do: {item.reason?.trim() || 'Không có lý do'}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  list: { flex: 1 },
  listContent: {
    padding: spacing.lg,
    paddingBottom: spacing.xxl,
    gap: spacing.md,
  },
  headerContent: { gap: spacing.md, marginBottom: spacing.xs },
  headingRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  headingText: { flex: 1, minWidth: 0, gap: spacing.xxs },
  backButton: { width: 48, height: 48, justifyContent: 'center' },
  backText: { fontSize: 36, lineHeight: 40 },
  title: { ...typography.headline, flexShrink: 1 },
  subtitle: { ...typography.bodySmall, flexShrink: 1 },
  refreshButton: {
    width: 48,
    height: 48,
    borderWidth: 1,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  refreshText: { fontSize: 24, lineHeight: 28 },
  tabs: {
    flexDirection: 'row',
    borderRadius: radius.md,
    paddingHorizontal: spacing.xs,
  },
  tabButton: {
    minHeight: 48,
    flex: 1,
    minWidth: 0,
    alignItems: 'center',
    justifyContent: 'center',
    position: 'relative',
  },
  tabText: {
    ...typography.label,
    flexShrink: 1,
    width: '100%',
    textAlign: 'center',
  },
  tabIndicator: {
    position: 'absolute',
    bottom: 0,
    height: 3,
    left: spacing.sm,
    right: spacing.sm,
    borderTopLeftRadius: radius.pill,
    borderTopRightRadius: radius.pill,
  },
  feedback: typography.bodySmall,
  searchField: {
    minHeight: 52,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  searchInput: {
    flex: 1,
    minHeight: 52,
    ...typography.body,
  },
  card: {
    borderRadius: radius.lg,
    padding: spacing.md,
    gap: spacing.sm,
  },
  userHeader: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  userAvatar: {
    width: 44,
    height: 44,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  doctorAvatar: { backgroundColor: domainColors.communication.surface },
  userAvatarText: typography.title,
  userIdentity: { flex: 1, minWidth: 0, gap: 2 },
  userName: typography.section,
  userEmail: typography.bodySmall,
  badgeRow: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  badge: {
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
  },
  badgeText: { ...typography.bodySmall, fontWeight: '600' },
  userActions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.sm,
    marginTop: spacing.xs,
  },
  actionButton: {
    minHeight: 48,
    flexGrow: 1,
    flexBasis: 140,
    borderWidth: 1,
    borderRadius: radius.pill,
    justifyContent: 'center',
    alignItems: 'center',
    paddingHorizontal: spacing.md,
  },
  actionDisabled: { opacity: 0.6 },
  actionText: { ...typography.label, flexShrink: 1, textAlign: 'center' },
  guardHint: typography.bodySmall,
  auditCard: { gap: spacing.xs },
  auditHeader: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  auditTitle: typography.label,
  auditDate: typography.bodySmall,
  auditTarget: typography.section,
  auditMeta: typography.bodySmall,
  auditReason: { ...typography.bodySmall, marginTop: spacing.xxs },
  empty: { borderRadius: radius.lg, padding: spacing.lg, gap: spacing.sm },
  emptyTitle: typography.title,
  emptyText: typography.bodySmall,
  retryButton: {
    minHeight: 48,
    alignSelf: 'flex-start',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.lg,
    alignItems: 'center',
    justifyContent: 'center',
  },
  retryText: typography.label,
  footer: {
    alignItems: 'center',
    paddingVertical: spacing.md,
    gap: spacing.sm,
  },
  loadMoreButton: {
    minHeight: 48,
    minWidth: 160,
    borderWidth: 1,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  loadMoreText: typography.label,
  modalKeyboard: { flex: 1, backgroundColor: 'rgba(0, 20, 35, 0.48)' },
  modalBackdrop: {
    flex: 1,
    justifyContent: 'center',
    alignItems: 'center',
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.md,
  },
  modalCard: {
    width: '100%',
    maxWidth: 520,
    maxHeight: '100%',
    borderRadius: radius.lg,
    padding: spacing.lg,
    gap: spacing.sm,
  },
  modalCardCompact: { padding: spacing.md },
  modalBody: { flexShrink: 1 },
  modalBodyContent: { gap: spacing.sm, paddingVertical: spacing.xxs },
  modalTitle: typography.title,
  modalDescription: typography.bodySmall,
  reasonLabel: typography.label,
  reasonInput: {
    minHeight: 112,
    maxHeight: 180,
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    ...typography.body,
  },
  reasonHint: typography.bodySmall,
  modalActions: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    flexWrap: 'wrap',
    gap: spacing.sm,
  },
  modalSecondary: {
    minHeight: 48,
    minWidth: 112,
    borderWidth: 1,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  modalPrimary: {
    minHeight: 48,
    minWidth: 140,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  buttonText: typography.label,
  pressed: { opacity: 0.78 },
  disabled: { opacity: 0.5 },
});
