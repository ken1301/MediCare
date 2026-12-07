import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Linking,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
} from 'react-native';
import {
  getMyHealthProfile,
  getHealthProfileById,
  updateHealthProfile,
  type HealthProfile,
  type HealthProfileGender,
} from '../api/healthProfile';
import { ApiError } from '../api/http';
import { PickerShortcut } from '../components/PickerShortcut';
import { CareSwitcherButton } from '../components/CareSwitcherButton';
import { CareContextBanner } from '../components/CareContextBanner';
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
  uiColors,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { IconTile } from '../ui/IconTile';

type MedicalTab = 'info' | 'growth' | 'emergency' | 'schedule';

const tabs: Array<{ id: MedicalTab; label: string }> = [
  { id: 'info', label: 'Thông tin' },
  { id: 'growth', label: 'Tăng trưởng' },
  { id: 'emergency', label: 'Khẩn cấp' },
  { id: 'schedule', label: 'Lịch trình' },
];

const bloodTypes = [
  ['A_POSITIVE', 'A+'],
  ['A_NEGATIVE', 'A-'],
  ['B_POSITIVE', 'B+'],
  ['B_NEGATIVE', 'B-'],
  ['AB_POSITIVE', 'AB+'],
  ['AB_NEGATIVE', 'AB-'],
  ['O_POSITIVE', 'O+'],
  ['O_NEGATIVE', 'O-'],
  ['UNKNOWN', 'Chưa rõ'],
] as const;

