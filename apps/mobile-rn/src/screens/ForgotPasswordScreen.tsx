import React, { useRef, useState } from 'react';
import {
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
import { ApiError } from '../api/http';
import { requestPasswordReset, resetPassword } from '../api/auth';
import { Glyph } from '../ui/Glyph';
import {
  MediCareColors,
  radius,
  spacing,
  typography,
  uiColors,
} from '../theme/tokens';

type ForgotPasswordScreenProps = {
  colors: MediCareColors;
  onBack: () => void;
};

export function ForgotPasswordScreen({
  colors,
  onBack,
}: ForgotPasswordScreenProps) {
  const { height, fontScale } = useWindowDimensions();
  const isCompact = height < 640 || fontScale >= 1.3;
  const newPasswordInputRef = useRef<React.ElementRef<typeof TextInput> | null>(
    null,
  );
  const confirmPasswordInputRef = useRef<React.ElementRef<
    typeof TextInput
  > | null>(null);
  const [email, setEmail] = useState('');
  const [otp, setOtp] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [codeSent, setCodeSent] = useState(false);
  const [isLoading, setLoading] = useState(false);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  async function sendCode() {
    if (!email.trim()) {
      setSuccessMessage(null);
      setErrorMessage('Vui lòng nhập email.');
      return;
    }
    setLoading(true);
    setErrorMessage(null);
    setSuccessMessage(null);
    try {
      await requestPasswordReset(email.trim());
      setCodeSent(true);
      setSuccessMessage('Mã OTP đã được gửi. Kiểm tra email để tiếp tục.');
    } catch (error) {
      setErrorMessage(
        error instanceof ApiError ? error.message : 'Không thể gửi mã OTP.',
      );
    } finally {
      setLoading(false);
    }
  }

  async function confirmReset() {
    if (
      otp.length !== 6 ||
      newPassword.length < 6 ||
      newPassword !== confirmPassword
    ) {
      setSuccessMessage(null);
      setErrorMessage('Kiểm tra mã OTP và mật khẩu xác nhận.');
      return;
    }
    setLoading(true);
    setErrorMessage(null);
    setSuccessMessage(null);
    try {
      await resetPassword(email.trim(), otp, newPassword, confirmPassword);
      setSuccessMessage('Đổi mật khẩu thành công. Bạn có thể đăng nhập lại.');
    } catch (error) {
      setErrorMessage(
        error instanceof ApiError ? error.message : 'Không thể đổi mật khẩu.',
      );
    } finally {
      setLoading(false);
    }
  }

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      style={[styles.root, { backgroundColor: colors.background }]}
    >
      <ScrollView
        contentContainerStyle={[
          styles.content,
          isCompact && styles.compactContent,
        ]}
        keyboardDismissMode="on-drag"
        keyboardShouldPersistTaps="handled"
        showsVerticalScrollIndicator={false}
      >
        <Pressable
          accessibilityLabel="Quay lại"
          accessibilityRole="button"
          onPress={onBack}
          style={({ pressed }) => [
            styles.backButton,
            pressed && styles.pressed,
          ]}
        >
          <Glyph name="arrowLeft" color={colors.text} size={24} />
        </Pressable>
        <Text style={[styles.title, { color: colors.text }]}>
          {codeSent ? 'Đặt lại mật khẩu' : 'Quên mật khẩu?'}
        </Text>
        <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
          {codeSent
            ? `Nhập mã đã gửi đến ${email.trim()} để tiếp tục.`
            : 'Nhập email để nhận mã đặt lại mật khẩu.'}
        </Text>

        <View
          style={[
            styles.card,
            isCompact && styles.compactCard,
            {
              backgroundColor: colors.surface,
              borderColor: colors.border,
            },
          ]}
        >
          <Text style={[styles.label, { color: colors.textSecondary }]}>
            Email
          </Text>
          <TextInput
            accessibilityLabel="Email"
            autoCapitalize="none"
            autoComplete="email"
            editable={!codeSent}
            keyboardType="email-address"
            onChangeText={setEmail}
            placeholder="email@vi-du.com"
            placeholderTextColor={colors.outline}
            returnKeyType={codeSent ? 'done' : 'send'}
            onSubmitEditing={codeSent ? undefined : sendCode}
            style={[
              styles.input,
              { backgroundColor: colors.surfaceMuted, color: colors.text },
            ]}
            value={email}
          />
          {codeSent ? (
            <>
              <Text style={[styles.label, { color: colors.textSecondary }]}>
                Mã OTP
              </Text>
              <TextInput
                accessibilityLabel="Mã OTP"
                onSubmitEditing={() => newPasswordInputRef.current?.focus()}
                keyboardType="number-pad"
                maxLength={6}
                onChangeText={value => setOtp(value.replace(/\D/g, ''))}
                returnKeyType="next"
                placeholder="123456"
                placeholderTextColor={colors.outline}
                textContentType="oneTimeCode"
                style={[
                  styles.input,
                  { backgroundColor: colors.surfaceMuted, color: colors.text },
                ]}
                value={otp}
              />
              <Text style={[styles.label, { color: colors.textSecondary }]}>
                Mật khẩu mới
              </Text>
              <TextInput
                ref={newPasswordInputRef}
                accessibilityLabel="Mật khẩu mới"
                autoComplete="new-password"
                autoCapitalize="none"
                onChangeText={setNewPassword}
                onSubmitEditing={() => confirmPasswordInputRef.current?.focus()}
                returnKeyType="next"
                placeholder="Tối thiểu 6 ký tự"
                placeholderTextColor={colors.outline}
                secureTextEntry
                style={[
                  styles.input,
                  { backgroundColor: colors.surfaceMuted, color: colors.text },
                ]}
                value={newPassword}
              />
              <Text style={[styles.label, { color: colors.textSecondary }]}>
                Xác nhận mật khẩu mới
              </Text>
              <TextInput
                ref={confirmPasswordInputRef}
                accessibilityLabel="Xác nhận mật khẩu mới"
                autoComplete="new-password"
                autoCapitalize="none"
                onChangeText={setConfirmPassword}
                onSubmitEditing={confirmReset}
                placeholder="Nhập lại mật khẩu mới"
                placeholderTextColor={colors.outline}
                returnKeyType="done"
                secureTextEntry
                style={[
                  styles.input,
                  { backgroundColor: colors.surfaceMuted, color: colors.text },
                ]}
                value={confirmPassword}
              />
            </>
          ) : null}

          {successMessage ? (
            <Text
              accessibilityRole="alert"
              style={[styles.success, { color: colors.success }]}
            >
              {successMessage}
            </Text>
          ) : null}
          {errorMessage ? (
            <Text
              accessibilityRole="alert"
              style={[styles.error, { color: colors.error }]}
            >
              {errorMessage}
            </Text>
          ) : null}
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={
              codeSent ? 'Xác nhận đổi mật khẩu' : 'Gửi mã OTP'
            }
            disabled={isLoading}
            onPress={codeSent ? confirmReset : sendCode}
            style={({ pressed }) => [
              styles.primaryButton,
              { backgroundColor: colors.primary },
              pressed && styles.pressed,
              isLoading && styles.disabled,
            ]}
          >
            <View style={styles.primaryButtonContent}>
              <Text style={styles.primaryText}>
                {isLoading
                  ? 'Đang xử lý…'
                  : codeSent
                  ? 'Xác nhận đổi mật khẩu'
                  : 'Gửi mã OTP'}
              </Text>
              {!isLoading ? (
                <Glyph name="arrowRight" color={uiColors.onPrimary} size={20} />
              ) : null}
            </View>
          </Pressable>
          {codeSent ? (
            <Pressable
              accessibilityLabel="Gửi lại mã OTP"
              accessibilityRole="button"
              disabled={isLoading}
              onPress={sendCode}
              style={({ pressed }) => [
                styles.resend,
                pressed && styles.pressed,
                isLoading && styles.disabled,
              ]}
            >
              <Text style={[styles.resendText, { color: colors.primary }]}>
                Gửi lại mã OTP
              </Text>
            </Pressable>
          ) : null}
        </View>

        <Pressable
          accessibilityLabel="Quay lại đăng nhập"
          accessibilityRole="button"
          onPress={onBack}
          style={({ pressed }) => [
            styles.backToLogin,
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.backToLoginText, { color: colors.primary }]}>
            Quay lại đăng nhập
          </Text>
        </Pressable>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: {
    flexGrow: 1,
    alignSelf: 'center',
    maxWidth: 600,
    paddingHorizontal: spacing.xl,
    paddingTop: spacing.lg,
    paddingBottom: spacing.xxl,
    width: '100%',
  },
  compactContent: {
    paddingHorizontal: spacing.md,
    paddingTop: spacing.xs,
    paddingBottom: spacing.lg,
  },
  backButton: {
    alignItems: 'center',
    minHeight: 48,
    justifyContent: 'center',
    width: 48,
  },
  title: {
    ...typography.title,
    fontSize: 22,
    lineHeight: 30,
    marginTop: spacing.sm,
  },
  subtitle: { ...typography.body, marginTop: spacing.xs },
  card: {
    borderRadius: radius.lg,
    borderWidth: 1,
    marginTop: spacing.lg,
    padding: spacing.lg,
  },
  compactCard: { padding: spacing.md },
  label: {
    ...typography.label,
    marginBottom: spacing.xs,
    marginTop: spacing.md,
  },
  input: {
    borderRadius: radius.md,
    fontSize: 16,
    minHeight: 56,
    paddingHorizontal: spacing.md,
  },
  success: { fontSize: 14, lineHeight: 21, marginTop: spacing.md },
  error: { fontSize: 14, lineHeight: 21, marginTop: spacing.md },
  primaryButton: {
    alignItems: 'center',
    borderRadius: radius.pill,
    minHeight: 52,
    justifyContent: 'center',
    marginTop: spacing.lg,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  primaryButtonContent: {
    alignItems: 'center',
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  primaryText: {
    ...typography.label,
    color: uiColors.onPrimary,
    fontSize: 16,
    lineHeight: 23,
    flexShrink: 1,
    textAlign: 'center',
  },
  resend: {
    alignSelf: 'center',
    minHeight: 48,
    justifyContent: 'center',
    marginTop: spacing.sm,
    paddingHorizontal: spacing.sm,
  },
  resendText: typography.label,
  backToLogin: {
    alignSelf: 'center',
    minHeight: 48,
    justifyContent: 'center',
    marginTop: spacing.lg,
    paddingHorizontal: spacing.sm,
  },
  backToLoginText: typography.label,
  pressed: { opacity: 0.72 },
  disabled: { opacity: 0.6 },
});
