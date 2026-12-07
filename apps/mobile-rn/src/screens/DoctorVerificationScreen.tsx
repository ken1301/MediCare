import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Keyboard,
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
  getMyDoctorVerification,
  submitDoctorVerification,
  type DoctorVerification,
  type PickedDocument,
  uploadDoctorVerificationDocument,
} from '../api/doctorVerification';
import { ApiError } from '../api/http';
import { pickDoctorVerificationDocument } from '../native/documentPicker';
import { displayIsoDate } from './localCalendarDate';
import {
  cardSurface,
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';

export function DoctorVerificationScreen({
  colors,
  accessToken,
  onBack,
}: {
  colors: MediCareColors;
  accessToken: string;
  onBack: () => void;
}) {
  const [verification, setVerification] = useState<DoctorVerification | null>(
    null,
  );
  const [certificationNumber, setCertificationNumber] = useState('');
  const [specialty, setSpecialty] = useState('');
  const [hospitalName, setHospitalName] = useState('');
  const [document, setDocument] = useState<PickedDocument | null>(null);
  const [isLoading, setLoading] = useState(true);
  const [isSubmitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [keyboardVisible, setKeyboardVisible] = useState(false);

  useEffect(() => {
    const showSubscription = Keyboard.addListener('keyboardDidShow', () =>
      setKeyboardVisible(true),
    );
    const hideSubscription = Keyboard.addListener('keyboardDidHide', () =>
      setKeyboardVisible(false),
    );
    return () => {
      showSubscription.remove();
      hideSubscription.remove();
    };
  }, []);

  const loadStatus = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const current = await getMyDoctorVerification(accessToken);
      setVerification(current);
      setCertificationNumber(current?.certificationNumber ?? '');
      setSpecialty(current?.specialty ?? '');
      setHospitalName(current?.hospitalName ?? '');
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải trạng thái xác thực bác sĩ.',
      );
    } finally {
      setLoading(false);
    }
  }, [accessToken]);

  useEffect(() => {
    loadStatus();
  }, [loadStatus]);

  const status = verification?.status?.toUpperCase();
  const canReplaceMissingPendingEvidence =
    status === 'PENDING' && !verification?.documentUrl;
  const isLocked =
    isSubmitting ||
    status === 'APPROVED' ||
    (status === 'PENDING' && !canReplaceMissingPendingEvidence);
  const hasDocument = Boolean(document || verification?.documentUrl);

  async function chooseDocument() {
    setError(null);
    setMessage(null);
    try {
      const selected = await pickDoctorVerificationDocument();
      if (selected) {
        setDocument(selected);
      }
    } catch (pickerError) {
      setError(
        pickerError instanceof Error
          ? pickerError.message
          : 'Không thể chọn ảnh chứng chỉ.',
      );
    }
  }

  async function submit() {
    if (
      isLocked ||
      !certificationNumber.trim() ||
      !specialty.trim() ||
      !hospitalName.trim() ||
      !hasDocument
    ) {
      setError('Vui lòng nhập đủ thông tin và chọn ảnh chứng chỉ.');
      return;
    }

    setSubmitting(true);
    setError(null);
    setMessage('Đang tải ảnh chứng chỉ lên...');
    try {
      const documentUrl = document
        ? (await uploadDoctorVerificationDocument(accessToken, document)).url
        : verification?.documentUrl;
      if (!documentUrl) {
        throw new Error('Không nhận được URL ảnh chứng chỉ.');
      }

      const next = await submitDoctorVerification(accessToken, {
        certificationNumber: certificationNumber.trim(),
        specialty: specialty.trim(),
        hospitalName: hospitalName.trim(),
        documentUrl,
      });
      setVerification(next);
      setDocument(null);
      setMessage('Hồ sơ đã được gửi và đang chờ admin duyệt.');
    } catch (submitError) {
      setMessage(null);
      setError(
        submitError instanceof ApiError
          ? submitError.message
          : submitError instanceof Error
          ? submitError.message
          : 'Không thể gửi hồ sơ xác thực bác sĩ.',
      );
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      style={[styles.screen, { backgroundColor: colors.background }]}
    >
      <ScrollView
        contentContainerStyle={styles.content}
        keyboardDismissMode="on-drag"
        keyboardShouldPersistTaps="handled"
      >
        <Pressable
          accessibilityLabel="Quay lại hồ sơ"
          accessibilityRole="button"
          onPress={onBack}
          style={({ pressed }) => [
            styles.backButton,
            pressed && styles.pressed,
          ]}
        >
          <Glyph name="arrowLeft" color={colors.text} size={22} />
        </Pressable>

        <Text style={[styles.title, { color: colors.text }]}>Hồ sơ bác sĩ</Text>
        <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
          Gửi thông tin và chứng chỉ để ADMIN rà soát tài liệu.
        </Text>

        {isLoading ? (
          <ActivityIndicator color={colors.primary} style={styles.loader} />
        ) : (
          <>
            <StatusCard colors={colors} verification={verification} />
            <View style={[styles.card, cardSurface(colors)]}>
              <Field
                colors={colors}
                label="Số chứng chỉ hành nghề"
                value={certificationNumber}
                editable={!isLocked}
                onChangeText={value => {
                  setCertificationNumber(value);
                  setError(null);
                }}
              />
              <Field
                colors={colors}
                label="Chuyên khoa"
                value={specialty}
                editable={!isLocked}
                onChangeText={value => {
                  setSpecialty(value);
                  setError(null);
                }}
              />
              <Field
                colors={colors}
                label="Nơi công tác"
                keyboardVisible={keyboardVisible}
                value={hospitalName}
                editable={!isLocked}
                onChangeText={value => {
                  setHospitalName(value);
                  setError(null);
                }}
              />

              <Pressable
                accessibilityLabel="Chọn ảnh chứng chỉ hành nghề"
                accessibilityRole="button"
                disabled={isLocked}
                onPress={chooseDocument}
                style={({ pressed }) => [
                  styles.documentButton,
                  { borderColor: colors.primary },
                  pressed && styles.pressed,
                  isLocked && styles.disabled,
                ]}
              >
                <Text style={[styles.documentTitle, { color: colors.primary }]}>
                  {document?.name ||
                    (verification?.documentUrl
                      ? 'Đã có chứng chỉ đã tải lên'
                      : 'Chọn ảnh chứng chỉ')}
                </Text>
                <Text
                  style={[styles.documentHint, { color: colors.textMuted }]}
                >
                  Chỉ chọn ảnh từ thiết bị, không gửi dữ liệu ngoài màn hình
                  này.
                </Text>
              </Pressable>

              {message ? (
                <Text
                  accessibilityLiveRegion="polite"
                  style={[styles.message, { color: colors.primary }]}
                >
                  {message}
                </Text>
              ) : null}
              {error ? (
                <Text
                  accessibilityRole="alert"
                  style={[styles.error, { color: colors.error }]}
                >
                  {error}
                </Text>
              ) : null}

              <Pressable
                accessibilityLabel={
                  isSubmitting ? 'Đang gửi hồ sơ' : 'Gửi hồ sơ xác thực'
                }
                accessibilityRole="button"
                disabled={isLocked}
                onPress={submit}
                style={({ pressed }) => [
                  styles.submitButton,
                  { backgroundColor: colors.primary },
                  pressed && styles.pressed,
                  isLocked && styles.disabled,
                ]}
              >
                {isSubmitting ? (
                  <ActivityIndicator color={colors.onPrimary} />
                ) : (
                  <Text
                    style={[styles.submitText, { color: colors.onPrimary }]}
                  >
                    {canReplaceMissingPendingEvidence
                      ? 'Tải lại tài liệu'
                      : status === 'REJECTED'
                      ? 'Gửi lại hồ sơ'
                      : 'Gửi hồ sơ xác thực'}
                  </Text>
                )}
              </Pressable>
            </View>
          </>
        )}
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

function StatusCard({
  colors,
  verification,
}: {
  colors: MediCareColors;
  verification: DoctorVerification | null;
}) {
  const status = verification?.status?.toUpperCase();
  const accent =
    status === 'APPROVED'
      ? colors.success
      : status === 'PENDING'
      ? domainColors.warning.primary
      : status === 'REJECTED' || status === 'EXPIRED'
      ? colors.error
      : colors.primary;
  const title =
    status === 'APPROVED'
      ? 'Hồ sơ đã được duyệt'
      : status === 'PENDING'
      ? 'Hồ sơ đang chờ duyệt'
      : status === 'REJECTED'
      ? 'Hồ sơ cần gửi lại'
      : status === 'EXPIRED'
      ? 'Chứng chỉ đã hết hạn'
      : 'Chưa có hồ sơ xác thực';
  const body =
    status === 'REJECTED'
      ? verification?.rejectionReason ||
        'Vui lòng kiểm tra và cập nhật lại thông tin.'
      : status === 'APPROVED'
      ? `MediCare đã duyệt hồ sơ nội bộ dựa trên tài liệu bạn tải lên. ${
          verification?.credentialNoExpiryConfirmed
            ? 'Chứng chỉ được admin xác nhận không thời hạn.'
            : verification?.credentialValidUntil
            ? `Chứng chỉ có hiệu lực đến hết ngày ${displayIsoDate(
                verification.credentialValidUntil,
              )}.`
            : 'Chưa ghi nhận thời hạn chứng chỉ.'
        } Bạn có thể dùng các tính năng bác sĩ đang được mở.`
      : status === 'PENDING'
      ? verification?.documentUrl
        ? 'Thông tin đang được admin kiểm tra.'
        : 'Hồ sơ cũ chưa có tài liệu để kiểm tra. Hãy tải lại chứng chỉ để admin tiếp tục rà soát.'
      : status === 'EXPIRED'
      ? 'Chứng chỉ đã hết hạn; quyền bác sĩ đã tạm khóa. Cập nhật tài liệu còn hiệu lực và gửi ADMIN rà soát.'
      : 'Hoàn thiện thông tin để gửi hồ sơ cho admin.';

  return (
    <View
      style={[
        styles.statusCard,
        {
          backgroundColor: colors.surface,
          borderColor: colors.border,
          borderLeftColor: accent,
        },
      ]}
    >
      <Text style={[styles.statusTitle, { color: colors.text }]}>{title}</Text>
      <Text style={[styles.statusBody, { color: colors.textSecondary }]}>
        {body}
      </Text>
    </View>
  );
}

function Field({
  colors,
  label,
  value,
  editable,
  onChangeText,
  keyboardVisible = false,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  editable: boolean;
  onChangeText: (value: string) => void;
  keyboardVisible?: boolean;
}) {
  return (
    <View style={styles.field}>
      <View style={styles.fieldLabelRow}>
        <Text style={[styles.label, { color: colors.textSecondary }]}>
          {label}
        </Text>
        {keyboardVisible ? (
          <Pressable
            accessibilityLabel="Ẩn bàn phím"
            accessibilityRole="button"
            onPress={Keyboard.dismiss}
            style={styles.keyboardDismissButton}
          >
            <Text
              style={[styles.keyboardDismissText, { color: colors.primary }]}
            >
              Ẩn bàn phím
            </Text>
          </Pressable>
        ) : null}
      </View>
      <TextInput
        accessibilityLabel={label}
        editable={editable}
        onChangeText={onChangeText}
        placeholder={label}
        placeholderTextColor={colors.outline}
        style={[
          styles.input,
          { borderColor: colors.outline, color: colors.text },
          !editable && styles.disabledInput,
        ]}
        value={value}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  content: { padding: spacing.md, paddingBottom: spacing.xxl },
  backButton: {
    alignSelf: 'flex-start',
    minHeight: 44,
    justifyContent: 'center',
    paddingHorizontal: 8,
  },
  backText: { fontSize: 34, lineHeight: 38 },
  title: { ...typography.headline, marginTop: spacing.xs },
  subtitle: { ...typography.bodySmall, marginTop: spacing.xs },
  loader: { marginTop: 48 },
  statusCard: {
    borderRadius: radius.sm,
    borderWidth: StyleSheet.hairlineWidth,
    borderLeftWidth: 4,
    marginTop: spacing.md,
    padding: spacing.md,
  },
  statusTitle: { ...typography.title, fontSize: 18 },
  statusBody: { ...typography.body, lineHeight: 21, marginTop: spacing.sm },
  card: { borderRadius: radius.md, marginTop: spacing.sm, padding: spacing.md },
  field: { marginBottom: spacing.md },
  fieldLabelRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  label: { ...typography.label, marginBottom: spacing.xs },
  keyboardDismissButton: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
  },
  keyboardDismissText: typography.bodySmall,
  input: {
    borderRadius: radius.md,
    borderWidth: 1,
    fontSize: 16,
    minHeight: 52,
    paddingHorizontal: spacing.md,
  },
  disabledInput: { opacity: 0.55 },
  documentButton: {
    borderRadius: radius.md,
    borderWidth: 1,
    marginTop: spacing.xs,
    minHeight: 72,
    padding: spacing.md,
  },
  documentTitle: { fontSize: 16, fontWeight: '700' },
  documentHint: { fontSize: 13, lineHeight: 18, marginTop: 4 },
  message: { fontSize: 14, lineHeight: 20, marginTop: spacing.md },
  error: { fontSize: 14, lineHeight: 20, marginTop: spacing.md },
  submitButton: {
    alignItems: 'center',
    borderRadius: radius.pill,
    minHeight: 52,
    justifyContent: 'center',
    marginTop: spacing.lg,
    paddingHorizontal: spacing.lg,
  },
  submitText: { fontSize: 16, fontWeight: '700' },
  disabled: { opacity: 0.55 },
  pressed: { opacity: 0.78 },
});