export function MedicalProfileScreen({
  colors,
  accessToken,
  profileId,
  familyId,
  familyName,
  profileName,
  canEdit = true,
  onBack,
  onSwitchProfile,
  onOpenGrowth,
  onOpenMedication,
  onOpenAppointments,
  onOpenVaccinations,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId?: number | null;
  familyId?: number | null;
  familyName?: string;
  profileName?: string;
  canEdit?: boolean;
  /** Omitted when the screen is a main tab. */
  onBack?: () => void;
  /** Shows the shared person switcher in place of the read-only banner. */
  onSwitchProfile?: () => void;
  onOpenGrowth?: () => void;
  onOpenMedication?: () => void;
  onOpenAppointments?: () => void;
  onOpenVaccinations?: () => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compactTabs = width <= 380 || (fontScale >= 1.3 && width <= 480);
  const [profile, setProfile] = useState<HealthProfile | null>(null);
  const [selectedTab, setSelectedTab] = useState<MedicalTab>('info');
  const [isLoading, setLoading] = useState(true);
  const [isSaving, setSaving] = useState(false);
  const [isEditing, setEditing] = useState(false);
  const [birthdayInput, setBirthdayInput] = useState('');
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setProfile(null);
    setEditing(false);
    setError(null);
    try {
      const loaded = await (profileId
        ? getHealthProfileById(accessToken, profileId, familyId)
        : getMyHealthProfile(accessToken));
      setProfile(loaded);
      setBirthdayInput(displayIsoDate(loaded.dateOfBirth));
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải hồ sơ y tế.',
      );
    } finally {
      setLoading(false);
    }
  }, [accessToken, profileId, familyId]);

  useEffect(() => {
    load();
  }, [load]);

  async function save() {
    if (!canEdit) return;
    if (!profile?.id || !profile.fullName.trim()) return;
    const birthday = parseDisplayDate(birthdayInput);
    if (
      !birthday ||
      birthday < '1900-01-01' ||
      birthday > todayLocalIsoDate()
    ) {
      setError(
        'Ngày sinh không hợp lệ. Hãy chọn từ lịch hoặc nhập DD/MM/YYYY.',
      );
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const updated = await updateHealthProfile(
        accessToken,
        profile.id,
        {
          fullName: profile.fullName.trim(),
          dateOfBirth: birthday,
          gender: profile.gender,
          relationship: profile.relationship,
          notes: profile.notes,
          avatarUrl: profile.avatarUrl,
          height: profile.height,
          weight: profile.weight,
          bloodType: profile.bloodType,
          allergies: profile.allergies,
          chronicDiseases: profile.chronicDiseases,
          emergencyContactName: profile.emergencyContactName,
          emergencyContactPhone: profile.emergencyContactPhone,
        },
        familyId,
      );
      setProfile({
        ...profile,
        ...updated,
        dateOfBirth: updated.dateOfBirth || birthday,
      });
      setBirthdayInput(displayIsoDate(updated.dateOfBirth || birthday));
      setEditing(false);
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể lưu hồ sơ y tế.',
      );
    } finally {
      setSaving(false);
    }
  }

  function updateProfile(values: Partial<HealthProfile>) {
    setProfile(current => (current ? { ...current, ...values } : current));
  }

  return (
    <View style={[styles.root, { backgroundColor: colors.background }]}>
      <View style={styles.header}>
        {onBack ? (
          <Pressable
            accessibilityLabel="Quay lại"
            accessibilityRole="button"
            onPress={onBack}
            style={styles.headerButton}
          >
            <Text style={[styles.backText, { color: colors.text }]}>←</Text>
          </Pressable>
        ) : null}
        <Text
          accessibilityRole="header"
          style={[
            styles.title,
            !onBack && styles.titleStart,
            { color: onBack ? colors.primaryStrong : colors.text },
          ]}
        >
          {onBack ? 'Hồ sơ y tế' : 'Hồ sơ sức khỏe'}
        </Text>
        {profile && canEdit && selectedTab === 'info' ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={isEditing ? 'Lưu hồ sơ' : 'Chỉnh sửa hồ sơ'}
            disabled={isSaving}
            onPress={() => (isEditing ? save() : setEditing(true))}
            style={styles.headerButton}
          >
            <Text style={[styles.action, { color: colors.primary }]}>
              {isSaving ? 'Đang lưu' : isEditing ? 'Lưu' : 'Sửa'}
            </Text>
          </Pressable>
        ) : (
          <View style={styles.headerButton} />
        )}
      </View>

      {onSwitchProfile && profileName ? (
        <View style={styles.switcher}>
          <CareSwitcherButton
            colors={colors}
            profileName={profileName}
            familyName={familyName}
            canEdit={canEdit}
            onPress={onSwitchProfile}
          />
        </View>
      ) : (
        <CareContextBanner
          colors={colors}
          familyName={familyName}
          profileName={profileName}
          canEdit={canEdit}
        />
      )}

      <View
        accessibilityRole="tablist"
        style={[
          styles.tabBar,
          compactTabs && styles.compactTabBar,
          { borderBottomColor: colors.surfaceMuted },
        ]}
      >
        {tabs.map(tab => {
          const selected = tab.id === selectedTab;
          return (
            <Pressable
              key={tab.id}
              accessibilityLabel={tab.label}
              accessibilityRole="tab"
              accessibilityState={{ selected }}
              onPress={() => setSelectedTab(tab.id)}
              style={[styles.tab, compactTabs && styles.compactTab]}
            >
              <Text
                style={[
                  styles.tabText,
                  { color: selected ? colors.primary : colors.textMuted },
                ]}
              >
                {tab.label}
              </Text>
              {selected ? (
                <View
                  style={[
                    styles.tabIndicator,
                    { backgroundColor: colors.primary },
                  ]}
                />
              ) : null}
            </Pressable>
          );
        })}
      </View>

      {error ? (
        <Text style={[styles.error, { color: colors.error }]}>{error}</Text>
      ) : null}
      {isLoading ? (
        <ActivityIndicator color={colors.primary} style={styles.loader} />
      ) : profile ? (
        <ScrollView
          contentContainerStyle={styles.content}
          keyboardShouldPersistTaps="handled"
          showsVerticalScrollIndicator={false}
        >
          {selectedTab === 'info' ? (
            <InfoTab
              colors={colors}
              editable={canEdit && isEditing}
              birthdayInput={birthdayInput}
              onBirthdayChange={value => {
                setBirthdayInput(value);
                setError(null);
              }}
              onChange={updateProfile}
              profile={profile}
            />
          ) : selectedTab === 'growth' ? (
            <GrowthTab colors={colors} onOpenGrowth={onOpenGrowth} />
          ) : selectedTab === 'emergency' ? (
            <EmergencyTab colors={colors} profile={profile} />
          ) : (
            <ScheduleTab
              colors={colors}
              onOpenAppointments={onOpenAppointments}
              onOpenMedication={onOpenMedication}
              onOpenVaccinations={onOpenVaccinations}
            />
          )}
        </ScrollView>
      ) : (
        <View style={styles.centerState}>
          <Glyph name="medicine" color={colors.outline} size={72} />
          <Text style={[styles.emptyTitle, { color: colors.text }]}>
            Chưa có hồ sơ y tế
          </Text>
          <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
            Hoàn tất hồ sơ cá nhân trước khi cập nhật thông tin y tế.
          </Text>
        </View>
      )}
    </View>
  );
}

