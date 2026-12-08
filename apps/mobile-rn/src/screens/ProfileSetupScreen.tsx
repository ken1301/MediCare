import React, { useRef, useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
  useWindowDimensions,
} from 'react-native';
import type { AuthSession } from '../api/auth';
import {
  createMyHealthProfile,
  HealthProfileGender,
  updateHealthProfile,
} from '../api/healthProfile';
import { ApiError } from '../api/http';
import { PickerShortcut } from '../components/PickerShortcut';
import {
  maskDisplayDate,
  parseDisplayDate,
  todayLocalIsoDate,
} from './localCalendarDate';
import { Glyph } from '../ui/Glyph';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export function ProfileSetupScreen({
  colors,
  session,
  onCompleted,
}: {
  colors: MediCareColors;
  session: AuthSession;
  onCompleted: (
    profileId: number,
    details: { fullName: string; dateOfBirth: string; gender: string },
  ) => void | Promise<void>;
}) {
  const { height, fontScale } = useWindowDimensions();
  const isCompact = height < 640 || fontScale >= 1.3;
  const [fullName, setFullName] = useState(session.user.fullName || '');
  const [dateOfBirth, setDateOfBirth] = useState('');
  const [gender, setGender] = useState<HealthProfileGender | null>(null);
  const [isSaving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const savedProfileId = useRef<number | null>(null);

  async function handleSubmit() {
    if (isSaving) return;
    const normalizedName = fullName.trim();
    const normalizedDate = parseDisplayDate(dateOfBirth);
    if (
      !normalizedName ||
      !normalizedDate ||
      normalizedDate < '1900-01-01' ||
      normalizedDate > todayLocalIsoDate() ||
      !gender
    ) {
      setError(
        'Vui lòng nhập họ tên, ngày sinh hợp lệ theo dạng DD/MM/YYYY và giới tính.',
      );
      return;
    }

    setError(null);
    setSaving(true);
    let profileSaved = false;
    try {
      const payload = {
        fullName: normalizedName,
        dateOfBirth: normalizedDate,
        gender,
      };
      const existingId = savedProfileId.current ?? session.profileId;
      const profile = existingId
        ? await updateHealthProfile(session.accessToken, existingId, payload)
        : await createMyHealthProfile(session.accessToken, payload);
      const profileId = profile.id ?? existingId;
      if (!profileId) throw new Error('Missing health profile ID.');
      savedProfileId.current = profileId;
      profileSaved = true;
      await onCompleted(profileId, payload);
    } catch (requestError) {
      setError(
        profileSaved
          ? 'Hồ sơ đã lưu. Chạm Tiếp tục để thử lưu lại phiên trên thiết bị.'
          : requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tạo hồ sơ. Vui lòng thử lại.',
      );
    } finally {
      setSaving(false);
    }
  }

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      style={[styles.root, { backgroundColor: colors.background }]}
    >
      <ScrollView
        keyboardShouldPersistTaps="handled"
        keyboardDismissMode="on-drag"
        contentContainerStyle={[
          styles.content,
          isCompact && styles.compactContent,
        ]}
      >
        <View style={[styles.logo, { backgroundColor: colors.primarySoft }]}>
          <Glyph name="profile" color={colors.primary} size={28} />
        </View>
        <Text style={[styles.title, { color: colors.text }]}>
          Hoàn tất hồ sơ sức khỏe
        </Text>
        <Text
          style={[
            styles.description,
            isCompact && styles.compactDescription,
            { color: colors.textSecondary },
          ]}
        >
          Thêm thông tin cơ bản để sử dụng các tính năng chăm sóc phù hợp.
        </Text>

        <Field
          label="Họ và tên"
          value={fullName}
          onChangeText={setFullName}
          colors={colors}
          placeholder="Nguyễn Văn A"
        />
        <PickerShortcut
          colors={colors}
          label="Ngày sinh"
          mode="date"
          format="display-date"
          value={dateOfBirth}
          fallbackDate={new Date(2000, 0, 1)}
          minimumDate={new Date(1900, 0, 1)}
          maximumDate={new Date()}
          onChange={setDateOfBirth}
          onChangeText={value =>
            setDateOfBirth(current => maskDisplayDate(value, current))
          }
          placeholder="DD/MM/YYYY"
          keyboardType="numeric"
          maxLength={10}
        />
        <Text style={[styles.helper, { color: colors.textSecondary }]}>
          Ngày sinh hợp lệ trong khoảng 01/01/1900 đến hôm nay.
        </Text>

        <Text style={[styles.label, { color: colors.textSecondary }]}>
          Giới tính
        </Text>
        <View style={[styles.genderRow, isCompact && styles.compactGenderRow]}>
          {(['MALE', 'FEMALE', 'OTHER'] as const).map(option => {
            const selected = gender === option;
            return (
              <Pressable
                key={option}
                accessibilityRole="radio"
                accessibilityState={{ selected }}
                accessibilityLabel={genderLabel(option)}
                onPress={() => setGender(option)}
                style={({ pressed }) => [
                  styles.genderOption,
                  {
                    backgroundColor: selected ? colors.primary : colors.surface,
                    borderColor: selected ? colors.primary : colors.outline,
                  },
                  pressed && styles.pressed,
                ]}
              >
                <Text
                  style={[
                    styles.genderText,
                    {
                      color: selected ? colors.onPrimary : colors.textSecondary,
                    },
                  ]}
                >
                  {genderLabel(option)}
                </Text>
              </Pressable>
            );
          })}
        </View>

        {error ? (
          <Text
            accessibilityRole="alert"
            style={[styles.error, { color: colors.error }]}
          >
            {error}
          </Text>
        ) : null}
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Tiếp tục"
          accessibilityHint="Lưu hồ sơ sức khỏe rồi vào ứng dụng"
          disabled={isSaving}
          onPress={handleSubmit}
          style={({ pressed }) => [
            styles.primaryButton,
            { backgroundColor: colors.primary },
            pressed && styles.pressed,
            isSaving && styles.disabled,
          ]}
        >
          {isSaving ? <ActivityIndicator color={colors.onPrimary} /> : null}
          <Text style={[styles.primaryText, { color: colors.onPrimary }]}>
            {isSaving ? 'Đang lưu...' : 'Tiếp tục'}
          </Text>
        </Pressable>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

function Field({
  label,
  value,
  onChangeText,
  colors,
  placeholder,
  keyboardType,
}: {
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  colors: MediCareColors;
  placeholder: string;
  keyboardType?: 'default' | 'numeric';
}) {
  return (
    <View style={styles.fieldGroup}>
      <Text style={[styles.label, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={label}
        autoCapitalize={label === 'Họ và tên' ? 'words' : 'none'}
        keyboardType={keyboardType}
        onChangeText={onChangeText}
        placeholder={placeholder}
        placeholderTextColor={colors.textMuted}
        style={[
          styles.input,
          {
            backgroundColor: colors.surface,
            borderColor: colors.outline,
            color: colors.text,
          },
        ]}
        value={value}
      />
    </View>
  );
}

function genderLabel(gender: HealthProfileGender) {
  return gender === 'MALE' ? 'Nam' : gender === 'FEMALE' ? 'Nữ' : 'Khác';
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { flexGrow: 1, padding: spacing.xl, paddingBottom: spacing.xxl },
  compactContent: {
    padding: spacing.md,
    paddingBottom: spacing.xl,
  },
  logo: {
    width: 56,
    height: 56,
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: spacing.md,
  },
  title: { ...typography.title, fontSize: 22, lineHeight: 30 },
  description: {
    ...typography.body,
    marginTop: spacing.xs,
    marginBottom: spacing.lg,
  },
  compactDescription: { marginBottom: spacing.md },
  fieldGroup: { marginBottom: spacing.md },
  label: { ...typography.label, marginBottom: spacing.xs },
  input: {
    minHeight: 56,
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.md,
    fontSize: 16,
  },
  helper: {
    ...typography.bodySmall,
    marginTop: spacing.xxs,
    marginBottom: spacing.lg,
  },
  genderRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.sm,
    marginBottom: spacing.lg,
  },
  compactGenderRow: { marginBottom: spacing.md },
  genderOption: {
    flexGrow: 1,
    minWidth: 88,
    minHeight: 52,
    borderRadius: radius.pill,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
  },
  genderText: { ...typography.label, textAlign: 'center' },
  error: { ...typography.bodySmall, marginBottom: spacing.md },
  primaryButton: {
    minHeight: 52,
    borderRadius: radius.pill,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.sm,
    marginTop: 'auto',
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  primaryText: { ...typography.label, fontSize: 16, lineHeight: 23 },
  pressed: { opacity: 0.78 },
  disabled: { opacity: 0.6 },
});
