import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  approveAdminGroupRequest,
  getAdminGroupRequests,
  getGroupsForAdmin,
  rejectAdminGroupRequest,
  setAdminGroupFrozen,
  type GroupCreationRequest,
} from '../api/adminGroups';
import type { CommunityGroup } from '../api/community';
import { GroupGovernanceScreen } from './GroupGovernanceScreen';
import { ApiError } from '../api/http';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

type Mode = 'requests' | 'groups';
type PendingAction = {
  kind: 'reject' | 'freeze' | 'unfreeze';
  id: number;
  name: string;
};

export function AdminGroupsScreen({
  accessToken,
  colors,
  currentUserId,
  onBack,
}: {
  accessToken: string;
  colors: MediCareColors;
  currentUserId?: number;
  onBack: () => void;
}) {
  const [mode, setMode] = useState<Mode>('requests');
  const [requests, setRequests] = useState<GroupCreationRequest[]>([]);
  const [groups, setGroups] = useState<CommunityGroup[]>([]);
  const [governanceGroup, setGovernanceGroup] = useState<CommunityGroup | null>(
    null,
  );
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(false);
  const [actingId, setActingId] = useState<number | null>(null);
  const [pendingAction, setPendingAction] = useState<PendingAction | null>(
    null,
  );
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const scrollRef = useRef<React.ElementRef<typeof ScrollView>>(null);

  const load = useCallback(
    async (nextPage = 0, nextMode: Mode = mode) => {
      setLoading(true);
      setError(null);
      try {
        const result =
          nextMode === 'requests'
            ? await getAdminGroupRequests(accessToken, nextPage)
            : await getGroupsForAdmin(accessToken, nextPage);
        if (nextMode === 'requests') {
          const items = result.content as GroupCreationRequest[];
          setRequests(previous => (nextPage ? [...previous, ...items] : items));
        } else {
          const items = result.content as CommunityGroup[];
          setGroups(previous => (nextPage ? [...previous, ...items] : items));
        }
        setPage(nextPage);
        setHasMore(!result.last);
      } catch (cause) {
        setError(
          cause instanceof ApiError
            ? cause.message
            : 'Không tải được dữ liệu hội nhóm.',
        );
      } finally {
        setLoading(false);
      }
    },
    [accessToken, mode],
  );

  useEffect(() => {
    load(0, mode);
  }, [load, mode]);

  function selectMode(nextMode: Mode) {
    setPendingAction(null);
    setNotice(null);
    setMode(nextMode);
  }

  function beginReasonAction(action: PendingAction) {
    setPendingAction(action);
    setReason('');
    setError(null);
    requestAnimationFrame(() =>
      scrollRef.current?.scrollTo({ y: 0, animated: true }),
    );
  }

  function approve(request: GroupCreationRequest) {
    Alert.alert('Duyệt yêu cầu tạo nhóm?', request.name, [
      { text: 'Hủy', style: 'cancel' },
      {
        text: 'Duyệt',
        onPress: async () => {
          setActingId(request.id);
          setError(null);
          try {
            await approveAdminGroupRequest(accessToken, request.id);
            setNotice('Đã duyệt yêu cầu tạo nhóm.');
            await load(0, 'requests');
          } catch (cause) {
            setError(
              cause instanceof ApiError
                ? cause.message
                : 'Không thể duyệt yêu cầu.',
            );
          } finally {
            setActingId(null);
          }
        },
      },
    ]);
  }

  async function submitReason() {
    if (!pendingAction) return;
    const value = reason.trim();
    if (!value) {
      setError('Vui lòng nhập lý do.');
      return;
    }
    setActingId(pendingAction.id);
    setError(null);
    try {
      if (pendingAction.kind === 'reject') {
        await rejectAdminGroupRequest(accessToken, pendingAction.id, value);
      } else {
        await setAdminGroupFrozen(
          accessToken,
          pendingAction.id,
          pendingAction.kind === 'freeze',
          value,
        );
      }
      setNotice(
        pendingAction.kind === 'reject'
          ? 'Đã từ chối yêu cầu.'
          : pendingAction.kind === 'freeze'
          ? 'Đã tạm khóa nhóm.'
          : 'Đã mở khóa nhóm.',
      );
      const nextMode = pendingAction.kind === 'reject' ? 'requests' : 'groups';
      setPendingAction(null);
      setReason('');
      await load(0, nextMode);
    } catch (cause) {
      setError(
        cause instanceof ApiError
          ? cause.message
          : 'Không thể hoàn tất thao tác.',
      );
    } finally {
      setActingId(null);
    }
  }

  if (governanceGroup) {
    return (
      <GroupGovernanceScreen
        accessToken={accessToken}
        colors={colors}
        groupId={governanceGroup.id}
        groupName={governanceGroup.name}
        currentUserId={currentUserId}
        systemRole="ADMIN"
        onBack={() => setGovernanceGroup(null)}
        onLeft={() => setGovernanceGroup(null)}
      />
    );
  }

  return (
    <ScrollView
      ref={scrollRef}
      style={{ backgroundColor: colors.background }}
      contentContainerStyle={styles.content}
    >
      <View style={styles.header}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Quay lại quản trị"
          onPress={onBack}
          style={styles.back}
        >
          <Text style={[styles.link, { color: colors.primary }]}>
            ← Quay lại
          </Text>
        </Pressable>
        <Text style={[styles.title, { color: colors.text }]}>
          Quản lý hội nhóm
        </Text>
      </View>
      <View style={styles.tabs}>
        {(
          [
            ['requests', 'Yêu cầu tạo nhóm'],
            ['groups', 'Nhóm đang hoạt động'],
          ] as const
        ).map(([key, label]) => (
          <Pressable
            key={key}
            accessibilityRole="tab"
            accessibilityState={{ selected: mode === key }}
            accessibilityLabel={label}
            onPress={() => selectMode(key)}
            style={[
              styles.tab,
              {
                borderColor:
                  mode === key ? colors.primary : colors.surfaceMuted,
                backgroundColor:
                  mode === key ? colors.primarySoft : colors.surface,
              },
            ]}
          >
            <Text
              style={[
                styles.tabText,
                { color: mode === key ? colors.primaryStrong : colors.text },
              ]}
            >
              {label}
            </Text>
          </Pressable>
        ))}
      </View>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Làm mới hội nhóm"
        disabled={loading}
        onPress={() => load(0, mode)}
        style={styles.refresh}
      >
        <Text style={[styles.link, { color: colors.primary }]}>Làm mới</Text>
      </Pressable>
      {notice ? (
        <Text
          accessibilityRole="alert"
          style={[styles.feedback, { color: colors.primaryStrong }]}
        >
          {notice}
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
      {pendingAction ? (
        <View
          style={[
            styles.reasonCard,
            { backgroundColor: colors.surface, borderColor: colors.primary },
          ]}
        >
          <Text style={[styles.cardTitle, { color: colors.text }]}>
            {pendingAction.kind === 'reject'
              ? 'Từ chối'
              : pendingAction.kind === 'freeze'
              ? 'Tạm khóa'
              : 'Mở khóa'}
            : {pendingAction.name}
          </Text>
          <TextInput
            accessibilityLabel="Lý do xử lý hội nhóm"
            placeholder="Nhập lý do bắt buộc"
            placeholderTextColor={colors.textMuted}
            value={reason}
            onChangeText={setReason}
            multiline
            maxLength={500}
            style={[
              styles.reasonInput,
              { color: colors.text, borderColor: colors.surfaceMuted },
            ]}
          />
          <View style={styles.actions}>
            <Action
              label="Hủy"
              colors={colors}
              disabled={actingId !== null}
              onPress={() => setPendingAction(null)}
            />
            <Action
              label="Xác nhận"
              colors={colors}
              disabled={actingId !== null || !reason.trim()}
              onPress={submitReason}
            />
          </View>
        </View>
      ) : null}
      {loading && page === 0 ? (
        <ActivityIndicator color={colors.primary} />
      ) : null}

      {mode === 'requests'
        ? requests.map(item => (
            <View
              key={item.id}
              style={[
                styles.card,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.surfaceMuted,
                },
              ]}
            >
              <Text style={[styles.cardTitle, { color: colors.text }]}>
                {item.name}
              </Text>
              <Text style={[styles.body, { color: colors.textSecondary }]}>
                {item.shortDescription ||
                  item.detailedPurpose ||
                  'Chưa có mô tả'}
              </Text>
              <Text style={[styles.meta, { color: colors.textMuted }]}>
                Người gửi #{item.requesterId} ·{' '}
                {item.groupType || item.category || 'Hội nhóm'} ·{' '}
                {item.status === 'PENDING'
                  ? 'Chờ duyệt'
                  : item.status === 'APPROVED'
                  ? 'Đã duyệt'
                  : item.status === 'REJECTED'
                  ? 'Đã từ chối'
                  : item.status}
              </Text>
              {item.status === 'PENDING' ? (
                <View style={styles.actions}>
                  <Action
                    label="Duyệt"
                    colors={colors}
                    disabled={actingId !== null}
                    onPress={() => approve(item)}
                  />
                  <Action
                    label="Từ chối"
                    colors={colors}
                    disabled={actingId !== null}
                    onPress={() =>
                      beginReasonAction({
                        kind: 'reject',
                        id: item.id,
                        name: item.name,
                      })
                    }
                  />
                </View>
              ) : null}
            </View>
          ))
        : groups.map(item => (
            <View
              key={item.id}
              style={[
                styles.card,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.surfaceMuted,
                },
              ]}
            >
              <Text style={[styles.cardTitle, { color: colors.text }]}>
                {item.name}
              </Text>
              <Text style={[styles.body, { color: colors.textSecondary }]}>
                {item.description || 'Chưa có mô tả'}
              </Text>
              <Text style={[styles.meta, { color: colors.textMuted }]}>
                {item.memberCount} thành viên ·{' '}
                {item.isFrozen ? 'Đang khóa' : 'Đang hoạt động'}
              </Text>
              <View style={styles.actions}>
                <Action
                  label="Thành viên"
                  accessibilityLabel={`Thành viên ${item.name}`}
                  colors={colors}
                  disabled={actingId !== null}
                  onPress={() => setGovernanceGroup(item)}
                />
                <Action
                  label={item.isFrozen ? 'Mở khóa' : 'Tạm khóa'}
                  colors={colors}
                  disabled={actingId !== null}
                  onPress={() =>
                    beginReasonAction({
                      kind: item.isFrozen ? 'unfreeze' : 'freeze',
                      id: item.id,
                      name: item.name,
                    })
                  }
                />
              </View>
            </View>
          ))}
      {!loading &&
      (mode === 'requests' ? requests.length === 0 : groups.length === 0) ? (
        <Text style={[styles.empty, { color: colors.textSecondary }]}>
          {mode === 'requests'
            ? 'Chưa có yêu cầu tạo nhóm.'
            : 'Chưa có nhóm trong danh sách.'}
        </Text>
      ) : null}
      {hasMore ? (
        <Action
          label={loading ? 'Đang tải...' : 'Tải thêm'}
          colors={colors}
          disabled={loading}
          onPress={() => load(page + 1, mode)}
        />
      ) : null}
    </ScrollView>
  );
}