function InfoTab({
  colors,
  profile,
  editable,
  birthdayInput,
  onBirthdayChange,
  onChange,
}: {
  colors: MediCareColors;
  profile: HealthProfile;
  editable: boolean;
  birthdayInput: string;
  onBirthdayChange: (value: string) => void;
  onChange: (values: Partial<HealthProfile>) => void;
}) {
  return (
    <>
      <SectionLabel colors={colors}>Thông tin cá nhân</SectionLabel>
      <View
        style={[
          styles.card,
          { backgroundColor: colors.surface, borderColor: colors.surfaceMuted },
        ]}
      >
        <Field
          colors={colors}
          editable={editable}
          label="Họ và tên"
          onChangeText={fullName => onChange({ fullName })}
          value={profile.fullName}
        />
        {editable ? (
          <PickerShortcut
            colors={colors}
            label="Ngày sinh"
            mode="date"
            format="display-date"
            value={birthdayInput}
            fallbackDate={new Date(2000, 0, 1)}
            minimumDate={new Date(1900, 0, 1)}
            maximumDate={new Date()}
            onChange={onBirthdayChange}
            onChangeText={value =>
              onBirthdayChange(maskDisplayDate(value, birthdayInput))
            }
            placeholder="DD/MM/YYYY"
            keyboardType="numeric"
            maxLength={10}
          />
        ) : (
          <Field
            colors={colors}
            editable={false}
            label="Ngày sinh"
            value={birthdayInput}
            onChangeText={() => undefined}
          />
        )}
        <Text style={[styles.label, { color: colors.textSecondary }]}>
          Giới tính
        </Text>
        <View style={styles.optionRow}>
          {(['MALE', 'FEMALE', 'OTHER'] as const).map(gender => (
            <Choice
              key={gender}
              colors={colors}
              disabled={!editable}
              label={genderLabel(gender)}
              onPress={() => onChange({ gender })}
              selected={profile.gender === gender}
            />
          ))}
        </View>
      </View>

      <SectionLabel colors={colors}>Chỉ số cơ thể</SectionLabel>
      <View
        style={[
          styles.card,
          { backgroundColor: colors.surface, borderColor: colors.surfaceMuted },
        ]}
      >
        <View style={styles.numberRow}>
          <View style={styles.flex}>
            <Field
              colors={colors}
              editable={editable}
              keyboardType="decimal-pad"
              label="Chiều cao (cm)"
              onChangeText={value =>
                onChange({ height: numberOrUndefined(value) })
              }
              value={profile.height == null ? '' : String(profile.height)}
            />
          </View>
          <View style={styles.flex}>
            <Field
              colors={colors}
              editable={editable}
              keyboardType="decimal-pad"
              label="Cân nặng (kg)"
              onChangeText={value =>
                onChange({ weight: numberOrUndefined(value) })
              }
              value={profile.weight == null ? '' : String(profile.weight)}
            />
          </View>
        </View>
      </View>

      <SectionLabel colors={colors}>Thông tin sức khỏe</SectionLabel>
      <View
        style={[
          styles.card,
          { backgroundColor: colors.surface, borderColor: colors.surfaceMuted },
        ]}
      >
        <Text style={[styles.label, { color: colors.textSecondary }]}>
          Nhóm máu
        </Text>
        <View style={styles.bloodTypeRow}>
          {bloodTypes.map(([value, label]) => (
            <Choice
              key={value}
              colors={colors}
              compact
              disabled={!editable}
              label={label}
              onPress={() => onChange({ bloodType: value })}
              selected={(profile.bloodType || 'UNKNOWN') === value}
            />
          ))}
        </View>
        <Field
          colors={colors}
          editable={editable}
          label="Tiền sử dị ứng"
          multiline
          onChangeText={allergies => onChange({ allergies })}
          value={profile.allergies || ''}
        />
        <Field
          colors={colors}
          editable={editable}
          label="Bệnh mãn tính"
          multiline
          onChangeText={chronicDiseases => onChange({ chronicDiseases })}
          value={profile.chronicDiseases || ''}
        />
        <Field
          colors={colors}
          editable={editable}
          label="Người liên hệ khẩn cấp"
          onChangeText={emergencyContactName =>
            onChange({ emergencyContactName })
          }
          value={profile.emergencyContactName || ''}
        />
        <Field
          colors={colors}
          editable={editable}
          label="Số điện thoại khẩn cấp"
          onChangeText={emergencyContactPhone =>
            onChange({ emergencyContactPhone })
          }
          value={profile.emergencyContactPhone || ''}
        />
      </View>
    </>
  );
}

