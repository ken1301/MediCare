import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  createFamily,
  getFamilyDetail,
  getMyFamilies,
  getReceivedInvitations,
  handleFamilyInvitation,
  joinFamilyByCode,
  type FamilyDetail,
  type FamilyInvitation,
  type FamilyMember,
  type FamilySummary,
} from '../api/family';
import { ApiError } from '../api/http';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { IconTile } from '../ui/IconTile';

type FamilySection = 'members' | 'medicine' | 'chat';

export function FamilyScreen({
  colors,
  accessToken,
  activeFamilyId,
  onSelectFamilyId,
  onOpenChat,
  onOpenMedicine,
}: {
  colors: MediCareColors;
  accessToken: string;
  activeFamilyId?: number | null;
  onSelectFamilyId?: (familyId: number) => void;
  onOpenChat?: (family: { id: number; name: string }) => void;
  onOpenMedicine?: () => void;
}) {
  const [section, setSection] = useState<FamilySection>('members');
  const [families, setFamilies] = useState<FamilySummary[]>([]);
  const [invitations, setInvitations] = useState<FamilyInvitation[]>([]);
  const [selected, setSelected] = useState<FamilyDetail | null>(null);
  const [isLoading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [action, setAction] = useState<'create' | 'join' | null>(null);
  const [actionValue, setActionValue] = useState('');
  const [isSubmitting, setSubmitting] = useState(false);
  const selectionGeneration = useRef(0);

  const load = useCallback(async () => {
    const generation = ++selectionGeneration.current;
    setLoading(true);
    setError(null);
    setSelected(null);
    try {
      const [list, receivedInvitations] = await Promise.all([
        getMyFamilies(accessToken),
        getReceivedInvitations(accessToken),
      ]);
      if (generation !== selectionGeneration.current) return;
      setFamilies(list);
      setInvitations(
        receivedInvitations.filter(item => item.status === 'PENDING'),
      );
      const current =
        list.find(family => family.id === activeFamilyId) ?? list[0];
      const detail = current
        ? await getFamilyDetail(accessToken, current.id)
        : null;
      if (generation !== selectionGeneration.current) return;
      setSelected(detail);
    } catch (requestError) {
      if (generation !== selectionGeneration.current) return;
      setError(messageOf(requestError, 'Không thể tải thông tin gia đình.'));
    } finally {
      if (generation === selectionGeneration.current) setLoading(false);
    }
  }, [accessToken, activeFamilyId]);

  useEffect(() => {
    load();
    return () => {
      selectionGeneration.current += 1;
    };
  }, [load]);

  async function selectFamily(family: FamilySummary) {
    const generation = ++selectionGeneration.current;
    setLoading(true);
    setError(null);
    setSelected(null);
    try {
      const detail = await getFamilyDetail(accessToken, family.id);
      if (generation !== selectionGeneration.current) return;
      setSelected(detail);
      onSelectFamilyId?.(family.id);
    } catch (requestError) {
      if (generation !== selectionGeneration.current) return;
      setError(messageOf(requestError, 'Không thể tải gia đình.'));
    } finally {
      if (generation === selectionGeneration.current) setLoading(false);
    }
  }

  function openAction(next: 'create' | 'join') {
    setAction(next);
    setActionValue('');
    setError(null);
  }

  async function submitAction() {
    const value = actionValue.trim();
    if (!action || !value) {
      setError(
        action === 'create'
          ? 'Vui lòng nhập tên gia đình.'
          : 'Vui lòng nhập mã gia đình.',
      );
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      if (action === 'create') await createFamily(accessToken, value);
      else await joinFamilyByCode(accessToken, value);
      setAction(null);
      setActionValue('');
      await load();
    } catch (requestError) {
      setError(
        messageOf(
          requestError,
          action === 'create'
            ? 'Không thể tạo gia đình.'
            : 'Không thể tham gia gia đình.',
        ),
      );
    } finally {
      setSubmitting(false);
    }
  }

  async function respondToInvitation(
    invitation: FamilyInvitation,
    status: 'ACCEPTED' | 'REJECTED',
  ) {
    setError(null);
    try {
      await handleFamilyInvitation(accessToken, invitation.inviteId, status);
      setInvitations(current =>
        current.filter(item => item.inviteId !== invitation.inviteId),
      );
      if (status === 'ACCEPTED') await load();
    } catch (requestError) {
      setError(messageOf(requestError, 'Không thể xử lý lời mời gia đình.'));
    }
  }

  return (
    <View style={[styles.screen, { backgroundColor: colors.background }]}>
      <View style={[styles.tabs, { backgroundColor: colors.surface }]}>
        {(
          [
            ['members', 'Thành viên'],
            ['medicine', 'Tủ thuốc'],
            ['chat', 'Trò chuyện'],
          ] as const
        ).map(([key, label]) => (
          <Pressable
            key={key}
            accessibilityLabel={label}
            accessibilityRole="tab"
            accessibilityState={{ selected: section === key }}
            onPress={() => setSection(key)}
            style={styles.tab}
          >
            <Text
              style={[
                styles.tabLabel,
                { color: section === key ? colors.primary : colors.textMuted },
              ]}
            >
              {label}
            </Text>
            <View
              style={[
                styles.tabIndicator,
                { backgroundColor: colors.primary },
                section !== key && styles.transparentIndicator,
              ]}
            />
          </Pressable>
        ))}
      </View>

      <ScrollView contentContainerStyle={styles.content}>
        {section === 'members' ? (
          <MembersSection
            action={action}
            actionValue={actionValue}
            colors={colors}
            error={error}
            families={families}
            invitations={invitations}
            isLoading={isLoading}
            isSubmitting={isSubmitting}
            selected={selected}
            onActionValueChange={setActionValue}
            onCancelAction={() => setAction(null)}
            onOpenAction={openAction}
            onRespondInvitation={respondToInvitation}
            onSelectFamily={selectFamily}
            onSubmitAction={submitAction}
          />
        ) : section === 'medicine' ? (
          <View
            style={[styles.featureCard, { backgroundColor: colors.surface }]}
          >
            <IconTile domain="medication" icon="medicine" size="lg" />
            <Text style={[styles.featureTitle, { color: colors.text }]}>
              Tủ thuốc gia đình
            </Text>
            <Text style={[styles.featureText, { color: colors.textSecondary }]}>
              Quản lý thuốc và lịch uống của các thành viên.
            </Text>
            <Pressable
              accessibilityLabel="Mở tủ thuốc"
              accessibilityRole="button"
              onPress={onOpenMedicine}
              style={[
                styles.featureButton,
                { backgroundColor: colors.primary },
              ]}
            >
              <Text
                style={[styles.featureButtonText, { color: colors.onPrimary }]}
              >
                Mở tủ thuốc
              </Text>
            </Pressable>
          </View>
        ) : (
          <>
            <Text style={[styles.title, { color: colors.text }]}>
              Trò chuyện gia đình
            </Text>
            {families.map(family => (
              <Pressable
                key={family.id}
                accessibilityLabel={`Mở trò chuyện ${family.name}`}
                accessibilityRole="button"
                onPress={() =>
                  onOpenChat?.({ id: family.id, name: family.name })
                }
                style={[styles.chatCard, { backgroundColor: colors.surface }]}
              >
                <FamilyIcon colors={colors} />
                <View style={styles.flex}>
                  <Text style={[styles.familyName, { color: colors.text }]}>
                    {family.name}
                  </Text>
                  <Text
                    style={[
                      styles.memberCount,
                      { color: colors.textSecondary },
                    ]}
                  >
                    {family.memberCount} tài khoản
                  </Text>
                </View>
                <Glyph name="messages" color={colors.primary} size={24} />
              </Pressable>
            ))}
          </>
        )}
      </ScrollView>
    </View>
  );
}

function MembersSection({
  action,
  actionValue,
  colors,
  error,
  families,
  invitations,
  isLoading,
  isSubmitting,
  selected,
  onActionValueChange,
  onCancelAction,
  onOpenAction,
  onRespondInvitation,
  onSelectFamily,
  onSubmitAction,
}: {
  action: 'create' | 'join' | null;
  actionValue: string;
  colors: MediCareColors;
  error: string | null;
  families: FamilySummary[];
  invitations: FamilyInvitation[];
  isLoading: boolean;
  isSubmitting: boolean;
  selected: FamilyDetail | null;
  onActionValueChange: (value: string) => void;
  onCancelAction: () => void;
  onOpenAction: (action: 'create' | 'join') => void;
  onRespondInvitation: (
    invitation: FamilyInvitation,
    status: 'ACCEPTED' | 'REJECTED',
  ) => void;
  onSelectFamily: (family: FamilySummary) => void;
  onSubmitAction: () => void;
}) {
  return (
    <>
      <View style={styles.pageHeader}>
        <Text style={[styles.title, { color: colors.text }]}>Gia đình</Text>
        <Pressable
          accessibilityLabel="Tạo gia đình"
          accessibilityRole="button"
          onPress={() => onOpenAction('create')}
          style={[styles.addButton, { backgroundColor: colors.primary }]}
        >
          <Text style={[styles.addButtonText, { color: colors.onPrimary }]}>
            +
          </Text>
          <Text accessibilityElementsHidden style={styles.hiddenLabel}>
            Tạo gia đình
          </Text>
        </Pressable>
      </View>
      {error ? (
        <Text style={[styles.error, { color: colors.error }]}>{error}</Text>
      ) : null}
      {action ? (
        <View style={[styles.actionCard, { backgroundColor: colors.surface }]}>
          <Text style={[styles.actionTitle, { color: colors.text }]}>
            {action === 'create' ? 'Tạo gia đình mới' : 'Tham gia bằng mã'}
          </Text>
          <TextInput
            accessibilityLabel={
              action === 'create' ? 'Tên gia đình' : 'Mã gia đình'
            }
            autoCapitalize={action === 'join' ? 'characters' : 'sentences'}
            onChangeText={onActionValueChange}
            placeholder={
              action === 'create'
                ? 'Ví dụ: Gia đình Nguyễn'
                : 'Nhập mã gia đình'
            }
            placeholderTextColor={colors.textMuted}
            style={[
              styles.actionInput,
              { borderColor: colors.outline, color: colors.text },
            ]}
            value={actionValue}
          />
          <View style={styles.actionFooter}>
            <Pressable
              accessibilityLabel="Hủy thao tác gia đình"
              accessibilityRole="button"
              onPress={onCancelAction}
            >
              <Text
                style={[styles.cancelText, { color: colors.textSecondary }]}
              >
                Hủy
              </Text>
            </Pressable>
            <Pressable
              accessibilityLabel="Xác nhận thao tác gia đình"
              accessibilityRole="button"
              disabled={isSubmitting}
              onPress={onSubmitAction}
              style={[
                styles.submitButton,
                { backgroundColor: colors.primary },
                isSubmitting && styles.disabled,
              ]}
            >
              {isSubmitting ? (
                <ActivityIndicator color={colors.onPrimary} />
              ) : (
                <Text style={[styles.submitText, { color: colors.onPrimary }]}>
                  Xác nhận
                </Text>
              )}
            </Pressable>
          </View>
        </View>
      ) : null}
      {invitations.length ? (
        <View
          style={[styles.invitationCard, { backgroundColor: colors.surface }]}
        >
          <Text style={[styles.sectionTitle, { color: colors.text }]}>
            Lời mời gia đình
          </Text>
          {invitations.map(invitation => (
            <View key={invitation.inviteId} style={styles.invitationRow}>
              <View style={styles.flex}>
                <Text style={[styles.memberName, { color: colors.text }]}>
                  {invitation.name}
                </Text>
                <Text style={[styles.memberRole, { color: colors.textMuted }]}>
                  Từ {invitation.senderEmail || 'thành viên gia đình'}
                </Text>
              </View>
              <Pressable
                accessibilityLabel={`Từ chối lời mời ${invitation.name}`}
                accessibilityRole="button"
                onPress={() => onRespondInvitation(invitation, 'REJECTED')}
              >
                <Text
                  style={[styles.invitationAction, { color: colors.error }]}
                >
                  Từ chối
                </Text>
              </Pressable>
              <Pressable
                accessibilityLabel={`Chấp nhận lời mời ${invitation.name}`}
                accessibilityRole="button"
                onPress={() => onRespondInvitation(invitation, 'ACCEPTED')}
                style={[
                  styles.acceptButton,
                  { backgroundColor: colors.primary },
                ]}
              >
                <Text
                  style={[styles.invitationAction, { color: colors.onPrimary }]}
                >
                  Nhận
                </Text>
              </Pressable>
            </View>
          ))}
        </View>
      ) : null}
      <Text style={[styles.overline, { color: colors.textSecondary }]}>
        Đang tham gia
      </Text>
      {isLoading && families.length === 0 ? (
        <ActivityIndicator color={colors.primary} style={styles.loader} />
      ) : null}
      {families.map(family => {
        const isSelected = family.id === selected?.id;
        return (
          <Pressable
            key={family.id}
            accessibilityLabel={`Chọn gia đình ${family.name}`}
            accessibilityRole="radio"
            accessibilityState={{ selected: isSelected }}
            onPress={() => onSelectFamily(family)}
            style={({ pressed }) => [
              styles.familyCard,
              {
                backgroundColor: isSelected
                  ? colors.primarySoft
                  : colors.surface,
                borderColor: isSelected ? colors.primary : colors.surfaceMuted,
              },
              pressed && styles.pressed,
            ]}
          >
            <View
              style={[
                styles.familyIcon,
                {
                  backgroundColor: isSelected
                    ? colors.primary
                    : colors.primarySoft,
                },
              ]}
            >
              <Glyph
                name="home"
                color={isSelected ? colors.onPrimary : colors.primary}
                size={28}
              />
            </View>
            <View style={styles.flex}>
              <Text
                style={[
                  styles.familyName,
                  { color: isSelected ? colors.primary : colors.text },
                ]}
              >
                {family.name}
              </Text>
              <Text
                style={[styles.memberCount, { color: colors.textSecondary }]}
              >
                {family.memberCount} tài khoản
              </Text>
            </View>
            <View style={styles.familyRoleBlock}>
              <Text
                style={[
                  styles.familyRole,
                  { color: isSelected ? colors.primary : colors.textSecondary },
                ]}
              >
                {family.myRole === 'OWNER' ? 'Chủ hộ' : 'Thành viên'}
              </Text>
              <Text
                style={[
                  styles.chevron,
                  { color: isSelected ? colors.primary : colors.outline },
                ]}
              >
                {isSelected ? '✓' : '›'}
              </Text>
            </View>
          </Pressable>
        );
      })}
      {isLoading && families.length > 0 ? (
        <ActivityIndicator
          accessibilityLabel="Đang tải thành viên gia đình"
          color={colors.primary}
          style={styles.loader}
        />
      ) : null}
      {selected ? (
        <View style={styles.membersSection}>
          <View style={styles.membersHeading}>
            <Text style={[styles.sectionTitle, { color: colors.text }]}>
              Thành viên của {selected.name}
            </Text>
            <Text style={[styles.memberCount, { color: colors.textSecondary }]}>
              {selected.members.length} người
            </Text>
          </View>
          {selected.members.length === 0 ? (
            <View
              style={[styles.emptyCard, { backgroundColor: colors.surface }]}
            >
              <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
                Chưa có thành viên để hiển thị.
              </Text>
            </View>
          ) : (
            selected.members.map((member, index) => (
              <MemberCard
                key={
                  member.id != null
                    ? `membership-${member.id}`
                    : member.profileId != null
                    ? `profile-${member.profileId}`
                    : `member-${index}`
                }
                member={member}
                colors={colors}
                showAccount={
                  selected.members.filter(
                    candidate =>
                      candidate.fullName.trim().toLocaleLowerCase('vi') ===
                      member.fullName.trim().toLocaleLowerCase('vi'),
                  ).length > 1
                }
              />
            ))
          )}
        </View>
      ) : null}
      {!isLoading && families.length === 0 ? (
        <View style={[styles.emptyCard, { backgroundColor: colors.surface }]}>
          <Text style={[styles.emptyTitle, { color: colors.text }]}>
            Chưa có gia đình
          </Text>
          <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
            Tạo hoặc tham gia một gia đình để quản lý sức khỏe cùng nhau.
          </Text>
        </View>
      ) : null}
      <Pressable
        accessibilityLabel="Thêm gia đình"
        accessibilityRole="button"
        onPress={() => onOpenAction('join')}
        style={[styles.joinButton, { borderColor: colors.surfaceMuted }]}
      >
        <Text style={[styles.joinButtonText, { color: colors.primary }]}>
          ⊕ Thêm gia đình
        </Text>
      </Pressable>
    </>
  );
}

function MemberCard({
  member,
  colors,
  showAccount,
}: {
  member: FamilyMember;
  colors: MediCareColors;
  showAccount: boolean;
}) {
  const profileStatus = member.profileId
    ? member.isEditable
      ? 'Có thể xem và chỉnh sửa hồ sơ'
      : 'Có thể xem hồ sơ'
    : 'Chưa có hồ sơ có thể xem';
  const accountHint = showAccount ? maskedAccount(member.user?.email) : null;
  return (
    <View
      accessible
      accessibilityLabel={`${member.fullName}, ${familyRoleLabel(
        member.role,
      )}, ${profileStatus}${accountHint ? `, ${accountHint}` : ''}`}
      style={[styles.memberCard, { backgroundColor: colors.surface }]}
    >
      <View
        style={[styles.memberAvatar, { backgroundColor: colors.primarySoft }]}
      >
        <Glyph name="profile" color={colors.primary} size={24} />
      </View>
      <View style={styles.flex}>
        <Text style={[styles.memberName, { color: colors.text }]}>
          {member.fullName}
        </Text>
        <Text style={[styles.memberRole, { color: colors.textSecondary }]}>
          {familyRoleLabel(member.role)}
          {member.isChild ? ' · Trẻ em' : ''}
        </Text>
        {accountHint ? (
          <Text style={[styles.memberAccount, { color: colors.textMuted }]}>
            {accountHint}
          </Text>
        ) : null}
        <Text style={[styles.memberStatus, { color: colors.textSecondary }]}>
          {profileStatus}
        </Text>
      </View>
    </View>
  );
}

function maskedAccount(email?: string) {
  if (!email) return null;
  const at = email.lastIndexOf('@');
  if (at < 1) return null;
  const local = email.slice(0, at);
  const domain = email.slice(at + 1);
  if (!domain) return null;
  const suffix = local.length > 4 ? local.slice(-2) : '';
  return `${local.slice(0, 2)}…${suffix}@${domain}`;
}

function familyRoleLabel(role: string) {
  switch (role) {
    case 'OWNER':
      return 'Chủ hộ';
    case 'ADMIN':
      return 'Quản trị gia đình';
    case 'FATHER':
      return 'Bố';
    case 'MOTHER':
      return 'Mẹ';
    case 'OLDER_BROTHER':
      return 'Anh trai';
    case 'OLDER_SISTER':
      return 'Chị gái';
    case 'YOUNGER':
      return 'Em';
    default:
      return 'Thành viên';
  }
}

function FamilyIcon({ colors }: { colors: MediCareColors }) {
  return (
    <View style={[styles.familyIcon, { backgroundColor: colors.primarySoft }]}>
      <Glyph name="family" color={colors.primary} size={26} />
    </View>
  );
}

function messageOf(error: unknown, fallback: string) {
  return error instanceof ApiError ? error.message : fallback;
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  tabs: { flexDirection: 'row', minHeight: 50 },
  tab: { flex: 1, alignItems: 'center', justifyContent: 'flex-end' },
  tabLabel: { ...typography.label, paddingBottom: 10 },
  tabIndicator: { height: 3, alignSelf: 'stretch' },
  transparentIndicator: { backgroundColor: 'transparent' },
  hiddenLabel: { position: 'absolute', width: 1, height: 1, opacity: 0 },
  content: { padding: 16, paddingBottom: spacing.xxl, gap: 14 },
  pageHeader: {
    minHeight: 66,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  title: { ...typography.section, fontSize: 20, lineHeight: 27 },
  addButton: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  addButtonText: { fontSize: 32, lineHeight: 36, fontWeight: '300' },
  error: typography.bodySmall,
  actionCard: { borderRadius: radius.md, padding: spacing.md, gap: spacing.sm },
  actionTitle: typography.title,
  actionInput: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.sm,
    fontSize: 15,
  },
  actionFooter: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    alignItems: 'center',
    gap: spacing.lg,
  },
  cancelText: typography.label,
  submitButton: {
    minWidth: 96,
    minHeight: 44,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  submitText: typography.label,
  disabled: { opacity: 0.6 },
  invitationCard: {
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
  invitationRow: {
    minHeight: 56,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  invitationAction: typography.bodySmall,
  acceptButton: {
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
  },
  overline: { ...typography.label, marginTop: 6 },
  loader: { marginVertical: spacing.xl },
  familyCard: {
    minHeight: 86,
    borderRadius: 20,
    borderWidth: 1.5,
    padding: 14,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 14,
  },
  familyIcon: {
    width: 54,
    height: 54,
    borderRadius: 18,
    alignItems: 'center',
    justifyContent: 'center',
  },
  flex: { flex: 1 },
  familyName: typography.section,
  memberCount: typography.bodySmall,
  familyRoleBlock: { alignItems: 'flex-end', gap: 8 },
  familyRole: typography.bodySmall,
  chevron: { fontSize: 24, lineHeight: 26 },
  sectionTitle: typography.title,
  memberName: typography.label,
  memberRole: typography.bodySmall,
  memberAccount: typography.bodySmall,
  memberStatus: { ...typography.bodySmall, marginTop: spacing.xs },
  membersSection: { gap: spacing.sm, marginTop: spacing.md },
  membersHeading: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'baseline',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  memberCard: {
    borderRadius: radius.md,
    padding: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
  },
  memberAvatar: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  joinButton: {
    minHeight: 56,
    borderRadius: 18,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  joinButtonText: typography.label,
  featureCard: {
    marginTop: 54,
    borderRadius: radius.md,
    padding: 28,
    alignItems: 'center',
    gap: 12,
  },
  featureTitle: typography.title,
  featureText: { ...typography.bodySmall, textAlign: 'center' },
  featureButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    paddingHorizontal: 28,
    alignItems: 'center',
    justifyContent: 'center',
    marginTop: 6,
  },
  featureButtonText: typography.label,
  chatCard: {
    minHeight: 84,
    borderRadius: radius.md,
    padding: 14,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 14,
  },
  emptyCard: { borderRadius: radius.md, padding: spacing.xl },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, marginTop: spacing.sm },
  pressed: { opacity: 0.78 },
});
