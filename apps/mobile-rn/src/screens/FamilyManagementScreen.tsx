import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Image,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  cancelFamilyInvitation,
  getFamilyDetail,
  getFamilyJoinCode,
  getSentFamilyInvitations,
  inviteFamilyMember,
  leaveFamily,
  removeFamilyMember,
  rotateFamilyJoinCode,
  transferFamilyOwnership,
  updateFamilyMemberRole,
  type FamilyDetail,
  type FamilyInvitation,
  type FamilyMember,
  type FamilyRole,
  type FamilyJoinCode,
} from '../api/family';
import { ApiError } from '../api/http';
import {
  createDependentHealthProfile,
  type HealthProfileGender,
} from '../api/healthProfile';
import { PickerShortcut } from '../components/PickerShortcut';
import {
  formatDisplayDate,
  maskDisplayDate,
  parseDisplayDate,
  todayLocalIsoDate,
} from './localCalendarDate';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

type FeedbackSpot = 'top' | 'invite' | 'dependent';

function familyRoleLabel(role?: string) {
  if (role === 'OWNER') return 'Chủ hộ';
  return roles.find(item => item.value === role)?.label || 'Thành viên';
}

const roles: Array<{ value: FamilyRole; label: string }> = [
  { value: 'MEMBER', label: 'Thành viên' },
  { value: 'ADMIN', label: 'Quản trị' },
  { value: 'FATHER', label: 'Bố' },
  { value: 'MOTHER', label: 'Mẹ' },
  { value: 'OTHER', label: 'Khác' },
];