function GrowthTab({
  colors,
  onOpenGrowth,
}: {
  colors: MediCareColors;
  onOpenGrowth?: () => void;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel="Mở theo dõi tăng trưởng"
      disabled={!onOpenGrowth}
      onPress={onOpenGrowth}
      style={[styles.featureCard, { backgroundColor: colors.surface }]}
    >
      <IconTile domain="growth" icon="growth" size="sm" />
      <View style={styles.featureCopy}>
        <Text style={[styles.featureTitle, { color: colors.text }]}>
          Theo dõi tăng trưởng
        </Text>
        <Text style={[styles.featureText, { color: colors.textSecondary }]}>
          Biểu đồ chiều cao, cân nặng và lần đo mới
        </Text>
      </View>
      {onOpenGrowth ? (
        <Glyph name="arrowRight" color={colors.primary} size={20} />
      ) : null}
    </Pressable>
  );
}

function EmergencyTab({
  colors,
  profile,
}: {
  colors: MediCareColors;
  profile: HealthProfile;
}) {
  return (
    <>
      <Text style={[styles.sosLabel, { color: colors.error }]}>
        TRỢ GIÚP KHẨN CẤP
      </Text>
      <Pressable
        accessibilityLabel="Gọi cấp cứu 115"
        accessibilityRole="button"
        onPress={async () => {
          try {
            await Linking.openURL('tel:115');
          } catch {
            // The dialer may be unavailable on an emulator or restricted device.
          }
        }}
        style={[styles.sosButton, { backgroundColor: colors.error }]}
      >
        <Text style={styles.sosText}>SOS</Text>
        <Text style={styles.sosSubtext}>Gọi 115</Text>
      </Pressable>
      <View style={styles.emergencyCard}>
        <Text style={styles.emergencyTitle}>Thông tin y tế khẩn cấp</Text>
        <Text style={styles.emergencyLine}>
          Nhóm máu: {bloodTypeLabel(profile.bloodType)}
        </Text>
        <Text style={styles.emergencyLine}>
          Dị ứng: {profile.allergies?.trim() || 'Không có thông tin'}
        </Text>
        <Text style={styles.emergencyLine}>
          Bệnh nền: {profile.chronicDiseases?.trim() || 'Không có thông tin'}
        </Text>
      </View>
      <SectionLabel colors={colors}>Liên hệ khẩn cấp</SectionLabel>
      <View
        style={[
          styles.card,
          { backgroundColor: colors.surface, borderColor: colors.surfaceMuted },
        ]}
      >
        <InfoValue
          colors={colors}
          label="Người liên hệ"
          value={profile.emergencyContactName || 'Chưa cập nhật'}
        />
        <InfoValue
          colors={colors}
          label="Số điện thoại"
          value={profile.emergencyContactPhone || 'Chưa cập nhật'}
        />
        <Text style={[styles.hint, { color: colors.textMuted }]}>
          Chọn “Sửa” trong tab Thông tin để cập nhật liên hệ khẩn cấp.
        </Text>
      </View>
    </>
  );
}

