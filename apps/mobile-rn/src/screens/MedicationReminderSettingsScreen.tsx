import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  AppState,
  Linking,
  Pressable,
  ScrollView,
  StyleSheet,
  Switch,
  Text,
  View,
} from 'react-native';
import type { AuthSession } from '../api/auth';
import { ScreenHeader } from '../components/ScreenHeader';
import {
  getReminderStatus,
  openExactAlarmSettings,
  remindersSupported,
  requestNotificationPermission,
  saveReminderPreferences,
  type ReminderStatus,
} from '../native/medicationReminders';
import {
  isProfileReminded,
  type ReminderPreferences,
} from '../notifications/medicationReminderPlan';
import {
  syncMedicationReminders,
  type ReminderTarget,
} from '../notifications/medicationReminderSync';
import {
  cardSurface,
  controlSize,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

type Props = {
  session: AuthSession;
  colors: MediCareColors;
  onBack: () => void;
};

/** Account → "Nhắc uống thuốc": the main switch and one switch per reachable profile. */
export function MedicationReminderSettingsScreen({
  session,
  colors,
  onBack,
}: Props) {
  const [preferences, setPreferences] = useState<ReminderPreferences | null>(
    null,
  );
  const [targets, setTargets] = useState<ReminderTarget[]>([]);
  const [scheduled, setScheduled] = useState(0);
  const [status, setStatus] = useState<ReminderStatus | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [warnings, setWarnings] = useState<string[]>([]);
  const generation = useRef(0);
  const supported = remindersSupported();

  const sync = useCallback(
    async (askPermission: boolean) => {
      const current = ++generation.current;
      setLoading(true);
      setError(null);
      setWarnings([]);
      try {
        const result = await syncMedicationReminders(session, {
          askPermission,
        });
        const nextStatus = await getReminderStatus();
        if (current !== generation.current || !result.applied) return;
        setPreferences(result.preferences);
        setTargets(result.targets);
        setScheduled(result.scheduled);
        setStatus(nextStatus);
        setWarnings(result.warnings);
      } catch {
        if (current !== generation.current) return;
        setError('Không thể tải lịch thuốc. Kiểm tra kết nối rồi thử lại.');
      } finally {
        if (current === generation.current) setLoading(false);
      }
    },
    [session],
  );

  useEffect(() => {
    sync(false);
    // Back from the system settings page: pick up a new grant and reschedule.
    const subscription = AppState.addEventListener('change', state => {
      if (state === 'active') sync(false);
    });
    return () => subscription.remove();
  }, [sync]);

  async function update(next: ReminderPreferences) {
    setPreferences(next);
    if (session.user.id) {
      await saveReminderPreferences(session.user.id, JSON.stringify(next));
    }
    await sync(true);
  }

  function toggleProfile(target: ReminderTarget, value: boolean) {
    if (!preferences) return;
    update({
      ...preferences,
      profiles: { ...preferences.profiles, [target.profileId]: value },
    });
  }

  async function allowNotifications() {
    const granted = await requestNotificationPermission().catch(() => false);
    if (!granted) await Linking.openSettings().catch(() => {});
    setStatus(await getReminderStatus());
  }

  const enabled = preferences?.enabled ?? true;
  const blocked = status !== null && !status.notificationsEnabled;

  return (
    <View style={[styles.root, { backgroundColor: colors.background }]}>
      <ScreenHeader
        colors={colors}
        title="Nhắc uống thuốc"
        subtitle="Thông báo trên điện thoại này"
        onBack={onBack}
      />
      <ScrollView contentContainerStyle={styles.content}>
        {!supported ? (
          <Text style={[styles.note, { color: colors.textSecondary }]}>
            Bản ứng dụng này chưa hỗ trợ thông báo nhắc thuốc.
          </Text>
        ) : null}

        <View style={[styles.card, cardSurface(colors)]}>
          <SwitchRow
            colors={colors}
            label="Nhắc khi đến giờ uống thuốc"
            hint="Theo lịch thuốc đã lưu, cho 7 ngày tới."
            value={enabled}
            disabled={!preferences || !supported}
            onChange={value =>
              preferences && update({ ...preferences, enabled: value })
            }
            accessibilityLabel="Bật hoặc tắt nhắc uống thuốc"
          />
        </View>

        {blocked && enabled ? (
          <View
            style={[
              styles.card,
              cardSurface(colors),
              { backgroundColor: colors.warningSoft },
            ]}
          >
            <Text style={[styles.warning, { color: colors.text }]}>
              MediCare chưa được phép gửi thông báo nên sẽ không nhắc được.
            </Text>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Cho phép MediCare gửi thông báo"
              onPress={allowNotifications}
              style={({ pressed }) => [
                styles.button,
                { backgroundColor: colors.primary },
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.buttonText, { color: colors.onPrimary }]}>
                Cho phép thông báo
              </Text>
            </Pressable>
          </View>
        ) : null}

        {status && !status.exactAlarms && enabled && !blocked ? (
          <View style={[styles.card, cardSurface(colors)]}>
            <Text style={[styles.warning, { color: colors.text }]}>
              Điện thoại chưa cho MediCare báo đúng phút, nên lời nhắc có thể
              trễ tới 10 phút.
            </Text>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Cho phép MediCare báo đúng giờ"
              onPress={() => openExactAlarmSettings().catch(() => false)}
              style={({ pressed }) => [
                styles.button,
                { backgroundColor: colors.primary },
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.buttonText, { color: colors.onPrimary }]}>
                Cho phép báo đúng giờ
              </Text>
            </Pressable>
          </View>
        ) : null}

        <Text style={[styles.section, { color: colors.text }]}>
          Nhắc cho ai
        </Text>
        <View style={[styles.card, cardSurface(colors)]}>
          {loading && targets.length === 0 ? (
            <ActivityIndicator
              accessibilityLabel="Đang tải danh sách hồ sơ"
              color={colors.primary}
              style={styles.loader}
            />
          ) : targets.length === 0 ? (
            <Text style={[styles.note, { color: colors.textSecondary }]}>
              Chưa có hồ sơ nào để nhắc.
            </Text>
          ) : (
            targets.map((target, index) => (
              <SwitchRow
                key={target.profileId}
                colors={colors}
                label={
                  target.profileId === session.profileId
                    ? `${target.fullName} (bạn)`
                    : target.fullName
                }
                hint={[
                  target.familyName,
                  target.canEdit ? undefined : 'Chỉ xem',
                ]
                  .filter(Boolean)
                  .join(' · ')}
                value={
                  preferences
                    ? isProfileReminded(
                        { ...preferences, enabled: true },
                        target.profileId,
                        target.canEdit,
                      )
                    : target.canEdit
                }
                disabled={!enabled || !preferences}
                onChange={value => toggleProfile(target, value)}
                accessibilityLabel={`Nhắc thuốc cho ${target.fullName}`}
                divider={index < targets.length - 1}
              />
            ))
          )}
        </View>

        {error ? (
          <Text style={[styles.note, { color: colors.error }]}>{error}</Text>
        ) : (
          <Text style={[styles.note, { color: colors.textSecondary }]}>
            {loading
              ? 'Đang cập nhật lịch nhắc…'
              : enabled
              ? `Đã đặt ${scheduled} lần nhắc. Lịch được lập trước 7 ngày.`
              : 'Đã tắt nhắc uống thuốc trên điện thoại này.'}
          </Text>
        )}
        {supported && !loading && (error || warnings.length > 0) ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Thử đồng bộ lại lịch nhắc"
            onPress={() => sync(false)}
            style={[styles.button, { backgroundColor: colors.primary }]}
          >
            <Text style={[styles.buttonText, { color: colors.onPrimary }]}>
              Thử đồng bộ lại
            </Text>
          </Pressable>
        ) : null}
        {warnings.map((warning, index) => (
          <Text
            key={`${index}-${warning}`}
            accessibilityRole="alert"
            style={[styles.coverageWarning, { color: colors.warning }]}
          >
            {warning}
          </Text>
        ))}
        <Text style={[styles.note, { color: colors.textSecondary }]}>
          Lời nhắc chỉ được lập trước 7 ngày; mở MediCare để làm mới lịch. Màn
          hình khóa chỉ hiện "Đến giờ uống thuốc". Đăng xuất sẽ xóa lịch nhắc.
        </Text>
      </ScrollView>
    </View>
  );
}

