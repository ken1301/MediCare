import React, { useEffect, useState } from 'react';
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
  updateCurrentUser,
  deleteCurrentUser,
  type AuthSession,
  type UserInfo,
} from '../api/auth';
import { ApiError } from '../api/http';
import { loadSession, saveSession } from '../auth/session';
import { logoutStoredSession } from '../auth/sessionManager';
import { PickerShortcut } from '../components/PickerShortcut';
import {
  displayIsoDate,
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
import { Glyph } from '../ui/Glyph';
import { IconTile } from '../ui/IconTile';
import { PolicyScreen } from './PolicyScreen';

export function ProfileScreen({
  colors,
  session,
  onLoggedOut,
  onOpenMedicalProfile,
  onOpenBooking,
  onOpenFamily,
  onOpenMedicationReminders,
  onOpenDoctorVerification,
  onUserUpdated,
}: {
  colors: MediCareColors;
  session: AuthSession;
  onLoggedOut: () => void;
  onOpenMedicalProfile: () => void;
  onOpenBooking: () => void;
  onOpenFamily?: () => void;
  onOpenMedicationReminders?: () => void;
  onOpenDoctorVerification: () => void;
  onUserUpdated?: (user: UserInfo) => void;
}) {
  const [isLoggingOut, setLoggingOut] = useState(false);
  const [isEditing, setEditing] = useState(false);
  const [isSaving, setSaving] = useState(false);
  const [showDelete, setShowDelete] = useState(false);
  const [showPolicy, setShowPolicy] = useState(false);
  const [deleteWord, setDeleteWord] = useState('');
  const [deletePassword, setDeletePassword] = useState('');
  const [isDeleting, setDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState<string | null>(null);
  const [saveError, setSaveError] = useState<string | null>(null);
  const [currentUser, setCurrentUser] = useState(session.user);
  const [draftName, setDraftName] = useState(session.user.fullName || '');
  const [draftPhone, setDraftPhone] = useState(session.user.phone || '');
  const [draftBirthday, setDraftBirthday] = useState(
    displayIsoDate(session.user.dateOfBirth || ''),
  );
  const [draftGender, setDraftGender] = useState(session.user.gender || '');
  const fullName = currentUser.fullName?.trim() || 'Người dùng MediCare';

  useEffect(() => {
    setCurrentUser(session.user);
  }, [session.user]);

  function beginEdit() {
    setDraftName(currentUser.fullName || '');
    setDraftPhone(currentUser.phone || '');
    setDraftBirthday(displayIsoDate(currentUser.dateOfBirth || ''));
    setDraftGender(currentUser.gender || '');
    setSaveError(null);
    setEditing(true);
  }

  async function saveProfile() {
    const fullNameValue = draftName.trim();
    const birthday = draftBirthday.trim()
      ? parseDisplayDate(draftBirthday)
      : null;
    if (!fullNameValue || fullNameValue.length > 100) {
      setSaveError('Họ tên phải có từ 1 đến 100 ký tự.');
      return;
    }
    if (draftBirthday.trim() && (!birthday || birthday > todayLocalIsoDate())) {
      setSaveError('Ngày sinh không hợp lệ hoặc nằm trong tương lai.');
      return;
    }
    setSaving(true);
    setSaveError(null);
    try {
      const updated = await updateCurrentUser(session.accessToken, {
        fullName: fullNameValue,
        phone: draftPhone.trim(),
        dateOfBirth: birthday,
        gender: draftGender || null,
        avatarUrl: currentUser.avatarUrl,
      });
      const latestSession = await loadSession();
      if (
        !latestSession ||
        latestSession.user.id !== session.user.id ||
        latestSession.user.email !== session.user.email
      ) {
        throw new Error('Phiên đăng nhập đã thay đổi. Hãy đăng nhập lại.');
      }
      await saveSession({ ...latestSession, user: updated });
      setCurrentUser(updated);
      onUserUpdated?.(updated);
      setEditing(false);
    } catch (error) {
      setSaveError(
        error instanceof ApiError
          ? error.message
          : 'Không thể lưu tài khoản. Hãy thử lại.',
      );
    } finally {
      setSaving(false);
    }
  }

  async function handleLogout() {
    setLoggingOut(true);
    try {
      await logoutStoredSession();
    } catch {
      // Local credentials are cleared by logoutStoredSession's finally block.
    } finally {
      setLoggingOut(false);
      onLoggedOut();
    }
  }

  async function handleDelete() {
    if (!isDeleteWord(deleteWord) || isDeleting) return;
    setDeleting(true);
    setDeleteError(null);
    try {
      await deleteCurrentUser(session.accessToken, deletePassword);
      await logoutStoredSession().catch(() => undefined);
      onLoggedOut();
    } catch (error) {
      setDeleteError(
        error instanceof ApiError
          ? error.message
          : 'Không thể xóa tài khoản. Hãy thử lại.',
      );
    } finally {
      setDeleting(false);
    }
  }

  if (showPolicy)
    return <PolicyScreen colors={colors} onBack={() => setShowPolicy(false)} />;

  return (
    <ScrollView
      keyboardShouldPersistTaps="handled"
      contentContainerStyle={styles.content}
      showsVerticalScrollIndicator={false}
      style={{ backgroundColor: colors.background }}
    >
      <View style={styles.header}>
        <Text style={[styles.headerTitle, { color: colors.primaryStrong }]}>
          Thông tin tài khoản
        </Text>
        <Pressable
          accessibilityLabel={
            isEditing ? 'Lưu thông tin tài khoản' : 'Sửa thông tin tài khoản'
          }
          accessibilityRole="button"
          disabled={isSaving}
          onPress={isEditing ? saveProfile : beginEdit}
          style={styles.editButton}
        >
          <Text style={[styles.editLabel, { color: colors.primary }]}>
            {isSaving ? 'Đang lưu' : isEditing ? 'Lưu' : 'Sửa'}
          </Text>
        </Pressable>
      </View>

      {saveError ? (
        <Text
          accessibilityRole="alert"
          style={[styles.feedback, { color: colors.error }]}
        >
          {saveError}
        </Text>
      ) : null}

      <View style={styles.identity}>
        <View
          style={[
            styles.avatar,
            {
              backgroundColor: colors.primarySoft,
              borderColor: colors.surface,
            },
          ]}
        >
          <Glyph name="profile" color={colors.primary} size={30} />
        </View>
        <View style={styles.identityText}>
          <Text style={[styles.name, { color: colors.text }]}>{fullName}</Text>
          <Text style={[styles.roleSubtitle, { color: colors.textSecondary }]}>
            {roleLabel(session.user.role)}
          </Text>
        </View>
      </View>

      <Pressable
        accessibilityLabel="Mở hồ sơ y tế của tôi"
        accessibilityRole="button"
        onPress={onOpenMedicalProfile}
        style={({ pressed }) => [
          styles.medicalCard,
          {
            backgroundColor: colors.surface,
            borderColor: colors.border,
            borderLeftColor: colors.primary,
          },
          pressed && styles.pressed,
        ]}
      >
        <IconTile domain="brand" icon="heartOutline" />
        <View style={styles.flex}>
          <Text style={[styles.medicalTitle, { color: colors.text }]}>
            Hồ sơ y tế của tôi
          </Text>
          <Text style={[styles.medicalSubtitle, { color: colors.textMuted }]}>
            Xem tiền sử, dị ứng và nhóm máu
          </Text>
        </View>
        <Glyph name="arrowRight" color={colors.outline} size={20} />
      </Pressable>

      <Text style={[styles.sectionLabel, { color: colors.text }]}>
        Thông tin cá nhân
      </Text>
      <View
        style={[
          styles.infoCard,
          {
            backgroundColor: colors.surface,
            borderColor: colors.border,
          },
        ]}
      >
        {isEditing ? (
          <>
            <EditField
              colors={colors}
              label="Họ và tên"
              value={draftName}
              onChangeText={setDraftName}
              maxLength={100}
            />
            <EditField
              colors={colors}
              label="Số điện thoại"
              value={draftPhone}
              onChangeText={setDraftPhone}
              keyboardType="phone-pad"
              maxLength={20}
            />
            <View style={styles.pickerRow}>
              <PickerShortcut
                colors={colors}
                label="Ngày sinh"
                mode="date"
                format="display-date"
                value={draftBirthday}
                minimumDate={new Date(1900, 0, 1)}
                maximumDate={new Date()}
                fallbackDate={new Date(2000, 0, 1)}
                onChange={setDraftBirthday}
                onChangeText={value =>
                  setDraftBirthday(maskDisplayDate(value, draftBirthday))
                }
                placeholder="DD/MM/YYYY"
                keyboardType="numeric"
                maxLength={10}
              />
            </View>
            <Text style={[styles.editFieldLabel, { color: colors.textMuted }]}>
              Giới tính
            </Text>
            <View style={styles.genderRow}>
              {(
                [
                  ['MALE', 'Nam'],
                  ['FEMALE', 'Nữ'],
                  ['OTHER', 'Khác'],
                ] as const
              ).map(([value, label]) => (
                <Pressable
                  key={value}
                  accessibilityRole="radio"
                  accessibilityState={{ selected: draftGender === value }}
                  accessibilityLabel={label}
                  onPress={() => setDraftGender(value)}
                  style={[
                    styles.genderChoice,
                    {
                      borderColor:
                        draftGender === value
                          ? colors.primary
                          : colors.surfaceMuted,
                      backgroundColor:
                        draftGender === value
                          ? colors.primarySoft
                          : colors.surface,
                    },
                  ]}
                >
                  <Text style={[styles.genderLabel, { color: colors.text }]}>
                    {label}
                  </Text>
                </Pressable>
              ))}
            </View>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Hủy chỉnh sửa tài khoản"
              onPress={() => {
                setEditing(false);
                setSaveError(null);
              }}
              style={styles.cancelButton}
            >
              <Text style={[styles.editLabel, { color: colors.textSecondary }]}>
                Hủy
              </Text>
            </Pressable>
          </>
        ) : (
          <InfoRow
            colors={colors}
            icon="profile"
            label="Họ và tên"
            value={fullName}
          />
        )}
        <InfoRow
          colors={colors}
          icon="mail"
          label="Email"
          value={currentUser.email}
        />
        {!isEditing ? (
          <InfoRow
            colors={colors}
            icon="messages"
            label="Số điện thoại"
            value={currentUser.phone || 'Chưa cập nhật'}
          />
        ) : null}
        {!isEditing ? (
          <InfoRow
            colors={colors}
            icon="calendar"
            label="Ngày sinh"
            value={
              currentUser.dateOfBirth
                ? displayIsoDate(currentUser.dateOfBirth)
                : 'Chưa cập nhật'
            }
            last
          />
        ) : null}
      </View>

      <Text style={[styles.sectionLabel, { color: colors.text }]}>Dịch vụ</Text>
      <View style={[styles.actionGroup, { backgroundColor: colors.surface }]}>
        {onOpenFamily ? (
          <ActionRow
            accessibilityLabel="Mở gia đình của tôi"
            colors={colors}
            icon="family"
            label="Gia đình của tôi"
            onPress={onOpenFamily}
          />
        ) : null}
        {onOpenMedicationReminders ? (
          <ActionRow
            accessibilityLabel="Mở cài đặt nhắc uống thuốc"
            colors={colors}
            icon="bell"
            label="Nhắc uống thuốc"
            onPress={onOpenMedicationReminders}
          />
        ) : null}
        <ActionRow
          accessibilityLabel={
            session.user.role === 'DOCTOR'
              ? 'Mở phòng khám của tôi'
              : 'Mở tư vấn bác sĩ'
          }
          colors={colors}
          icon="calendar"
          label={
            session.user.role === 'DOCTOR'
              ? 'Phòng khám của tôi'
              : 'Tư vấn bác sĩ'
          }
          onPress={onOpenBooking}
          last={session.user.role !== 'USER'}
        />
        {session.user.role === 'USER' ? (
          <ActionRow
            accessibilityLabel="Mở xác thực bác sĩ"
            colors={colors}
            icon="profile"
            label="Xác thực bác sĩ"
            onPress={onOpenDoctorVerification}
            last
          />
        ) : null}
      </View>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Xem thông tin sử dụng dữ liệu"
        onPress={() => setShowPolicy(true)}
        style={[styles.logoutButton, { backgroundColor: colors.surface }]}
      >
        <Text style={[styles.logoutText, { color: colors.primary }]}>
          Thông tin sử dụng dữ liệu
        </Text>
      </Pressable>
      <Pressable
        accessibilityLabel="Đăng xuất"
        accessibilityRole="button"
        disabled={isLoggingOut}
        onPress={handleLogout}
        style={[styles.logoutButton, { backgroundColor: colors.surface }]}
      >
        {isLoggingOut ? (
          <ActivityIndicator color={colors.error} />
        ) : (
          <Glyph name="logout" color={colors.error} size={22} />
        )}
        <Text
          numberOfLines={1}
          style={[styles.logoutText, { color: colors.error }]}
        >
          {isLoggingOut ? 'Đang đăng xuất...' : 'Đăng xuất'}
        </Text>
      </Pressable>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Yêu cầu xóa tài khoản"
        onPress={() => setShowDelete(true)}
        style={styles.logoutButton}
      >
        <Text style={[styles.logoutText, { color: colors.error }]}>
          Xóa tài khoản
        </Text>
      </Pressable>
      {showDelete ? (
        <View
          style={[
            styles.infoCard,
            { backgroundColor: colors.surface, borderColor: colors.error },
          ]}
        >
          <Text
            style={[
              styles.sectionLabel,
              styles.deleteTitle,
              { color: colors.text },
            ]}
          >
            Xác nhận xóa tài khoản
          </Text>
          <Text
            style={[styles.editFieldLabel, { color: colors.textSecondary }]}
          >
            Thao tác này vô hiệu hóa tài khoản. Nếu bạn là chủ gia đình, hãy
            chuyển quyền chủ trước. Dữ liệu dùng chung trong gia đình có thể
            được giữ lại theo quyền của các thành viên khác.
          </Text>
          <EditField
            colors={colors}
            label="Nhập XÓA để xác nhận"
            value={deleteWord}
            onChangeText={value => {
              setDeleteWord(value);
              setDeleteError(null);
            }}
            maxLength={5}
          />
          <EditField
            colors={colors}
            label="Mật khẩu hiện tại"
            accessibilityLabel="Mật khẩu hiện tại để xóa tài khoản"
            value={deletePassword}
            onChangeText={setDeletePassword}
            secureTextEntry
            placeholder="Tài khoản Google có thể bỏ trống"
          />
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Hủy xóa tài khoản"
            onPress={() => {
              setShowDelete(false);
              setDeleteWord('');
              setDeletePassword('');
              setDeleteError(null);
            }}
            style={styles.cancelButton}
          >
            <Text style={[styles.editLabel, { color: colors.textSecondary }]}>
              Quay lại
            </Text>
          </Pressable>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Xác nhận xóa tài khoản"
            disabled={isDeleting}
            onPress={() => {
              if (!isDeleteWord(deleteWord)) {
                setDeleteError('Nhập chữ XÓA vào ô xác nhận để tiếp tục.');
                return;
              }
              Alert.alert(
                'Xóa tài khoản?',
                'Bạn sẽ bị đăng xuất và không thể đăng nhập lại tài khoản này.',
                [
                  { text: 'Quay lại', style: 'cancel' },
                  {
                    text: 'Xóa tài khoản',
                    style: 'destructive',
                    onPress: handleDelete,
                  },
                ],
              );
            }}
            style={styles.cancelButton}
          >
            <Text style={[styles.editLabel, { color: colors.error }]}>
              {isDeleting ? 'Đang xóa...' : 'Xóa tài khoản'}
            </Text>
          </Pressable>
          {deleteError ? (
            <Text
              accessibilityRole="alert"
              accessibilityLiveRegion="polite"
              style={[styles.feedback, { color: colors.error }]}
            >
              {deleteError}
            </Text>
          ) : null}
        </View>
      ) : null}
    </ScrollView>
  );
}

function ActionRow({
  accessibilityLabel,
  colors,
  icon,
  label,
  onPress,
  last,
}: {
  accessibilityLabel: string;
  colors: MediCareColors;
  icon: Parameters<typeof Glyph>[0]['name'];
  label: string;
  onPress: () => void;
  last?: boolean;
}) {
  return (
    <Pressable
      accessibilityLabel={accessibilityLabel}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [
        styles.actionRow,
        !last && {
          borderBottomColor: colors.surfaceMuted,
          borderBottomWidth: StyleSheet.hairlineWidth,
        },
        pressed && styles.pressed,
      ]}
    >
      <Glyph name={icon} color={colors.primary} size={21} />
      <Text style={[styles.actionLabel, { color: colors.text }]}>{label}</Text>
      <Glyph name="arrowRight" color={colors.outline} size={18} />
    </Pressable>
  );
}

function InfoRow({
  colors,
  icon,
  label,
  value,
  last,
}: {
  colors: MediCareColors;
  icon: Parameters<typeof Glyph>[0]['name'];
  label: string;
  value: string;
  last?: boolean;
}) {
  return (
    <View
      style={[
        styles.infoRow,
        !last && {
          borderBottomColor: colors.surfaceMuted,
          borderBottomWidth: StyleSheet.hairlineWidth,
        },
      ]}
    >
      <Glyph name={icon} color={colors.primary} size={20} />
      <View style={styles.flex}>
        <Text style={[styles.infoLabel, { color: colors.textMuted }]}>
          {label}
        </Text>
        <Text style={[styles.infoValue, { color: colors.text }]}>{value}</Text>
      </View>
    </View>
  );
}

/** Accepts "XÓA" with or without the accent, in any letter case. */
function isDeleteWord(value: string) {
  return (
    value.trim().normalize('NFD').replace(/[̀-ͯ]/g, '').toUpperCase() === 'XOA'
  );
}

function EditField({
  colors,
  label,
  value,
  onChangeText,
  keyboardType,
  maxLength,
  accessibilityLabel,
  secureTextEntry,
  placeholder,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  keyboardType?: 'phone-pad' | 'numeric';
  maxLength?: number;
  accessibilityLabel?: string;
  secureTextEntry?: boolean;
  placeholder?: string;
}) {
  return (
    <View style={styles.editField}>
      <Text style={[styles.editFieldLabel, { color: colors.textMuted }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={accessibilityLabel ?? label}
        value={value}
        onChangeText={onChangeText}
        keyboardType={keyboardType}
        maxLength={maxLength}
        secureTextEntry={secureTextEntry}
        placeholder={placeholder}
        placeholderTextColor={colors.textMuted}
        style={[
          styles.editInput,
          {
            color: colors.text,
            borderColor: colors.border,
            backgroundColor: colors.surface,
          },
        ]}
      />
    </View>
  );
}

function roleLabel(role: string) {
  switch (role) {
    case 'DOCTOR':
      return 'Bác sĩ';
    case 'ADMIN':
      return 'Quản trị viên';
    case 'USER':
      return 'Người dùng MediCare';
    default:
      return 'Tài khoản MediCare';
  }
}

const styles = StyleSheet.create({
  content: {
    paddingHorizontal: 18,
    paddingTop: 12,
    paddingBottom: 34,
    gap: spacing.sm,
  },
  header: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  headerTitle: {
    ...typography.title,
    flexShrink: 1,
  },
  editButton: {
    minWidth: 48,
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  editLabel: typography.label,
  feedback: { ...typography.bodySmall, paddingHorizontal: spacing.sm },
  editField: { paddingHorizontal: spacing.md, paddingTop: spacing.sm },
  editFieldLabel: {
    ...typography.bodySmall,
    paddingHorizontal: spacing.md,
    marginTop: spacing.xs,
  },
  editInput: {
    ...typography.body,
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
  },
  deleteTitle: { paddingHorizontal: spacing.md, paddingTop: spacing.sm },
  pickerRow: { paddingHorizontal: spacing.md, marginTop: spacing.sm },
  genderRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
  },
  genderChoice: {
    minWidth: 72,
    minHeight: 48,
    paddingHorizontal: spacing.sm,
    borderWidth: 1,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  genderLabel: typography.label,
  cancelButton: {
    minHeight: 48,
    alignSelf: 'flex-end',
    paddingHorizontal: spacing.md,
    justifyContent: 'center',
  },
  identity: {
    minHeight: 88,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
    paddingVertical: spacing.xs,
  },
  identityText: { flex: 1, gap: spacing.xxs },
  avatar: {
    width: 64,
    height: 64,
    borderRadius: radius.pill,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  name: {
    ...typography.title,
    fontSize: 20,
    lineHeight: 27,
  },
  roleSubtitle: typography.bodySmall,
  medicalCard: {
    minHeight: 72,
    borderRadius: radius.sm,
    borderWidth: StyleSheet.hairlineWidth,
    borderLeftWidth: 4,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  medicalTitle: typography.title,
  medicalSubtitle: { ...typography.bodySmall, marginTop: 2 },
  flex: { flex: 1 },
  sectionLabel: {
    ...typography.section,
    fontSize: 17,
    lineHeight: 24,
    marginTop: spacing.xs,
  },
  infoCard: {
    borderRadius: radius.sm,
    overflow: 'hidden',
  },
  infoRow: {
    minHeight: 68,
    paddingHorizontal: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  infoLabel: { ...typography.bodySmall, fontSize: 13, lineHeight: 19 },
  infoValue: {
    ...typography.label,
    fontSize: 15,
    lineHeight: 22,
    marginTop: 2,
  },
  actionGroup: { borderRadius: radius.sm, overflow: 'hidden' },
  actionRow: {
    minHeight: 56,
    paddingHorizontal: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  actionLabel: { ...typography.label, flex: 1 },
  logoutButton: {
    minHeight: 52,
    borderRadius: radius.md,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.sm,
  },
  logoutText: { ...typography.label, fontSize: 16, lineHeight: 24 },
  pressed: { opacity: 0.78 },
});
