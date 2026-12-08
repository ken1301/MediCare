import React, { useCallback, useEffect, useState } from 'react';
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
  getGroupAudit,
  getGroupMembers,
  leaveGroup,
  removeGroupMember,
  updateGroupRole,
  type GroupAudit,
  type GroupMember,
} from '../api/groupGovernance';
import type { CommunityGroupRole } from '../api/community';
import { ApiError } from '../api/http';
import { Glyph } from '../ui/Glyph';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

type Pending = {
  type: 'role' | 'remove';
  member: GroupMember;
  nextRole?: CommunityGroupRole;
};

export function GroupGovernanceScreen({
  accessToken,
  colors,
  groupId,
  groupName,
  currentUserId,
  groupRole,
  systemRole,
  onBack,
  onLeft,
}: {
  accessToken: string;
  colors: MediCareColors;
  groupId: number;
  groupName: string;
  currentUserId?: number;
  groupRole?: CommunityGroupRole | null;
  systemRole: string;
  onBack: () => void;
  onLeft: () => void;
}) {
  const [members, setMembers] = useState<GroupMember[]>([]);
  const [memberPage, setMemberPage] = useState(0);
  const [moreMembers, setMoreMembers] = useState(false);
  const [audit, setAudit] = useState<GroupAudit[]>([]);
  const [auditPage, setAuditPage] = useState(0);
  const [moreAudit, setMoreAudit] = useState(false);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [pending, setPending] = useState<Pending | null>(null);
  const [reason, setReason] = useState('');
  const canManage = systemRole === 'ADMIN' || groupRole === 'HOST';
  const canAudit = canManage;

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [memberResult, auditResult] = await Promise.all([
        getGroupMembers(accessToken, groupId),
        canAudit ? getGroupAudit(accessToken, groupId) : Promise.resolve(null),
      ]);
      setMembers(memberResult.content);
      setMemberPage(0);
      setMoreMembers(!memberResult.last);
      if (auditResult) {
        setAudit(auditResult.content);
        setAuditPage(0);
        setMoreAudit(!auditResult.last);
      }
    } catch (cause) {
      setError(messageOf(cause, 'Không thể tải quản trị nhóm.'));
    } finally {
      setLoading(false);
    }
  }, [accessToken, groupId, canAudit]);
  useEffect(() => {
    load();
  }, [load]);

  async function more(kind: 'members' | 'audit') {
    if (loading) return;
    setLoading(true);
    try {
      if (kind === 'members') {
        const next = memberPage + 1;
        const data = await getGroupMembers(accessToken, groupId, next);
        setMembers(current => [...current, ...data.content]);
        setMemberPage(next);
        setMoreMembers(!data.last);
      } else {
        const next = auditPage + 1;
        const data = await getGroupAudit(accessToken, groupId, next);
        setAudit(current => [...current, ...data.content]);
        setAuditPage(next);
        setMoreAudit(!data.last);
      }
    } catch (cause) {
      setError(messageOf(cause, 'Không thể tải thêm dữ liệu nhóm.'));
    } finally {
      setLoading(false);
    }
  }

  async function submit() {
    if (!canManage || !pending || !reason.trim() || busy) return;
    setBusy(true);
    setError(null);
    try {
      if (pending.type === 'role')
        await updateGroupRole(
          accessToken,
          groupId,
          pending.member.userId,
          pending.nextRole!,
          reason.trim(),
        );
      else
        await removeGroupMember(
          accessToken,
          groupId,
          pending.member.userId,
          reason.trim(),
        );
      setPending(null);
      setReason('');
      setNotice('Đã cập nhật thành viên.');
      await load();
    } catch (cause) {
      setError(messageOf(cause, 'Không thể cập nhật thành viên.'));
    } finally {
      setBusy(false);
    }
  }

  function confirmLeave() {
    Alert.alert(
      'Rời nhóm?',
      'Bạn sẽ không còn xem được nội dung riêng của nhóm.',
      [
        { text: 'Quay lại', style: 'cancel' },
        {
          text: 'Rời nhóm',
          style: 'destructive',
          onPress: async () => {
            setBusy(true);
            setError(null);
            try {
              await leaveGroup(accessToken, groupId);
              onLeft();
            } catch (cause) {
              setError(messageOf(cause, 'Không thể rời nhóm.'));
            } finally {
              setBusy(false);
            }
          },
        },
      ],
    );
  }

  return (
    <ScrollView
      keyboardShouldPersistTaps="handled"
      style={{ backgroundColor: colors.background }}
      contentContainerStyle={styles.content}
    >
      <View style={styles.header}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Quay lại nhóm"
          onPress={onBack}
          style={styles.headerAction}
        >
          <Glyph name="arrowLeft" color={colors.primary} size={22} />
        </Pressable>
        <Text
          style={[styles.title, styles.headerTitle, { color: colors.text }]}
        >
          {groupName}
        </Text>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Làm mới thành viên"
          accessibilityState={{ disabled: loading || busy }}
          disabled={loading || busy}
          onPress={load}
          style={styles.headerAction}
        >
          <Text
            allowFontScaling={false}
            style={[styles.refresh, { color: colors.primary }]}
          >
            ↻
          </Text>
        </Pressable>
      </View>
      <Text style={[styles.body, { color: colors.textSecondary }]}>
        Thành viên và lịch sử quản trị nhóm
      </Text>
      {notice ? (
        <Text
          accessibilityRole="alert"
          style={[styles.body, { color: colors.primary }]}
        >
          {notice}
        </Text>
      ) : null}
      {error ? (
        <Text
          accessibilityRole="alert"
          style={[styles.body, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : null}
      {loading && !members.length ? (
        <ActivityIndicator color={colors.primary} />
      ) : null}
      <Text style={[styles.section, { color: colors.text }]}>
        Thành viên ({members.length}
        {moreMembers ? '+' : ''})
      </Text>
      {members.map(member => (
        <View
          key={member.userId}
          style={[
            styles.card,
            {
              backgroundColor: colors.surface,
              borderColor: colors.border,
            },
          ]}
        >
          <Text style={[styles.label, { color: colors.text }]}>
            {member.fullName || member.email || `#${member.userId}`}
          </Text>
          <Text style={[styles.body, { color: colors.textSecondary }]}>
            {member.role === 'HOST'
              ? 'Trưởng nhóm'
              : member.role === 'MODERATOR'
              ? 'Điều hành'
              : 'Thành viên'}
          </Text>
          {canManage &&
          member.userId !== currentUserId &&
          (systemRole === 'ADMIN' || member.role !== 'HOST') ? (
            <View style={styles.row}>
              <Button
                label={`Đổi vai trò ${member.fullName}`}
                colors={colors}
                onPress={() => {
                  setPending({
                    type: 'role',
                    member,
                    nextRole:
                      member.role === 'MODERATOR' ? 'MEMBER' : 'MODERATOR',
                  });
                  setReason('');
                }}
                disabled={busy}
              />
              <Button
                label={`Gỡ ${member.fullName} khỏi nhóm`}
                colors={colors}
                onPress={() => {
                  setPending({ type: 'remove', member });
                  setReason('');
                }}
                disabled={busy}
              />
            </View>
          ) : null}
        </View>
      ))}
      {moreMembers ? (
        <Button
          label="Tải thêm thành viên"
          colors={colors}
          onPress={() => more('members')}
          disabled={loading}
        />
      ) : null}
      {pending ? (
        <View
          style={[
            styles.card,
            { backgroundColor: colors.surface, borderColor: colors.primary },
          ]}
        >
          <Text style={[styles.section, { color: colors.text }]}>
            {pending.type === 'role'
              ? `Đổi thành ${
                  pending.nextRole === 'MODERATOR' ? 'Điều hành' : 'Thành viên'
                }: ${pending.member.fullName}`
              : `Gỡ ${pending.member.fullName}`}
          </Text>
          {pending.type === 'role' ? (
            <View style={styles.row}>
              {(
                [
                  'MEMBER',
                  'MODERATOR',
                  ...(systemRole === 'ADMIN' ? ['HOST'] : []),
                ] as CommunityGroupRole[]
              )
                .filter(next => next !== pending.member.role)
                .map(next => (
                  <Pressable
                    key={next}
                    accessibilityRole="radio"
                    accessibilityLabel={`Đặt vai trò ${next}`}
                    accessibilityState={{ selected: pending.nextRole === next }}
                    onPress={() =>
                      setPending(current =>
                        current ? { ...current, nextRole: next } : current,
                      )
                    }
                    style={[
                      styles.button,
                      {
                        borderColor:
                          pending.nextRole === next
                            ? colors.primary
                            : colors.surfaceMuted,
                        backgroundColor:
                          pending.nextRole === next
                            ? colors.primarySoft
                            : colors.surface,
                      },
                    ]}
                  >
                    <Text style={[styles.label, { color: colors.text }]}>
                      {next === 'HOST'
                        ? 'Trưởng nhóm'
                        : next === 'MODERATOR'
                        ? 'Điều hành'
                        : 'Thành viên'}
                    </Text>
                  </Pressable>
                ))}
            </View>
          ) : null}
          <TextInput
            accessibilityLabel="Lý do quản trị nhóm"
            placeholder="Nhập lý do bắt buộc"
            placeholderTextColor={colors.textMuted}
            value={reason}
            onChangeText={setReason}
            multiline
            maxLength={500}
            style={[
              styles.input,
              { color: colors.text, borderColor: colors.border },
            ]}
          />
          <View style={styles.row}>
            <Button
              label="Hủy thao tác nhóm"
              colors={colors}
              onPress={() => setPending(null)}
              disabled={busy}
            />
            <Button
              label="Xác nhận quản trị nhóm"
              colors={colors}
              onPress={submit}
              disabled={busy || !reason.trim()}
            />
          </View>
        </View>
      ) : null}
      {canAudit ? (
        <>
          <Text style={[styles.section, { color: colors.text }]}>
            Nhật ký quản trị
          </Text>
          {audit.map(item => (
            <View
              key={item.id}
              style={[
                styles.card,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.border,
                },
              ]}
            >
              <Text style={[styles.label, { color: colors.text }]}>
                {item.action}
              </Text>
              <Text style={[styles.body, { color: colors.textSecondary }]}>
                {item.actorName || 'ADMIN'}
                {item.targetUserName ? ` · ${item.targetUserName}` : ''}
              </Text>
              {item.note ? (
                <Text style={[styles.body, { color: colors.text }]}>
                  {item.note}
                </Text>
              ) : null}
            </View>
          ))}
          {moreAudit ? (
            <Button
              label="Tải thêm nhật ký"
              colors={colors}
              onPress={() => more('audit')}
              disabled={loading}
            />
          ) : null}
        </>
      ) : null}
      {systemRole !== 'ADMIN' && groupRole !== 'HOST' ? (
        <Button
          label="Rời nhóm cộng đồng"
          colors={colors}
          onPress={confirmLeave}
          disabled={busy}
        />
      ) : null}
    </ScrollView>
  );
}

function Button({
  label,
  colors,
  onPress,
  disabled = false,
}: {
  label: string;
  colors: MediCareColors;
  onPress: () => void;
  disabled?: boolean;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      style={[
        styles.button,
        { borderColor: colors.primary },
        disabled && styles.disabled,
      ]}
    >
      <Text style={[styles.label, { color: colors.primary }]}>{label}</Text>
    </Pressable>
  );
}
function messageOf(cause: unknown, fallback: string) {
  return cause instanceof ApiError ? cause.message : fallback;
}
const styles = StyleSheet.create({
  content: {
    flexGrow: 1,
    padding: spacing.lg,
    paddingBottom: spacing.xl,
    gap: spacing.md,
  },
  title: typography.headline,
  header: { flexDirection: 'row', alignItems: 'center', gap: spacing.xs },
  headerTitle: { flex: 1, minWidth: 0 },
  headerAction: {
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  refresh: { fontSize: 28, lineHeight: 32 },
  section: typography.section,
  label: typography.label,
  body: typography.bodySmall,
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  card: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
  input: {
    ...typography.body,
    borderWidth: 1,
    borderRadius: radius.sm,
    minHeight: 80,
    textAlignVertical: 'top',
    padding: spacing.sm,
  },
  button: {
    minHeight: 48,
    alignSelf: 'flex-start',
    justifyContent: 'center',
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
  },
  disabled: { opacity: 0.5 },
});