function Action({
  label,
  accessibilityLabel,
  colors,
  disabled,
  onPress,
}: {
  label: string;
  accessibilityLabel?: string;
  colors: MediCareColors;
  disabled: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel || label}
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      style={[
        styles.action,
        { borderColor: colors.primary },
        disabled && styles.disabled,
      ]}
    >
      <Text style={[styles.link, { color: colors.primary }]}>{label}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  content: {
    flexGrow: 1,
    padding: spacing.lg,
    paddingBottom: spacing.xl,
    gap: spacing.sm,
  },
  header: { gap: spacing.xs },
  back: { minHeight: 48, alignSelf: 'flex-start', justifyContent: 'center' },
  title: typography.title,
  link: typography.label,
  tabs: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  tab: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.sm,
    justifyContent: 'center',
  },
  tabText: typography.label,
  refresh: { minHeight: 48, alignSelf: 'flex-end', justifyContent: 'center' },
  feedback: typography.bodySmall,
  card: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.xs,
  },
  cardTitle: typography.section,
  body: typography.body,
  meta: typography.bodySmall,
  actions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.sm,
    marginTop: spacing.xs,
  },
  action: {
    minHeight: 48,
    minWidth: 88,
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    justifyContent: 'center',
    alignItems: 'center',
  },
  disabled: { opacity: 0.5 },
  empty: {
    ...typography.body,
    textAlign: 'center',
    paddingVertical: spacing.xl,
  },
  reasonCard: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
  reasonInput: {
    ...typography.body,
    minHeight: 88,
    borderWidth: 1,
    borderRadius: radius.sm,
    padding: spacing.sm,
    textAlignVertical: 'top',
  },
});
