import React, { useState } from 'react';
import {
  Alert,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { register } from '../api/auth';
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
  onAuthenticated?: (
    session: Awaited<ReturnType<typeof signInWithGoogle>>,
  ) => void;
};

export function RegisterScreen({
  colors,
  onBack,
  onAuthenticated,
}: RegisterScreenProps) {
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [password, setPassword] = useState('');
  const [agreed, setAgreed] = useState(false);
  const [showPolicy, setShowPolicy] = useState(false);
  const [isLoading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  async function handleRegister() {
    if (!fullName.trim() || !email.trim() || password.length < 6) {
      setErrorMessage(
        'Vui lòng nhập đủ thông tin và mật khẩu tối thiểu 6 ký tự.',
      );
      return;
    }
    if (!agreed) {
      setErrorMessage('Vui lòng đọc thông tin sử dụng dữ liệu bản demo.');
      return;
    }

    setLoading(true);
    setErrorMessage(null);
    try {
      await register(
        email.trim(),
        password,
        fullName.trim(),
        phoneNumber.trim(),
      );
      Alert.alert(
        'Đăng ký thành công',
        'Bạn có thể đăng nhập bằng tài khoản mới.',
      );
      onBack();
    } catch (error) {
      setErrorMessage(
        error instanceof ApiError
          ? error.message
          : 'Không thể đăng ký. Vui lòng thử lại.',
      );
    } finally {
      setLoading(false);
    }
  }

  async function handleGoogleRegister() {
    setLoading(true);
    setErrorMessage(null);
    try {
      const session = await signInWithGoogle();
      await saveSession(session);
      onAuthenticated?.(session);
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
      behavior={Platform.OS === 'ios' ? 'padding' : undefined}
      style={[styles.root, { backgroundColor: colors.background }]}
    >
      <ScrollView
        contentContainerStyle={styles.content}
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
          <Text style={[styles.backText, { color: colors.text }]}>‹</Text>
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
            {
              backgroundColor: colors.surface,
              borderColor: colors.surfaceMuted,
            },
          ]}
        >
          <Field
            colors={colors}
            label="Họ và tên"
            value={fullName}
            onChangeText={setFullName}
            placeholder="Nguyễn Văn A"
          />
          <Field
            colors={colors}
            label="Email"
            value={email}
            onChangeText={setEmail}
            placeholder="email@vi-du.com"
            keyboardType="email-address"
          />
          <Field
            colors={colors}
            label="Số điện thoại"
            value={phoneNumber}
            onChangeText={setPhoneNumber}
            placeholder="0901234567"
            keyboardType="phone-pad"
          />
          <Field
            colors={colors}
            label="Mật khẩu"
            value={password}
            onChangeText={setPassword}
            placeholder="Tối thiểu 6 ký tự"
            secureTextEntry
          />

          <Pressable
            accessibilityLabel="Đã đọc thông tin sử dụng dữ liệu bản demo"
            accessibilityRole="checkbox"
            accessibilityState={{ checked: agreed }}
            onPress={() => setAgreed(value => !value)}
            style={({ pressed }) => [
              styles.termsRow,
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

          <View style={styles.dividerRow}>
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
              { borderColor: colors.surfaceMuted },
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

        <View style={styles.footerRow}>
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
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  placeholder: string;
  keyboardType?: 'email-address' | 'phone-pad';
  secureTextEntry?: boolean;
}) {
  return (
    <View style={styles.field}>
      <Text style={[styles.label, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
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
        placeholder={placeholder}
        placeholderTextColor={colors.outline}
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
  backButton: { minHeight: 48, justifyContent: 'center', width: 48 },
  backText: { fontSize: 40, fontWeight: '300', lineHeight: 40 },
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
  field: { marginBottom: spacing.md },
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
  error: { fontSize: 14, lineHeight: 21, marginBottom: spacing.md },
  primaryButton: {
    alignItems: 'center',
    borderRadius: radius.pill,
    minHeight: 52,
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  primaryButtonContent: { alignItems: 'center', flexDirection: 'row', gap: 8 },
  primaryText: {
    ...typography.label,
    color: uiColors.onPrimary,
    fontSize: 16,
    lineHeight: 23,
  },
  dividerRow: {
    alignItems: 'center',
    flexDirection: 'row',
    gap: spacing.md,
    marginVertical: spacing.lg,
  },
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