export function FamilyManagementScreen({
  accessToken,
  colors,
  familyId,
  currentUserId,
  onBack,
  onLeft,
}: {
  accessToken: string;
  colors: MediCareColors;
  familyId: number;
  currentUserId?: number;
  onBack: () => void;
  onLeft: () => void;
}) {
  const [family, setFamily] = useState<FamilyDetail | null>(null);
  const [sent, setSent] = useState<FamilyInvitation[]>([]);
  const [sentPage, setSentPage] = useState(0);
  const [hasMoreSent, setHasMoreSent] = useState(false);
  const [joinCode, setJoinCode] = useState<FamilyJoinCode | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  // Feedback shows next to the form that caused it, not only at the top.
  const [feedbackAt, setFeedbackAt] = useState<FeedbackSpot>('top');
  const [email, setEmail] = useState('');
  const [inviteRole, setInviteRole] = useState<FamilyRole>('MEMBER');
  const [editingMemberId, setEditingMemberId] = useState<number | null>(null);
  const [nextRole, setNextRole] = useState<FamilyRole>('MEMBER');
  const [dependentOpen, setDependentOpen] = useState(false);
  const [dependentName, setDependentName] = useState('');
  const [dependentBirthday, setDependentBirthday] = useState('');
  const [dependentGender, setDependentGender] =
    useState<HealthProfileGender>('OTHER');
  const [dependentRelationship, setDependentRelationship] = useState('');

  const myMembership = family?.members.find(
    item => item.user?.id === currentUserId,
  );
  const isOwner =
    family?.ownerId === currentUserId && myMembership?.role === 'OWNER';
  const canManage = isOwner || myMembership?.role === 'ADMIN';

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const detail = await getFamilyDetail(accessToken, familyId);
      setFamily(detail);
      const member = detail.members.find(
        item => item.user?.id === currentUserId,
      );
      if (member?.role === 'OWNER' || member?.role === 'ADMIN') {
        const [sentResult, codeResult] = await Promise.allSettled([
          getSentFamilyInvitations(accessToken),
          getFamilyJoinCode(accessToken, familyId),
        ]);
        setSent(
          sentResult.status === 'fulfilled'
            ? sentResult.value.content.filter(
                item => item.familyId === familyId && item.status === 'PENDING',
              )
            : [],
        );
        setSentPage(0);
        setHasMoreSent(
          sentResult.status === 'fulfilled' && !sentResult.value.last,
        );
        setJoinCode(
          codeResult.status === 'fulfilled' ? codeResult.value : null,
        );
        if (
          sentResult.status === 'rejected' ||
          codeResult.status === 'rejected'
        ) {
          setError('Một phần dữ liệu quản lý chưa tải được. Hãy làm mới.');
        }
      } else {
        setSent([]);
        setHasMoreSent(false);
        setJoinCode(null);
      }
    } catch (cause) {
      setFamily(null);
      setError(messageOf(cause, 'Không thể tải thông tin gia đình.'));
    } finally {
      setLoading(false);
    }
  }, [accessToken, familyId, currentUserId]);

  useEffect(() => {
    load();
  }, [load]);

  function report(spot: FeedbackSpot, message: string | null) {
    setFeedbackAt(spot);
    setNotice(null);
    setError(message);
  }

  async function run(
    action: () => Promise<unknown>,
    success: string,
    spot: FeedbackSpot = 'top',
  ) {
    setBusy(true);
    setFeedbackAt(spot);
    setNotice(null);
    setError(null);
    try {
      await action();
      setNotice(success);
      await load();
      return true;
    } catch (cause) {
      setError(messageOf(cause, 'Không thể hoàn tất thao tác.'));
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function submitInvite() {
    const value = email.trim().toLowerCase();
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)) {
      report('invite', 'Email không hợp lệ.');
      return;
    }
    const saved = await run(
      () => inviteFamilyMember(accessToken, familyId, value, inviteRole),
      'Đã gửi lời mời.',
      'invite',
    );
    if (saved) setEmail('');
  }

  async function submitDependent() {
    const birthday = parseDisplayDate(dependentBirthday);
    if (
      !dependentName.trim() ||
      !dependentRelationship.trim() ||
      !birthday ||
      birthday > todayLocalIsoDate()
    ) {
      report(
        'dependent',
        'Nhập tên, mối quan hệ và ngày sinh hợp lệ cho người phụ thuộc.',
      );
      return;
    }
    const saved = await run(
      () =>
        createDependentHealthProfile(accessToken, familyId, {
          fullName: dependentName.trim(),
          relationship: dependentRelationship.trim(),
          dateOfBirth: birthday,
          gender: dependentGender,
        }),
      'Đã thêm hồ sơ người phụ thuộc.',
      'dependent',
    );
    if (saved) {
      setDependentOpen(false);
      setDependentName('');
      setDependentBirthday('');
      setDependentRelationship('');
    }
  }

  function confirm(
    title: string,
    action: () => Promise<unknown>,
    success: string,
  ) {
    Alert.alert(title, 'Thao tác sẽ thay đổi quyền truy cập của gia đình.', [
      { text: 'Hủy', style: 'cancel' },
      {
        text: 'Xác nhận',
        onPress: () => {
          run(action, success);
        },
      },
    ]);
  }

  function confirmLeave() {
    Alert.alert(
      'Rời gia đình?',
      'Bạn sẽ không còn truy cập được dữ liệu của gia đình này.',
      [
        { text: 'Hủy', style: 'cancel' },
        {
          text: 'Rời gia đình',
          onPress: async () => {
            setBusy(true);
            setError(null);
            try {
              await leaveFamily(accessToken, familyId);
              onLeft();
            } catch (cause) {
              setError(messageOf(cause, 'Không thể rời gia đình.'));
              setBusy(false);
            }
          },
        },
      ],
    );
  }

  async function loadMoreSent() {
    if (busy || !hasMoreSent) return;
    setBusy(true);
    setError(null);
    try {
      const nextPage = sentPage + 1;
      const next = await getSentFamilyInvitations(accessToken, nextPage);
      setSent(current => [
        ...current,
        ...next.content.filter(
          item => item.familyId === familyId && item.status === 'PENDING',
        ),
      ]);
      setSentPage(nextPage);
      setHasMoreSent(!next.last);
    } catch (cause) {
      setError(messageOf(cause, 'Không thể tải thêm lời mời.'));
    } finally {
      setBusy(false);
    }
  }

  function canEditMember(member: FamilyMember) {
    if (
      !canManage ||
      !member.id ||
      !member.user?.id ||
      member.user.id === currentUserId ||
      member.role === 'OWNER'
    )
      return false;
    return isOwner || member.role === 'MEMBER';
  }

  function feedback(spot: FeedbackSpot) {
    if (feedbackAt !== spot) return null;
    return (
      <>
        {error ? (
          <Text
            accessibilityRole="alert"
            accessibilityLiveRegion="polite"
            style={[styles.feedback, { color: colors.error }]}
          >
            {error}
          </Text>
        ) : null}
        {notice ? (
          <Text
            accessibilityRole="alert"
            accessibilityLiveRegion="polite"
            style={[styles.feedback, { color: colors.primaryStrong }]}
          >
            {notice}
          </Text>
        ) : null}
      </>
    );
  }

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      style={[styles.root, { backgroundColor: colors.background }]}
    >
      <ScrollView
        keyboardShouldPersistTaps="handled"
        style={{ backgroundColor: colors.background }}
        contentContainerStyle={styles.content}
      >
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Quay lại gia đình"
          onPress={onBack}
          style={styles.touch}
        >
          <Text style={[styles.link, { color: colors.primary }]}>
            ← Gia đình
          </Text>
        </Pressable>
        <Text style={[styles.title, { color: colors.text }]}>
          Quản lý {family?.name || 'gia đình'}
        </Text>
        {feedback('top')}
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Làm mới quản lý gia đình"
          onPress={load}
          disabled={loading || busy}
          style={styles.touch}
        >
          <Text style={[styles.link, { color: colors.primary }]}>Làm mới</Text>
        </Pressable>
        {loading ? <ActivityIndicator color={colors.primary} /> : null}
        {family ? (
          <>
            <Text style={[styles.section, { color: colors.text }]}>
              Thành viên
            </Text>
            {family.members
              .filter(item => item.user?.id)
              .map(member => (
                <View
                  key={member.id}
                  style={[
                    styles.card,
                    {
                      backgroundColor: colors.surface,
                      borderColor: colors.border,
                    },
                  ]}
                >
                  <Text style={[styles.memberName, { color: colors.text }]}>
                    {member.fullName}
                  </Text>
                  <Text style={[styles.meta, { color: colors.textSecondary }]}>
                    {member.user?.email} · {familyRoleLabel(member.role)}
                  </Text>
                  {canEditMember(member) ? (
                    <View style={styles.actions}>
                      <Button
                        label={`Đổi vai trò ${member.fullName}`}
                        colors={colors}
                        disabled={busy}
                        onPress={() => {
                          setEditingMemberId(member.id!);
                          setNextRole(member.role as FamilyRole);
                        }}
                      />
                      <Button
                        label={`Xóa ${member.fullName} khỏi gia đình`}
                        colors={colors}
                        disabled={busy}
                        onPress={() =>
                          confirm(
                            `Xóa ${member.fullName}?`,
                            () =>
                              removeFamilyMember(
                                accessToken,
                                familyId,
                                member.id!,
                              ),
                            'Đã xóa thành viên.',
                          )
                        }
                      />
                      {isOwner ? (
                        <Button
                          label={`Chuyển chủ hộ cho ${member.fullName}`}
                          colors={colors}
                          disabled={busy}
                          onPress={() =>
                            confirm(
                              `Chuyển quyền chủ hộ cho ${member.fullName}?`,
                              () =>
                                transferFamilyOwnership(
                                  accessToken,
                                  familyId,
                                  member.id!,
                                ),
                              'Đã chuyển quyền chủ hộ.',
                            )
                          }
                        />
                      ) : null}
                    </View>
                  ) : null}
                  {editingMemberId === member.id ? (
                    <View style={styles.form}>
                      <Text
                        style={[styles.meta, { color: colors.textSecondary }]}
                      >
                        Vai trò mới
                      </Text>
                      <View style={styles.actions}>
                        {roles.map(item => (
                          <Choice
                            key={item.value}
                            label={item.label}
                            selected={nextRole === item.value}
                            colors={colors}
                            onPress={() => setNextRole(item.value)}
                          />
                        ))}
                      </View>
                      <View style={styles.actions}>
                        <Button
                          label="Hủy đổi vai trò"
                          colors={colors}
                          disabled={busy}
                          onPress={() => setEditingMemberId(null)}
                        />
                        <Button
                          label="Lưu vai trò"
                          colors={colors}
                          disabled={busy || nextRole === member.role}
                          onPress={() =>
                            confirm(
                              `Đổi vai trò ${member.fullName}?`,
                              async () => {
                                await updateFamilyMemberRole(
                                  accessToken,
                                  familyId,
                                  member.id!,
                                  nextRole,
                                );
                                setEditingMemberId(null);
                              },
                              'Đã đổi vai trò.',
                            )
                          }
                        />
                      </View>
                    </View>
                  ) : null}
                </View>
              ))}

            {canManage ? (
              <>
                <Text style={[styles.section, { color: colors.text }]}>
                  Mời thành viên
                </Text>
                <View
                  style={[
                    styles.card,
                    {
                      backgroundColor: colors.surface,
                      borderColor: colors.border,
                    },
                  ]}
                >
                  <TextInput
                    accessibilityLabel="Email người được mời"
                    placeholder="Email"
                    placeholderTextColor={colors.textMuted}
                    autoCapitalize="none"
                    keyboardType="email-address"
                    value={email}
                    onChangeText={setEmail}
                    style={[
                      styles.input,
                      {
                        color: colors.text,
                        borderColor: colors.border,
                        backgroundColor: colors.surface,
                      },
                    ]}
                  />
                  <View style={styles.actions}>
                    {roles
                      .filter(item => item.value !== 'ADMIN')
                      .map(item => (
                        <Choice
                          key={item.value}
                          label={item.label}
                          selected={inviteRole === item.value}
                          colors={colors}
                          onPress={() => setInviteRole(item.value)}
                        />
                      ))}
                  </View>
                  <Button
                    label="Gửi lời mời"
                    colors={colors}
                    disabled={busy || !email.trim()}
                    onPress={submitInvite}
                  />
                  {feedback('invite')}
                </View>
                <Text style={[styles.section, { color: colors.text }]}>
                  Lời mời đã gửi
                </Text>
                {sent.length ? (
                  sent.map(invite => (
                    <View
                      key={invite.inviteId}
                      style={[
                        styles.card,
                        {
                          backgroundColor: colors.surface,
                          borderColor: colors.border,
                        },
                      ]}
                    >
                      <Text style={[styles.memberName, { color: colors.text }]}>
                        {invite.receiverEmail || 'Tài khoản được mời'}
                      </Text>
                      <Text
                        style={[styles.meta, { color: colors.textSecondary }]}
                      >
                        Đang chờ phản hồi
                      </Text>
                      <Button
                        label={`Hủy lời mời ${
                          invite.receiverEmail || invite.inviteId
                        }`}
                        colors={colors}
                        disabled={busy}
                        onPress={() =>
                          confirm(
                            'Hủy lời mời?',
                            () =>
                              cancelFamilyInvitation(
                                accessToken,
                                familyId,
                                invite.inviteId,
                              ),
                            'Đã hủy lời mời.',
                          )
                        }
                      />
                    </View>
                  ))
                ) : (
                  <Text style={[styles.meta, { color: colors.textSecondary }]}>
                    Chưa có lời mời đang chờ.
                  </Text>
                )}
                {hasMoreSent ? (
                  <Button
                    label="Tải thêm lời mời"
                    colors={colors}
                    disabled={busy}
                    onPress={loadMoreSent}
                  />
                ) : null}
                <Text style={[styles.section, { color: colors.text }]}>
                  Mã tham gia
                </Text>
                <View
                  style={[
                    styles.card,
                    {
                      backgroundColor: colors.surface,
                      borderColor: colors.border,
                    },
                  ]}
                >
                  <Text
                    selectable
                    style={[styles.code, { color: colors.primaryStrong }]}
                  >
                    {joinCode?.joinCode || 'Chưa tải được mã'}
                  </Text>
                  {joinCode?.qrCodeBase64 ? (
                    <Image
                      accessibilityLabel="Mã QR tham gia gia đình"
                      source={{
                        uri: `data:image/png;base64,${joinCode.qrCodeBase64}`,
                      }}
                      style={styles.qrCode}
                      resizeMode="contain"
                    />
                  ) : null}
                  <Text style={[styles.meta, { color: colors.textSecondary }]}>
                    Chỉ chia sẻ với người bạn muốn mời vào gia đình. Mã hết hạn:{' '}
                    {joinCode?.expiresAt
                      ? formatDisplayDate(new Date(joinCode.expiresAt))
                      : '—'}
                  </Text>
                  <Button
                    label="Đổi mã tham gia"
                    colors={colors}
                    disabled={busy}
                    onPress={() =>
                      confirm(
                        'Đổi mã tham gia?',
                        () => rotateFamilyJoinCode(accessToken, familyId),
                        'Đã đổi mã tham gia.',
                      )
                    }
                  />
                </View>
                <Text style={[styles.section, { color: colors.text }]}>
                  Người phụ thuộc
                </Text>
                <Button
                  label={
                    dependentOpen
                      ? 'Ẩn form người phụ thuộc'
                      : 'Thêm người phụ thuộc'
                  }
                  colors={colors}
                  disabled={busy}
                  onPress={() => setDependentOpen(!dependentOpen)}
                />
                {dependentOpen ? (
                  <View
                    style={[
                      styles.card,
                      {
                        backgroundColor: colors.surface,
                        borderColor: colors.border,
                      },
                    ]}
                  >
                    <TextInput
                      accessibilityLabel="Tên người phụ thuộc"
                      placeholder="Họ và tên"
                      placeholderTextColor={colors.textMuted}
                      value={dependentName}
                      onChangeText={setDependentName}
                      maxLength={100}
                      style={[
                        styles.input,
                        {
                          color: colors.text,
                          borderColor: colors.border,
                          backgroundColor: colors.surface,
                        },
                      ]}
                    />
                    <TextInput
                      accessibilityLabel="Mối quan hệ người phụ thuộc"
                      placeholder="Mối quan hệ"
                      placeholderTextColor={colors.textMuted}
                      value={dependentRelationship}
                      onChangeText={setDependentRelationship}
                      maxLength={50}
                      style={[
                        styles.input,
                        {
                          color: colors.text,
                          borderColor: colors.border,
                          backgroundColor: colors.surface,
                        },
                      ]}
                    />
                    <PickerShortcut
                      colors={colors}
                      label="Ngày sinh người phụ thuộc"
                      mode="date"
                      format="display-date"
                      value={dependentBirthday}
                      onChange={setDependentBirthday}
                      minimumDate={new Date(1900, 0, 1)}
                      maximumDate={new Date()}
                      fallbackDate={new Date(2020, 0, 1)}
                      onChangeText={value =>
                        setDependentBirthday(
                          maskDisplayDate(value, dependentBirthday),
                        )
                      }
                      placeholder="DD/MM/YYYY"
                      keyboardType="numeric"
                      maxLength={10}
                    />
                    <View style={styles.actions}>
                      {(
                        [
                          ['MALE', 'Nam'],
                          ['FEMALE', 'Nữ'],
                          ['OTHER', 'Khác'],
                        ] as const
                      ).map(([value, label]) => (
                        <Choice
                          key={value}
                          label={label}
                          selected={dependentGender === value}
                          colors={colors}
                          onPress={() => setDependentGender(value)}
                        />
                      ))}
                    </View>
                    <Button
                      label="Lưu người phụ thuộc"
                      colors={colors}
                      disabled={busy}
                      onPress={submitDependent}
                    />
                    {feedback('dependent')}
                  </View>
                ) : null}
              </>
            ) : null}
            {myMembership && !isOwner ? (
              <Button
                label="Rời gia đình"
                colors={colors}
                disabled={busy}
                onPress={confirmLeave}
              />
            ) : null}
          </>
        ) : null}
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

