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
import { register, type AuthSession } from '../api/auth';
import { ApiError } from '../api/http';
import { GoogleSignInError, signInWithGoogle } from '../auth/google';
import { saveSession, SecureStorageError } from '../auth/session';
import { Glyph } from '../ui/Glyph';
import { PolicyScreen } from './PolicyScreen';
import {
  MediCareColors,
  radius,
  spacing,
  typography,
  uiColors,
} from '../theme/tokens';

type RegisterScreenProps = {
  colors: MediCareColors;
  onBack: () => void;
  onAuthenticated: (session: AuthSession) => void;
};

export function RegisterScreen({
  colors,
  onBack,
  onAuthenticated,
}: RegisterScreenProps) {
  const { height, fontScale } = useWindowDimensions();
  const isCompact = height < 640 || fontScale >= 1.3;
  const emailInputRef = useRef<React.ElementRef<typeof TextInput> | null>(null);
  const phoneInputRef = useRef<React.ElementRef<typeof TextInput> | null>(null);
  const passwordInputRef = useRef<React.ElementRef<typeof TextInput> | null>(
    null,
  );
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [password, setPassword] = useState('');
  const [agreed, setAgreed] = useState(false);
  const [showPolicy, setShowPolicy] = useState(false);
  const [isLoading, setLoading] = useState(false);
  const submitting = useRef(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  async function handleRegister() {
    // The keyboard's Done key can submit again while the button is disabled.
    if (submitting.current) return;
    if (!fullName.trim() || !email.trim()) {
      setErrorMessage('Vui lòng nhập họ tên và email.');
      return;
    }
    if (password.length < 6) {
      setErrorMessage('Mật khẩu cần có ít nhất 6 ký tự.');
      return;
    }
    if (!agreed) {
      setErrorMessage('Xác nhận đã đọc thông tin sử dụng dữ liệu để tiếp tục.');
      return;
    }

    submitting.current = true;
    setLoading(true);
    setErrorMessage(null);
    try {
      const session = await register(
        email.trim(),
        password,
        fullName.trim(),
        phoneNumber.trim(),
      );
      await saveSession(session);
      onAuthenticated(session);
    } catch (error) {
      setErrorMessage(
        error instanceof SecureStorageError
          ? 'Đã tạo tài khoản nhưng chưa lưu được phiên trên thiết bị này. Quay lại và đăng nhập bằng tài khoản mới.'
          : error instanceof ApiError
          ? error.message
          : 'Không thể đăng ký. Vui lòng thử lại.',
      );
    } finally {
      submitting.current = false;
      setLoading(false);
    }
  }

  async function handleGoogleRegister() {
    setLoading(true);
    setErrorMessage(null);
    try {
      const session = await signInWithGoogle();
      await saveSession(session);
      onAuthenticated(session);
    } catch (error) {
      if (error instanceof GoogleSignInError && error.code === 'CANCELLED') {
        setErrorMessage('Bạn đã hủy đăng nhập bằng Google.');
      } else if (
        error instanceof GoogleSignInError &&
        error.code === 'UNAVAILABLE'
      ) {
        setErrorMessage(
          'Không thể kết nối mạng hoặc máy chủ. Vui lòng thử lại.',
        );
      } else if (error instanceof ApiError) {
        setErrorMessage(error.message);
      } else if (error instanceof SecureStorageError) {
        setErrorMessage(
          'Không thể lưu phiên đăng nhập an toàn trên thiết bị này.',
        );
      } else {
        setErrorMessage('Không thể đăng nhập bằng Google. Vui lòng thử lại.');
      }
    } finally {
      setLoading(false);
    }
  }

  if (showPolicy)
    return <PolicyScreen colors={colors} onBack={() => setShowPolicy(false)} />;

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
          Tạo tài khoản
        </Text>
        <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
          Điền thông tin để bắt đầu chăm sóc gia đình cùng MediCare.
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
          <Field
            colors={colors}
            label="Họ và tên"
            value={fullName}
            onChangeText={setFullName}
            placeholder="Nguyễn Văn A"
            returnKeyType="next"
            onSubmitEditing={() => emailInputRef.current?.focus()}
          />
          <Field
            colors={colors}
            label="Email"
            value={email}
            onChangeText={setEmail}
            placeholder="email@vi-du.com"
            keyboardType="email-address"
            inputRef={emailInputRef}
            returnKeyType="next"
            onSubmitEditing={() => phoneInputRef.current?.focus()}
          />
          <Field
            colors={colors}
            label="Số điện thoại"
            value={phoneNumber}
            onChangeText={setPhoneNumber}
            placeholder="0901234567"
            keyboardType="phone-pad"
            inputRef={phoneInputRef}
            returnKeyType="next"
            onSubmitEditing={() => passwordInputRef.current?.focus()}
          />
          <Field
            colors={colors}
            label="Mật khẩu"
            value={password}
            onChangeText={setPassword}
            placeholder="Tối thiểu 6 ký tự"
            secureTextEntry
            inputRef={passwordInputRef}
            returnKeyType="done"
            onSubmitEditing={handleRegister}
          />

          <Pressable
            accessibilityLabel="Đã đọc thông tin sử dụng dữ liệu bản demo"
            accessibilityRole="checkbox"
            accessibilityState={{ checked: agreed }}
            onPress={() => setAgreed(value => !value)}
            style={({ pressed }) => [
              styles.termsRow,
              isCompact && styles.compactTermsRow,
              pressed && styles.pressed,
            ]}
          >
            <View
              style={[
                styles.checkbox,
                {
                  borderColor: agreed ? colors.primary : colors.outline,
                  backgroundColor: agreed ? colors.primary : colors.surface,
                },
              ]}
            >
              {agreed ? (
                <Glyph name="check" color={uiColors.onPrimary} size={16} />
              ) : null}
            </View>
            <Text style={[styles.terms, { color: colors.textSecondary }]}>
              Tôi đã đọc thông tin sử dụng dữ liệu bản demo.
            </Text>
          </Pressable>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Xem thông tin sử dụng dữ liệu"
            onPress={() => setShowPolicy(true)}
            style={({ pressed }) => [
              styles.termsLinkButton,
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.termsLink, { color: colors.primary }]}>
              Xem thông tin sử dụng dữ liệu
            </Text>
          </Pressable>

          {errorMessage ? (
            <Text
              accessibilityRole="alert"
              style={[styles.error, { color: colors.error }]}
            >
              {errorMessage}
            </Text>
          ) : null}

          <Pressable
            accessibilityLabel={isLoading ? 'Đang đăng ký' : 'Đăng ký'}
            accessibilityRole="button"
            disabled={isLoading}
            onPress={handleRegister}
            style={({ pressed }) => [
              styles.primaryButton,
              { backgroundColor: colors.primary },
              pressed && styles.pressed,
              isLoading && styles.disabled,
            ]}
          >
            <View style={styles.primaryButtonContent}>
              <Text style={styles.primaryText}>
                {isLoading ? 'Đang đăng ký…' : 'Đăng ký'}
              </Text>
              {!isLoading ? (
                <Glyph name="arrowRight" color={uiColors.onPrimary} size={20} />
              ) : null}
            </View>
          </Pressable>

          <View
            style={[styles.dividerRow, isCompact && styles.compactDividerRow]}
          >
            <View
              style={[styles.divider, { backgroundColor: colors.surfaceMuted }]}
            />
            <Text style={[styles.dividerText, { color: colors.textMuted }]}>
              hoặc
            </Text>
            <View
              style={[styles.divider, { backgroundColor: colors.surfaceMuted }]}
            />
          </View>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Đăng ký bằng Google"
            disabled={isLoading}
            onPress={handleGoogleRegister}
            style={({ pressed }) => [
              styles.googleButton,
              { borderColor: colors.border },
              pressed && styles.pressed,
              isLoading && styles.disabled,
            ]}
          >
            <Text accessibilityElementsHidden style={styles.googleIcon}>
              G
            </Text>
            <Text style={[styles.googleText, { color: colors.text }]}>
              Đăng ký bằng Google
            </Text>
          </Pressable>
        </View>

        <View style={[styles.footerRow, isCompact && styles.compactFooterRow]}>
          <Text style={[styles.footerPrompt, { color: colors.textSecondary }]}>
            Đã có tài khoản?
          </Text>
          <Pressable
            accessibilityLabel="Quay lại đăng nhập"
            accessibilityRole="button"
            onPress={onBack}
            style={({ pressed }) => [
              styles.footerButton,
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.footerAction, { color: colors.primary }]}>
              Đăng nhập
            </Text>
          </Pressable>
        </View>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

function Field({
  colors,
  label,
  value,
  onChangeText,
  placeholder,
  keyboardType,
  secureTextEntry,
  inputRef,
  returnKeyType,
  onSubmitEditing,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  placeholder: string;
  keyboardType?: 'email-address' | 'phone-pad';
  secureTextEntry?: boolean;
  inputRef?: React.Ref<React.ElementRef<typeof TextInput>>;
  returnKeyType?: 'next' | 'done';
  onSubmitEditing?: () => void;
}) {
  return (
    <View style={styles.field}>
      <Text style={[styles.label, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        ref={inputRef}
        accessibilityLabel={label}
        autoCapitalize={label === 'Họ và tên' ? 'words' : 'none'}
        autoComplete={
          label === 'Email'
            ? 'email'
            : label === 'Mật khẩu'
            ? 'new-password'
            : label === 'Số điện thoại'
            ? 'tel'
            : 'name'
        }
        keyboardType={keyboardType}
        onChangeText={onChangeText}
        onSubmitEditing={onSubmitEditing}
        placeholder={placeholder}
        placeholderTextColor={colors.outline}
        returnKeyType={returnKeyType ?? 'default'}
        secureTextEntry={secureTextEntry}
        style={[
          styles.input,
          { backgroundColor: colors.surfaceMuted, color: colors.text },
        ]}
        value={value}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: {
    flexGrow: 1,
    paddingHorizontal: spacing.xl,
    paddingTop: spacing.lg,
    paddingBottom: spacing.xxl,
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
  field: { marginBottom: spacing.sm },
  label: { ...typography.label, marginBottom: spacing.xs },
  input: {
    borderRadius: radius.md,
    fontSize: 16,
    minHeight: 56,
    paddingHorizontal: spacing.md,
  },
  termsRow: {
    alignItems: 'center',
    flexDirection: 'row',
    minHeight: 48,
    marginBottom: spacing.lg,
  },
  compactTermsRow: { marginBottom: spacing.md },
  checkbox: {
    alignItems: 'center',
    borderRadius: 5,
    borderWidth: 2,
    height: 22,
    justifyContent: 'center',
    marginRight: spacing.sm,
    width: 22,
  },
  terms: { flex: 1, fontSize: 14, lineHeight: 21 },
  termsLink: { fontWeight: '600' },
  termsLinkButton: { minHeight: 44, justifyContent: 'center' },
  error: { fontSize: 14, lineHeight: 21, marginBottom: spacing.md },
  primaryButton: {
    alignItems: 'center',
    borderRadius: radius.pill,
    minHeight: 52,
    justifyContent: 'center',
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
    flexShrink: 1,
    lineHeight: 23,
    textAlign: 'center',
  },
  dividerRow: {
    alignItems: 'center',
    flexDirection: 'row',
    gap: spacing.md,
    marginVertical: spacing.lg,
  },
  compactDividerRow: { marginVertical: spacing.md },
  divider: { flex: 1, height: 1 },
  dividerText: typography.bodySmall,
  googleButton: {
    alignItems: 'center',
    borderRadius: radius.pill,
    borderWidth: 1,
    flexDirection: 'row',
    minHeight: 52,
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  googleIcon: {
    color: uiColors.googleBlue,
    fontSize: 22,
    fontWeight: '700',
    marginRight: spacing.md,
  },
  googleText: {
    ...typography.label,
    fontSize: 16,
    lineHeight: 23,
    flexShrink: 1,
    textAlign: 'center',
  },
  footerRow: {
    alignItems: 'center',
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'center',
    marginTop: spacing.lg,
  },
  compactFooterRow: { marginTop: spacing.md },
  footerPrompt: typography.bodySmall,
  footerButton: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
  },
  footerAction: typography.label,
  pressed: { opacity: 0.72 },
  disabled: { opacity: 0.6 },
});
