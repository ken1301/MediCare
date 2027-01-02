import React, { useCallback, useEffect, useRef, useState } from 'react';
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
  createFamily,
  getFamilyDetail,
  getMyFamilies,
  getReceivedInvitations,
  handleFamilyInvitation,
  joinFamilyByCode,
  joinFamilyByQr,
  type FamilyDetail,
  type FamilyInvitation,
  type FamilyMember,
  type FamilySummary,
} from '../api/family';
import { ApiError } from '../api/http';
import { getHealthProfileById } from '../api/healthProfile';
import {
  selectionFromFamilyMember,
  type SelectedCareProfile,
} from '../navigation/careProfile';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { IconTile } from '../ui/IconTile';
import { pickImageDocument } from '../native/documentPicker';
import { FamilyManagementScreen } from './FamilyManagementScreen';
import { AVATAR_TEXT_MAX_SCALE } from '../ui/a11y';

type FamilySection = 'members' | 'medicine' | 'chat';

export function FamilyScreen({
  colors,
  accessToken,
  activeFamilyId,
  selectedCareProfileId,
  sessionUserId,
  onSelectFamilyId,
  onSelectCareProfile,
  onOpenChat,
  onOpenMedicine,
  initialAction = null,
}: {
  colors: MediCareColors;
  accessToken: string;
  activeFamilyId?: number | null;
  selectedCareProfileId?: number | null;
  sessionUserId?: number;
  onSelectFamilyId?: (familyId: number | null) => void;
  onSelectCareProfile?: (selection: SelectedCareProfile) => void;
  onOpenChat?: (family: { id: number; name: string }) => void;
  onOpenMedicine?: () => void;
  /** Opens straight into the create or join form. */
  initialAction?: 'create' | 'join' | null;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compactLayout = width < 390 || fontScale >= 1.3;
  const [section, setSection] = useState<FamilySection>('members');
  const [showManagement, setShowManagement] = useState(false);
  const [families, setFamilies] = useState<FamilySummary[]>([]);
  const [invitations, setInvitations] = useState<FamilyInvitation[]>([]);
  const [selected, setSelected] = useState<FamilyDetail | null>(null);
  const [isLoading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [action, setAction] = useState<'create' | 'join' | null>(initialAction);
  const [actionValue, setActionValue] = useState('');
  const [isSubmitting, setSubmitting] = useState(false);
  const [selectingProfileId, setSelectingProfileId] = useState<number | null>(
    null,
  );
  const selectionGeneration = useRef(0);
  const onSelectFamilyIdRef = useRef(onSelectFamilyId);
  onSelectFamilyIdRef.current = onSelectFamilyId;

  const load = useCallback(async () => {
    const generation = ++selectionGeneration.current;
    setLoading(true);
    setError(null);
    setSelected(null);
    setSelectingProfileId(null);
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
      if (activeFamilyId == null && current) {
        onSelectFamilyIdRef.current?.(current.id);
      }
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
    if (family.id === selected?.id) return;
    const generation = ++selectionGeneration.current;
    setLoading(true);
    setError(null);
    setSelected(null);
    setSelectingProfileId(null);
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

  async function selectCareProfile(member: FamilyMember) {
    if (!selected || !sessionUserId || !onSelectCareProfile) return;
    const selection = selectionFromFamilyMember(
      member,
      selected.id,
      sessionUserId,
      selected.name,
    );
    if (!selection || selectingProfileId !== null) return;
    const generation = selectionGeneration.current;
    setSelectingProfileId(selection.profileId);
    setError(null);
    try {
      const profile = await getHealthProfileById(
        accessToken,
        selection.profileId,
        selected.id,
      );
      if (generation !== selectionGeneration.current) return;
      if (profile.id !== selection.profileId)
        throw new Error('Hồ sơ không khớp.');
      onSelectCareProfile({
        ...selection,
        fullName: profile.fullName || selection.fullName,
      });
    } catch (requestError) {
      if (generation !== selectionGeneration.current) return;
      setError(messageOf(requestError, 'Không thể chọn hồ sơ này.'));
    } finally {
      if (generation === selectionGeneration.current)
        setSelectingProfileId(null);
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

  async function submitQr() {
    if (isSubmitting) return;
    setSubmitting(true);
    setError(null);
    try {
      const image = await pickImageDocument();
      if (!image) return;
      if (!image.type.startsWith('image/'))
        throw new Error('Vui lòng chọn ảnh QR.');
      await joinFamilyByQr(accessToken, image);
      await load();
    } catch (cause) {
      setError(messageOf(cause, 'Không thể tham gia bằng ảnh QR.'));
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

  if (showManagement && selected) {
    return (
      <FamilyManagementScreen
        accessToken={accessToken}
        colors={colors}
        familyId={selected.id}
        currentUserId={sessionUserId}
        onBack={() => {
          setShowManagement(false);
          load();
        }}
        onLeft={() => {
          setShowManagement(false);
          setSelected(null);
          setFamilies(current =>
            current.filter(item => item.id !== selected.id),
          );
          onSelectFamilyId?.(null);
        }}
      />
    );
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
              {compactLayout
                ? key === 'members'
                  ? 'Người'
                  : key === 'medicine'
                  ? 'Thuốc'
                  : 'Chat'
                : label}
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

      <ScrollView
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={styles.content}
      >
        {section === 'members' ? (
          <MembersSection
            compactLayout={compactLayout}
            action={action}
            actionValue={actionValue}
            colors={colors}
            error={error}
            families={families}
            invitations={invitations}
            isLoading={isLoading}
            isSubmitting={isSubmitting}
            selected={selected}
            selectedCareProfileId={selectedCareProfileId}
            selectingProfileId={selectingProfileId}
            canSelectCareProfile={Boolean(onSelectCareProfile && sessionUserId)}
            onActionValueChange={setActionValue}
            onCancelAction={() => setAction(null)}
            onOpenAction={openAction}
            onRespondInvitation={respondToInvitation}
            onSelectFamily={selectFamily}
            onSelectCareProfile={selectCareProfile}
            onSubmitAction={submitAction}
            onJoinByQr={submitQr}
            onOpenManagement={() => setShowManagement(true)}
          />
        ) : section === 'medicine' ? (
          <Pressable
            accessibilityLabel="Mở tủ thuốc"
            accessibilityRole="button"
            onPress={onOpenMedicine}
            style={[styles.featureCard, { backgroundColor: colors.surface }]}
          >
            <IconTile domain="medication" icon="medicine" size="sm" />
            <View style={styles.featureCopy}>
              <Text style={[styles.featureTitle, { color: colors.text }]}>
                Tủ thuốc gia đình
              </Text>
              <Text
                style={[styles.featureText, { color: colors.textSecondary }]}
              >
                Thuốc và lịch uống của các thành viên
              </Text>
            </View>
            <Glyph name="arrowRight" color={colors.primary} size={20} />
          </Pressable>
        ) : (
          <>
            <Text style={[styles.title, { color: colors.text }]}>
              Trò chuyện gia đình
            </Text>
            {families.map((family, index) => (
              <Pressable
                key={family.id}
                accessibilityLabel={`Mở trò chuyện ${family.name}`}
                accessibilityRole="button"
                onPress={() =>
                  onOpenChat?.({ id: family.id, name: family.name })
                }
                style={[
                  styles.chatCard,
                  index < families.length - 1 && {
                    borderBottomColor: colors.surfaceMuted,
                    borderBottomWidth: StyleSheet.hairlineWidth,
                  },
                ]}
              >
                <Glyph name="family" color={colors.primary} size={24} />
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
  compactLayout,
  action,
  actionValue,
  colors,
  error,
  families,
  invitations,
  isLoading,
  isSubmitting,
  selected,
  selectedCareProfileId,
  selectingProfileId,
  canSelectCareProfile,
  onActionValueChange,
  onCancelAction,
  onOpenAction,
  onRespondInvitation,
  onSelectFamily,
  onSelectCareProfile,
  onSubmitAction,
  onJoinByQr,
  onOpenManagement,
}: {
  compactLayout: boolean;
  action: 'create' | 'join' | null;
  actionValue: string;
  colors: MediCareColors;
  error: string | null;
  families: FamilySummary[];
  invitations: FamilyInvitation[];
  isLoading: boolean;
  isSubmitting: boolean;
  selected: FamilyDetail | null;
  selectedCareProfileId?: number | null;
  selectingProfileId: number | null;
  canSelectCareProfile: boolean;
  onActionValueChange: (value: string) => void;
  onCancelAction: () => void;
  onOpenAction: (action: 'create' | 'join') => void;
  onRespondInvitation: (
    invitation: FamilyInvitation,
    status: 'ACCEPTED' | 'REJECTED',
  ) => void;
  onSelectFamily: (family: FamilySummary) => void;
  onSelectCareProfile: (member: FamilyMember) => void;
  onSubmitAction: () => void;
  onJoinByQr: () => void;
  onOpenManagement: () => void;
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
          <Glyph name="plus" color={colors.onPrimary} size={20} />
          <Text style={[styles.addLabel, { color: colors.onPrimary }]}>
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
              style={styles.actionCancel}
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
                style={styles.invitationTextButton}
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
              isSelected ? styles.familyCardSelected : styles.familyCardCompact,
              {
                backgroundColor: isSelected ? colors.surface : 'transparent',
                borderColor: colors.border,
                borderLeftColor: isSelected
                  ? colors.primary
                  : colors.surfaceMuted,
              },
              pressed && styles.pressed,
            ]}
          >
            {!compactLayout ? (
              <View
                collapsable={false}
                style={[
                  styles.familyIcon,
                  isSelected && { backgroundColor: colors.surface },
                ]}
              >
                <Glyph
                  name="home"
                  color={colors.primary}
                  size={isSelected ? 26 : 22}
                />
              </View>
            ) : null}
            <View style={styles.flex}>
              <Text
                style={[
                  styles.familyName,
                  isSelected
                    ? [
                        styles.familyNameSelected,
                        compactLayout && styles.familyNameSelectedCompact,
                      ]
                    : styles.familyNameCompact,
                  { color: colors.text },
                ]}
              >
                {family.name}
              </Text>
              <View style={styles.familyDetails}>
                <View
                  style={[
                    styles.memberCountBadge,
                    {
                      backgroundColor: isSelected
                        ? colors.primarySoft
                        : colors.surfaceLow,
                    },
                  ]}
                >
                  <Text
                    style={[
                      styles.memberCount,
                      {
                        color: isSelected
                          ? colors.primary
                          : colors.textSecondary,
                      },
                    ]}
                  >
                    {family.memberCount} tài khoản
                  </Text>
                </View>
                <Text
                  style={[
                    styles.familyRole,
                    {
                      color: isSelected ? colors.primary : colors.textSecondary,
                    },
                  ]}
                >
                  {familyRoleLabel(family.myRole)}
                </Text>
              </View>
            </View>
            <Glyph
              name={isSelected ? 'check' : 'arrowRight'}
              color={isSelected ? colors.primary : colors.outline}
              size={20}
            />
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
              Thành viên · {selected.name}
            </Text>
            <View style={styles.membersTools}>
              <Text
                style={[styles.memberCount, { color: colors.textSecondary }]}
              >
                {selected.members.length} người
              </Text>
              <Pressable
                accessibilityRole="button"
                accessibilityLabel={`Quản lý ${selected.name}`}
                onPress={onOpenManagement}
                style={styles.managementLink}
              >
                <Text
                  style={[styles.joinButtonText, { color: colors.primary }]}
                >
                  Quản lý
                </Text>
                <Glyph name="arrowRight" color={colors.primary} size={16} />
              </Pressable>
            </View>
          </View>
          {selected.members.length === 0 ? (
            <View style={styles.emptyState}>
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
                showDivider={index < selected.members.length - 1}
                selected={
                  member.profileId != null &&
                  member.profileId === selectedCareProfileId
                }
                isSelecting={
                  member.profileId != null &&
                  member.profileId === selectingProfileId
                }
                onSelect={
                  canSelectCareProfile && member.profileId
                    ? () => onSelectCareProfile(member)
                    : undefined
                }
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
        <View style={styles.emptyState}>
          <Text style={[styles.emptyTitle, { color: colors.text }]}>
            Chưa có gia đình
          </Text>
          <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
            Tạo hoặc tham gia một gia đình để quản lý sức khỏe cùng nhau.
          </Text>
        </View>
      ) : null}
      <Pressable
        accessibilityLabel="Tham gia bằng mã"
        accessibilityRole="button"
        onPress={() => onOpenAction('join')}
        style={[styles.joinButton, { borderColor: colors.border }]}
      >
        <Text style={[styles.joinButtonText, { color: colors.primary }]}>
          Tham gia bằng mã
        </Text>
      </Pressable>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Tham gia gia đình bằng ảnh QR"
        disabled={isSubmitting}
        onPress={onJoinByQr}
        style={[styles.joinButton, { borderColor: colors.border }]}
      >
        <Text style={[styles.joinButtonText, { color: colors.primary }]}>
          Chọn ảnh QR để tham gia
        </Text>
      </Pressable>
    </>
  );
}

function MemberCard({
  member,
  colors,
  showAccount,
  showDivider,
  selected,
  isSelecting,
  onSelect,
}: {
  member: FamilyMember;
  colors: MediCareColors;
  showAccount: boolean;
  showDivider: boolean;
  selected: boolean;
  isSelecting: boolean;
  onSelect?: () => void;
}) {
  const profileStatus = member.profileId
    ? member.isEditable
      ? 'Có thể xem và chỉnh sửa hồ sơ'
      : 'Có thể xem hồ sơ'
    : 'Chưa có hồ sơ có thể xem';
  const accountHint = showAccount ? maskedAccount(member.user?.email) : null;
  return (
    <Pressable
      accessibilityRole={onSelect ? 'button' : undefined}
      accessibilityState={
        onSelect ? { selected, disabled: isSelecting } : undefined
      }
      disabled={!onSelect || isSelecting}
      onPress={onSelect}
      accessibilityLabel={`${member.fullName}, ${familyRoleLabel(
        member.role,
      )}, ${profileStatus}${accountHint ? `, ${accountHint}` : ''}${
        selected ? ', đang chăm sóc' : ''
      }`}
      style={[
        styles.memberCard,
        selected ? styles.memberCardSelected : styles.memberCardPlain,
        selected && {
          backgroundColor: colors.primarySoft,
          borderColor: colors.primary,
        },
        showDivider &&
          !selected && {
            borderBottomColor: colors.surfaceMuted,
            borderBottomWidth: StyleSheet.hairlineWidth,
          },
      ]}
    >
      <View
        style={[
          styles.memberAvatar,
          { backgroundColor: selected ? colors.primary : colors.primarySoft },
        ]}
      >
        <Text
          maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
          style={[
            styles.memberInitials,
            { color: selected ? colors.onPrimary : colors.primary },
          ]}
        >
          {initialsOf(member.fullName)}
        </Text>
      </View>
      <View style={styles.flex}>
        <Text style={[styles.memberName, { color: colors.text }]}>
          {member.fullName}
        </Text>
        <Text
          style={[
            styles.memberRoleChip,
            {
              backgroundColor: selected ? colors.surface : colors.surfaceLow,
              color: colors.textSecondary,
            },
          ]}
        >
          {familyRoleLabel(member.role)}
          {member.isChild ? ' · Trẻ em' : ''}
        </Text>
        {accountHint ? (
          <Text style={[styles.memberAccount, { color: colors.textMuted }]}>
            {accountHint}
          </Text>
        ) : null}
        <Text style={[styles.memberStatus, { color: colors.textSecondary }]}>
          {selected
            ? `Đang chăm sóc · ${profileStatus}`
            : isSelecting
            ? 'Đang chọn hồ sơ…'
            : onSelect
            ? `Chọn để chăm sóc · ${profileStatus}`
            : profileStatus}
        </Text>
      </View>
    </Pressable>
  );
}

function initialsOf(name: string) {
  const words = name.trim().split(/\s+/).filter(Boolean);
  if (words.length === 0) return '?';
  if (words.length === 1)
    return words[0].slice(0, 2).toLocaleUpperCase('vi-VN');
  return `${words[0][0]}${words[words.length - 1][0]}`.toLocaleUpperCase(
    'vi-VN',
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
  content: { padding: 16, paddingBottom: spacing.xxl, gap: spacing.sm },
  pageHeader: {
    minHeight: 56,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  title: { ...typography.section, fontSize: 20, lineHeight: 27 },
  addButton: {
    minHeight: 48,
    maxWidth: '60%',
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    borderRadius: radius.sm,
  },
  addLabel: { ...typography.label, flexShrink: 1 },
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
  actionCancel: { minHeight: 48, justifyContent: 'center' },
  submitButton: {
    minWidth: 96,
    minHeight: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  submitText: typography.label,
  disabled: { opacity: 0.6 },
  invitationCard: { gap: spacing.xs },
  invitationRow: {
    minHeight: 56,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  invitationAction: typography.bodySmall,
  invitationTextButton: { minHeight: 48, justifyContent: 'center' },
  acceptButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  overline: { ...typography.label, marginTop: 6 },
  loader: { marginVertical: spacing.xl },
  familyCard: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  familyCardSelected: {
    minHeight: 84,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderLeftWidth: 4,
    padding: spacing.sm,
  },
  familyCardCompact: {
    minHeight: 64,
    borderBottomWidth: StyleSheet.hairlineWidth,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
  },
  familyIcon: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  flex: { flex: 1 },
  familyName: { ...typography.section, fontSize: 16, lineHeight: 22 },
  familyNameSelected: { ...typography.title, fontSize: 19, lineHeight: 26 },
  familyNameSelectedCompact: { fontSize: 18, lineHeight: 25 },
  familyNameCompact: { ...typography.label, fontSize: 16, lineHeight: 22 },
  familyDetails: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.xs,
    marginTop: spacing.xxs,
  },
  memberCountBadge: {
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xxs,
  },
  familySubtitle: { ...typography.bodySmall, marginTop: spacing.xxs },
  memberCount: typography.bodySmall,
  familyRole: typography.bodySmall,
  sectionTitle: typography.title,
  memberName: { ...typography.label, fontSize: 17, lineHeight: 24 },
  memberRole: typography.bodySmall,
  memberRoleChip: {
    ...typography.bodySmall,
    alignSelf: 'flex-start',
    borderRadius: radius.pill,
    overflow: 'hidden',
    paddingHorizontal: spacing.xs,
    paddingVertical: 2,
    marginTop: spacing.xxs,
  },
  memberAccount: typography.bodySmall,
  memberStatus: {
    ...typography.bodySmall,
    fontSize: 13,
    lineHeight: 19,
    marginTop: spacing.xxs,
  },
  membersSection: { gap: spacing.xs, marginTop: spacing.md },
  membersHeading: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  membersTools: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.sm,
  },
  memberCard: {
    minHeight: 78,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingVertical: spacing.xs,
    paddingHorizontal: spacing.xxs,
  },
  memberCardSelected: {
    borderRadius: radius.md,
    borderWidth: 1,
    borderLeftWidth: 4,
    padding: spacing.sm,
  },
  memberCardPlain: { backgroundColor: 'transparent' },
  memberAvatar: {
    width: 52,
    height: 52,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  memberInitials: { ...typography.title, fontSize: 18, lineHeight: 24 },
  joinButton: {
    minHeight: 48,
    borderRadius: radius.sm,
    borderWidth: StyleSheet.hairlineWidth,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  managementLink: {
    minHeight: 48,
    flexDirection: 'row',
    gap: spacing.xxs,
    paddingHorizontal: spacing.xs,
    alignItems: 'center',
    justifyContent: 'center',
  },
  joinButtonText: typography.label,
  featureCard: {
    marginTop: spacing.md,
    borderRadius: radius.md,
    padding: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
  },
  featureCopy: { flex: 1, gap: spacing.xxs },
  featureTitle: typography.title,
  featureText: typography.bodySmall,
  chatCard: {
    minHeight: 72,
    paddingHorizontal: spacing.xs,
    paddingVertical: spacing.sm,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
  },
  emptyState: { paddingVertical: spacing.md, gap: spacing.xs },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, marginTop: spacing.sm },
  pressed: { opacity: 0.78 },
});