function Button({
  label,
  colors,
  disabled,
  onPress,
}: {
  label: string;
  colors: MediCareColors;
  disabled: boolean;
  onPress: () => void;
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
      <Text style={[styles.link, { color: colors.primary }]}>{label}</Text>
    </Pressable>
  );
}
function Choice({
  label,
  selected,
  colors,
  onPress,
}: {
  label: string;
  selected: boolean;
  colors: MediCareColors;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityRole="radio"
      accessibilityLabel={label}
      accessibilityState={{ selected }}
      onPress={onPress}
      style={[
        styles.choice,
        {
          borderColor: selected ? colors.primary : colors.surfaceMuted,
          backgroundColor: selected ? colors.primarySoft : colors.surface,
        },
      ]}
    >
      <Text style={[styles.meta, { color: colors.text }]}>{label}</Text>
    </Pressable>
  );
}
function messageOf(cause: unknown, fallback: string) {
  return cause instanceof ApiError ? cause.message : fallback;
}

const styles = StyleSheet.create({
  qrCode: { width: 176, height: 176, alignSelf: 'center' },
  content: {
    flexGrow: 1,
    padding: spacing.lg,
    paddingBottom: spacing.xl,
    gap: spacing.sm,
  },
  touch: { minHeight: 48, alignSelf: 'flex-start', justifyContent: 'center' },
  title: typography.title,
  section: { ...typography.section, marginTop: spacing.sm },
  card: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.xs,
  },
  memberName: typography.label,
  meta: typography.bodySmall,
  feedback: typography.bodySmall,
  actions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    marginTop: spacing.xs,
  },
  button: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
    justifyContent: 'center',
    alignSelf: 'flex-start',
  },
  choice: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    justifyContent: 'center',
  },
  link: typography.label,
  root: { flex: 1 },
  input: {
    ...typography.body,
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
  },
  form: { gap: spacing.xs, marginTop: spacing.sm },
  code: { ...typography.title, fontSize: 24, lineHeight: 32 },
  disabled: { opacity: 0.5 },
});
