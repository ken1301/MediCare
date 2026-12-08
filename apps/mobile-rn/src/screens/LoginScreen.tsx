import React, { useRef, useState } from 'react';
import {
  Image,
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
import { AuthSession, login } from '../api/auth';
import { saveSession, SecureStorageError } from '../auth/session';
import { ApiError } from '../api/http';
import { GoogleSignInError, signInWithGoogle } from '../auth/google';
import {
  MediCareColors,
  radius,
  spacing,
  typography,
  uiColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';

const logo = require('../assets/medicare_logo_house.png');

type LoginScreenProps = {
  colors: MediCareColors;
  sessionNotice?: string | null;
  onAuthenticated: (session: AuthSession) => void;
  onOpenRegister: () => void;
  onOpenForgotPassword: () => void;
};

export function LoginScreen({
  colors,
  sessionNotice,
  onAuthenticated,
  onOpenRegister,
  onOpenForgotPassword,
}: LoginScreenProps) {
  const { width, height, fontScale } = useWindowDimensions();
  const isNarrow = width > 0 && width <= 360;
  const isCompact = height < 640 || fontScale >= 1.3;
  const passwordInputRef = useRef<React.ElementRef<typeof TextInput> | null>(
    null,
  );
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [isPasswordVisible, setPasswordVisible] = useState(false);
  const [focused, setFocused] = useState<'email' | 'password' | null>(null);
  const [isLoading, setLoading] = useState(false);
  const [emailError, setEmailError] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  async function handleLogin() {
    const normalizedEmail = email.trim();
    setEmailError(null);
    setErrorMessage(null);
    if (!normalizedEmail || !password) {
      setErrorMessage('Vui lòng nhập email và mật khẩu.');
      return;
    }
    if (
      normalizedEmail.length > 255 ||
      !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(normalizedEmail)
    ) {
      setEmailError('Nhập email theo dạng ten@vi-du.com.');
      return;
    }

    setLoading(true);
    try {
      const session = await login(normalizedEmail, password);
      await saveSession(session);
      onAuthenticated(session);
    } catch (error) {
      setErrorMessage(
        error instanceof SecureStorageError
          ? 'Không thể lưu phiên đăng nhập an toàn trên thiết bị này.'
          : error instanceof ApiError
          ? error.status === 401
            ? 'Email hoặc mật khẩu không chính xác.'
            : error.message
          : 'Không thể kết nối máy chủ. Vui lòng thử lại.',
      );
    } finally {
      setLoading(false);
    }
  }

  async function handleGoogleLogin() {
    setLoading(true);
    setEmailError(null);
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
          isNarrow && styles.narrowContent,
          isCompact && styles.compactContent,
        ]}
        showsVerticalScrollIndicator={false}
      >
        <View
          style={[styles.brandBlock, isCompact && styles.compactBrandBlock]}
        >
          <View
            accessible
            accessibilityLabel="MediCare"
            style={styles.brandLogo}
          >
            <View
              style={[styles.logoTile, { backgroundColor: colors.primarySoft }]}
            >
              <Image
                accessible={false}
                source={logo}
                resizeMode="contain"
                style={styles.logo}
              />
            </View>
            <View>
              <Text style={[styles.wordmark, { color: colors.primary }]}>
                MediCare
              </Text>
              <Text style={[styles.tagline, { color: colors.textSecondary }]}>
                Sức khỏe cả nhà, một nơi
              </Text>
            </View>
          </View>
          <Text style={[styles.welcome, { color: colors.text }]}>
            Chào mừng trở lại
          </Text>
          <Text style={[styles.welcomeNote, { color: colors.textMuted }]}>
            Đăng nhập để xem lịch chăm sóc của gia đình.
          </Text>
        </View>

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
          <FieldLabel colors={colors} text="Email" />
          <View
            style={[
              styles.inputShell,
              isNarrow && styles.narrowInputShell,
              {
                backgroundColor: colors.surface,
                borderColor: emailError
                  ? colors.error
                  : focused === 'email'
                  ? colors.primary
                  : colors.border,
              },
            ]}
          >
            <View
              style={[styles.inputIcon, isNarrow && styles.narrowInputIcon]}
            >
              <Glyph color={colors.textMuted} name="mail" size={22} />
            </View>
            <TextInput
              accessibilityLabel="Email"
              autoCapitalize="none"
              autoComplete="email"
              keyboardType="email-address"
              onChangeText={value => {
                setEmail(value);
                setEmailError(null);
              }}
              onSubmitEditing={() => passwordInputRef.current?.focus()}
              onFocus={() => setFocused('email')}
              onBlur={() => setFocused(null)}
              placeholder="email@vi-du.com"
              placeholderTextColor={colors.textSecondary}
              returnKeyType="next"
              style={[styles.input, { color: colors.text }]}
              textContentType="emailAddress"
              value={email}
            />
          </View>
          {emailError ? (
            <Text
              accessibilityRole="alert"
              accessibilityLiveRegion="polite"
              style={[styles.fieldError, { color: colors.error }]}
            >
              {emailError}
            </Text>
          ) : null}

          <FieldLabel colors={colors} text="Mật khẩu" />
          <View
            style={[
              styles.inputShell,
              isNarrow && styles.narrowInputShell,
              {
                backgroundColor: colors.surface,
                borderColor:
                  focused === 'password' ? colors.primary : colors.border,
              },
            ]}
          >
            <View
              style={[styles.inputIcon, isNarrow && styles.narrowInputIcon]}
            >
              <Glyph color={colors.textMuted} name="lock" size={22} />
            </View>
            <TextInput
              accessibilityLabel="Mật khẩu"
              autoCapitalize="none"
              ref={passwordInputRef}
              onChangeText={setPassword}
              onSubmitEditing={handleLogin}
              onFocus={() => setFocused('password')}
              onBlur={() => setFocused(null)}
              placeholder="••••••••"
              placeholderTextColor={colors.textSecondary}
              returnKeyType="done"
              secureTextEntry={!isPasswordVisible}
              style={[
                styles.input,
                styles.passwordInput,
                { color: colors.text },
              ]}
              textContentType="password"
              value={password}
            />
            <Pressable
              accessibilityLabel={
                isPasswordVisible ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'
              }
              accessibilityRole="button"
              hitSlop={8}
              onPress={() => setPasswordVisible(value => !value)}
              style={({ pressed }) => [
                styles.eyeButton,
                pressed && styles.pressed,
              ]}
            >
              <Glyph color={colors.textMuted} name="eye" size={24} />
            </Pressable>
          </View>

          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Quên mật khẩu?"
            onPress={onOpenForgotPassword}
            style={({ pressed }) => [
              styles.forgotButton,
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.forgotText, { color: colors.primary }]}>
              Quên mật khẩu?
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

          {sessionNotice ? (
            <Text
              accessibilityRole="alert"
              style={[styles.sessionNotice, { color: colors.primary }]}
            >
              {sessionNotice}
            </Text>
          ) : null}

          <Pressable
            accessibilityRole="button"
            accessibilityLabel={isLoading ? 'Đang đăng nhập' : 'Đăng nhập'}
            disabled={isLoading}
            onPress={handleLogin}
            style={({ pressed }) => [
              styles.primaryButton,
              { backgroundColor: colors.primary },
              pressed && styles.pressed,
              isLoading && styles.disabled,
            ]}
          >
            <View style={styles.primaryButtonContent}>
              <Text style={styles.primaryButtonText}>
                {isLoading ? 'Đang đăng nhập…' : 'Đăng nhập'}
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
              style={[styles.divider, { backgroundColor: colors.border }]}
            />
            <Text style={[styles.dividerText, { color: colors.textMuted }]}>
              hoặc
            </Text>
            <View
              style={[styles.divider, { backgroundColor: colors.border }]}
            />
          </View>

          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Đăng nhập bằng Google"
            disabled={isLoading}
            onPress={handleGoogleLogin}
            style={({ pressed }) => [
              styles.googleButton,
              { borderColor: colors.border, backgroundColor: colors.surface },
              pressed && styles.pressed,
              isLoading && styles.disabled,
            ]}
          >
            <Text accessibilityElementsHidden style={styles.googleIcon}>
              G
            </Text>
            <Text style={[styles.googleText, { color: colors.text }]}>
              Đăng nhập bằng Google
            </Text>
          </Pressable>
        </View>

        <View
          style={[styles.registerRow, isCompact && styles.compactRegisterRow]}
        >
          <Text
            style={[styles.registerPrompt, { color: colors.textSecondary }]}
          >
            Chưa có tài khoản?
          </Text>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Đăng ký"
            onPress={onOpenRegister}
            style={({ pressed }) => [pressed && styles.pressed]}
          >
            <Text style={[styles.registerAction, { color: colors.primary }]}>
              Đăng ký
            </Text>
          </Pressable>
        </View>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

function FieldLabel({
  colors,
  text,
}: {
  colors: MediCareColors;
  text: string;
}) {
  return (
    <Text style={[styles.fieldLabel, { color: colors.textSecondary }]}>
      {text}
    </Text>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: {
    alignSelf: 'center',
    flexGrow: 1,
    maxWidth: 600,
    paddingHorizontal: spacing.xl,
    paddingTop: spacing.lg,
    paddingBottom: spacing.xxl,
    width: '100%',
  },
  narrowContent: { paddingHorizontal: spacing.md },
  compactContent: { paddingTop: spacing.md },
  brandBlock: { marginBottom: spacing.xl, gap: spacing.xs },
  compactBrandBlock: { marginBottom: spacing.md },
  brandLogo: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    marginBottom: spacing.lg,
  },
  logoTile: {
    width: 52,
    height: 52,
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  logo: { height: 38, width: 40 },
  wordmark: { ...typography.title, fontSize: 22, lineHeight: 28 },
  tagline: { ...typography.bodySmall, fontSize: 13, lineHeight: 18 },
  welcome: { ...typography.headline },
  welcomeNote: typography.body,
  card: {
    borderRadius: radius.lg,
    borderWidth: 1,
    padding: spacing.lg,
  },
  compactCard: { padding: spacing.md },
  fieldLabel: { ...typography.label, marginBottom: spacing.xs },
  inputShell: {
    alignItems: 'center',
    borderRadius: radius.md,
    borderWidth: 1,
    flexDirection: 'row',
    minHeight: 56,
    marginBottom: spacing.md,
    paddingHorizontal: spacing.md,
  },
  narrowInputShell: { paddingHorizontal: spacing.sm },
  inputIcon: {
    alignItems: 'center',
    justifyContent: 'center',
    marginRight: spacing.md,
    width: 28,
  },
  narrowInputIcon: { marginRight: spacing.sm, width: 24 },
  input: { flex: 1, fontSize: 16, minHeight: 52, paddingVertical: 0 },
  passwordInput: { paddingRight: 4 },
  eyeButton: {
    alignItems: 'center',
    justifyContent: 'center',
    minHeight: 48,
    minWidth: 48,
  },
  forgotButton: {
    alignSelf: 'flex-end',
    minHeight: 48,
    justifyContent: 'center',
    marginBottom: spacing.xs,
  },
  forgotText: typography.label,
  error: { fontSize: 14, lineHeight: 20, marginBottom: spacing.md },
  fieldError: {
    ...typography.bodySmall,
    marginTop: -spacing.xxs,
    marginBottom: spacing.sm,
  },
  sessionNotice: {
    fontSize: 15,
    fontWeight: '600',
    lineHeight: 21,
    marginBottom: spacing.md,
  },
  primaryButton: {
    alignItems: 'center',
    borderRadius: radius.md,
    minHeight: 52,
    justifyContent: 'center',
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
  primaryButtonText: {
    color: uiColors.onPrimary,
    ...typography.label,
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
    borderRadius: radius.md,
    borderWidth: 1,
    flexDirection: 'row',
    minHeight: 52,
    justifyContent: 'center',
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
    textAlign: 'center',
    flexShrink: 1,
  },
  registerRow: {
    alignItems: 'center',
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'center',
    columnGap: spacing.xxs,
    marginTop: spacing.xl,
  },
  compactRegisterRow: { marginTop: spacing.md },
  registerPrompt: typography.bodySmall,
  registerAction: typography.label,
  pressed: { opacity: 0.72 },
  disabled: { opacity: 0.6 },
});