function ScheduleTab({
  colors,
  onOpenMedication,
  onOpenAppointments,
  onOpenVaccinations,
}: {
  colors: MediCareColors;
  onOpenMedication?: () => void;
  onOpenAppointments?: () => void;
  onOpenVaccinations?: () => void;
}) {
  return (
    <>
      <SectionLabel colors={colors}>Lịch chăm sóc</SectionLabel>
      <Shortcut
        colors={colors}
        description="Theo dõi liều dùng và xác nhận uống thuốc"
        domain="medication"
        icon="medicine"
        label="Lịch uống thuốc"
        onPress={onOpenMedication}
      />
      <Shortcut
        colors={colors}
        description="Xem và quản lý các lịch hẹn khám"
        domain="appointment"
        icon="calendar"
        label="Lịch hẹn"
        onPress={onOpenAppointments}
      />
      <Shortcut
        colors={colors}
        description="Theo dõi các mũi tiêm chủng"
        domain="vaccination"
        icon="vaccine"
        label="Tiêm chủng"
        onPress={onOpenVaccinations}
      />
    </>
  );
}

function Field({
  colors,
  label,
  value,
  editable,
  onChangeText,
  keyboardType,
  multiline,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  editable: boolean;
  onChangeText: (value: string) => void;
  keyboardType?: 'default' | 'decimal-pad' | 'numeric';
  multiline?: boolean;
}) {
  return (
    <View style={styles.fieldGroup}>
      <Text style={[styles.label, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={label}
        editable={editable}
        keyboardType={keyboardType}
        multiline={multiline}
        onChangeText={onChangeText}
        placeholderTextColor={colors.textMuted}
        style={[
          styles.input,
          {
            backgroundColor: editable ? colors.background : colors.surfaceLow,
            borderColor: colors.outline,
            color: colors.text,
          },
          multiline && styles.multiline,
        ]}
        value={value}
      />
    </View>
  );
}

function Choice({
  colors,
  label,
  selected,
  disabled,
  compact,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  selected: boolean;
  disabled: boolean;
  compact?: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityLabel={label}
      accessibilityRole="radio"
      accessibilityState={{ disabled, selected }}
      disabled={disabled}
      onPress={onPress}
      style={[
        styles.choice,
        compact && styles.compactChoice,
        {
          backgroundColor: selected ? colors.primary : colors.surfaceLow,
          borderColor: selected ? colors.primary : colors.outline,
        },
      ]}
    >
      <Text
        style={[
          styles.choiceText,
          { color: selected ? colors.onPrimary : colors.textSecondary },
        ]}
      >
        {label}
      </Text>
    </Pressable>
  );
}

function SectionLabel({
  colors,
  children,
}: {
  colors: MediCareColors;
  children: React.ReactNode;
}) {
  return (
    <Text style={[styles.sectionLabel, { color: colors.text }]}>
      {children}
    </Text>
  );
}

function InfoValue({
  colors,
  label,
  value,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
}) {
  return (
    <View style={styles.infoValue}>
      <Text style={[styles.label, { color: colors.textMuted }]}>{label}</Text>
      <Text style={[styles.infoValueText, { color: colors.text }]}>
        {value}
      </Text>
    </View>
  );
}

function Shortcut({
  colors,
  domain,
  icon,
  label,
  description,
  onPress,
}: {
  colors: MediCareColors;
  domain: 'medication' | 'appointment' | 'vaccination';
  icon: Parameters<typeof Glyph>[0]['name'];
  label: string;
  description: string;
  onPress?: () => void;
}) {
  return (
    <Pressable
      accessibilityLabel={label}
      accessibilityRole="button"
      disabled={!onPress}
      onPress={onPress}
      style={[styles.shortcut, { backgroundColor: colors.surface }]}
    >
      <IconTile domain={domain} icon={icon} />
      <View style={styles.flex}>
        <Text style={[styles.shortcutTitle, { color: colors.text }]}>
          {label}
        </Text>
        <Text style={[styles.shortcutText, { color: colors.textSecondary }]}>
          {description}
        </Text>
      </View>
      <Text style={[styles.chevron, { color: colors.outline }]}>›</Text>
    </Pressable>
  );
}

function genderLabel(gender: HealthProfileGender) {
  return gender === 'MALE' ? 'Nam' : gender === 'FEMALE' ? 'Nữ' : 'Khác';
}

function bloodTypeLabel(value?: string) {
  return bloodTypes.find(([key]) => key === value)?.[1] || 'Chưa rõ';
}

function numberOrUndefined(value: string) {
  const trimmed = value.trim();
  if (!trimmed) return undefined;
  const number = Number(trimmed);
  return Number.isFinite(number) ? number : undefined;
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  header: {
    minHeight: 64,
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: spacing.sm,
  },
  headerButton: {
    width: 64,
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  backText: { fontSize: 30, lineHeight: 34 },
  title: { ...typography.title, flex: 1, textAlign: 'center', fontSize: 18 },
  titleStart: {
    ...typography.headline,
    textAlign: 'left',
    paddingLeft: spacing.xs,
  },
  switcher: { paddingHorizontal: spacing.md, paddingBottom: spacing.sm },
  action: typography.label,
  tabBar: {
    minHeight: 64,
    flexDirection: 'row',
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  compactTabBar: { flexWrap: 'wrap' },
  tab: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  compactTab: {
    flex: undefined,
    width: '50%',
    minHeight: 56,
    flexGrow: 0,
    flexShrink: 1,
  },
  tabText: {
    ...typography.label,
    textAlign: 'center',
    flexShrink: 1,
  },
  tabIndicator: {
    position: 'absolute',
    left: 8,
    right: 8,
    bottom: 0,
    height: 3,
  },
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.md },
  error: {
    ...typography.bodySmall,
    marginHorizontal: spacing.lg,
    marginTop: spacing.sm,
  },
  loader: { marginTop: spacing.xxl },
  sectionLabel: { ...typography.section, marginTop: spacing.xs },
  card: {
    borderRadius: radius.md,
    borderWidth: 1,
    padding: spacing.md,
    gap: spacing.md,
  },
  fieldGroup: { gap: spacing.xs },
  label: typography.label,
  input: {
    minHeight: 52,
    borderRadius: radius.sm,
    borderWidth: 1,
    paddingHorizontal: spacing.md,
    fontSize: 16,
  },
  multiline: {
    minHeight: 82,
    textAlignVertical: 'top',
    paddingTop: spacing.sm,
  },
  optionRow: { flexDirection: 'row', gap: spacing.xs },
  bloodTypeRow: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  choice: {
    flex: 1,
    minHeight: 48,
    borderRadius: radius.pill,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  compactChoice: { flex: 0, minWidth: 54 },
  choiceText: typography.label,
  numberRow: { flexDirection: 'row', gap: spacing.sm },
  flex: { flex: 1 },
  featureCard: {
    borderRadius: 24,
    flexDirection: 'row',
    alignItems: 'center',
    padding: spacing.md,
    gap: spacing.md,
  },
  featureCopy: { flex: 1, gap: spacing.xxs },
  featureTitle: typography.title,
  featureText: typography.bodySmall,
  sosLabel: { ...typography.overline, textAlign: 'center' },
  sosButton: {
    width: 132,
    height: 132,
    borderRadius: radius.pill,
    alignSelf: 'center',
    alignItems: 'center',
    justifyContent: 'center',
  },
  sosText: { color: '#FFFFFF', fontSize: 30, fontWeight: '900' },
  sosSubtext: { color: '#FFFFFF', ...typography.label },
  emergencyCard: {
    borderRadius: 22,
    padding: spacing.lg,
    gap: spacing.xs,
    backgroundColor: '#FEF2F2',
  },
  emergencyTitle: { ...typography.title, color: '#991B1B' },
  emergencyLine: { ...typography.bodySmall, color: '#7F1D1D' },
  infoValue: { gap: 2 },
  infoValueText: { ...typography.body, fontWeight: '700' },
  hint: typography.bodySmall,
  shortcut: {
    minHeight: 92,
    borderRadius: 22,
    flexDirection: 'row',
    alignItems: 'center',
    padding: spacing.md,
    gap: spacing.md,
    shadowColor: uiColors.shadow,
    shadowOpacity: 0.06,
    shadowRadius: 4,
    elevation: 2,
  },
  shortcutTitle: typography.title,
  shortcutText: { ...typography.bodySmall, marginTop: 2 },
  chevron: { fontSize: 30, lineHeight: 32 },
  centerState: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    padding: spacing.xl,
  },
  emptyTitle: { ...typography.title, marginTop: spacing.md },
  emptyText: { ...typography.body, marginTop: spacing.xs, textAlign: 'center' },
});