function SwitchRow({
  colors,
  label,
  hint,
  value,
  disabled,
  onChange,
  accessibilityLabel,
  divider,
}: {
  colors: MediCareColors;
  label: string;
  hint?: string;
  value: boolean;
  disabled?: boolean;
  onChange: (value: boolean) => void;
  accessibilityLabel: string;
  divider?: boolean;
}) {
  return (
    <View
      style={[
        styles.row,
        divider && {
          borderBottomColor: colors.divider,
          borderBottomWidth: StyleSheet.hairlineWidth,
        },
      ]}
    >
      <View style={styles.rowText}>
        <Text style={[styles.rowLabel, { color: colors.text }]}>{label}</Text>
        {hint ? (
          <Text style={[styles.rowHint, { color: colors.textSecondary }]}>
            {hint}
          </Text>
        ) : null}
      </View>
      <Switch
        accessibilityLabel={accessibilityLabel}
        value={value}
        disabled={disabled}
        onValueChange={onChange}
        trackColor={{ true: colors.primary, false: colors.outline }}
        thumbColor={colors.surface}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { padding: spacing.md, gap: spacing.sm, paddingBottom: spacing.xxl },
  card: { paddingHorizontal: spacing.md, paddingVertical: spacing.xs },
  section: { ...typography.section, marginTop: spacing.xs },
  row: {
    minHeight: controlSize.touch,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingVertical: spacing.sm,
  },
  rowText: { flex: 1 },
  rowLabel: { ...typography.body },
  rowHint: { ...typography.bodySmall },
  note: { ...typography.bodySmall },
  coverageWarning: { ...typography.bodySmall },
  warning: { ...typography.body, marginVertical: spacing.xs },
  loader: { marginVertical: spacing.md },
  button: {
    minHeight: controlSize.touch,
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
    marginVertical: spacing.xs,
  },
  buttonText: { ...typography.label },
  pressed: { opacity: 0.8 },
});
