import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Linking,
  Platform,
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
import { getDrugAllergies, type DrugAllergies } from '../api/drugAllergies';
import { ApiError } from '../api/http';
import { getGrowthRecords, type GrowthRecord } from '../api/growth';
import { getMedications, type Medication } from '../api/medication';
import { getVaccinations } from '../api/vaccination';
import {
  activeMedications,
  ageLabel,
  genderText,
  growthNote,
  latestGrowth,
  meaningfulText,
  medicationLine,
  vaccinationNote,
  vaccinationSummary,
  type VaccinationSummary,
} from './healthOverview';
import { CARE_AGENT_FEATURE_ENABLED } from '../config/runtime';
import { DrugAllergyEditor } from '../components/DrugAllergyEditor';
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
  cardSurface,
  domainColors,
  radius,
  spacing,
  typography,
  uiColors,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { IconTile } from '../ui/IconTile';

/** Undefined while the feature is off. */
type DrugAllergyState = DrugAllergies | 'loading' | 'failed' | undefined;

type MedicalTab = 'overview' | 'info' | 'growth' | 'emergency' | 'schedule';

const tabs: Array<{ id: MedicalTab; label: string }> = [
  { id: 'overview', label: 'Tổng quan' },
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
  const [selectedTab, setSelectedTab] = useState<MedicalTab>(
    onSwitchProfile ? 'overview' : 'info',
  );
  const [isLoading, setLoading] = useState(true);
  const [isSaving, setSaving] = useState(false);
  const [isEditing, setEditing] = useState(false);
  const [birthdayInput, setBirthdayInput] = useState('');
  const [error, setError] = useState<string | null>(null);

  const [drugAllergies, setDrugAllergies] = useState<DrugAllergyState>();
  const loadedProfileId = profile?.id;
  const scroll = useRef<React.ComponentRef<typeof ScrollView>>(null);
  const scrollContent = useRef<React.ComponentRef<typeof View>>(null);

  /** Keeps the search field and its results above the keyboard. */
  const scrollToField = useCallback(
    (field: React.ComponentRef<typeof View>) => {
      // Wait for the keyboard to shrink the list, or the scroll stops short.
      requestAnimationFrame(() => {
        if (!scrollContent.current) return;
        field.measureLayout(scrollContent.current, (_x, y) =>
          scroll.current?.scrollTo({ y: Math.max(0, y - spacing.sm) }),
        );
      });
    },
    [],
  );

  useEffect(() => {
    if (!CARE_AGENT_FEATURE_ENABLED || !loadedProfileId) return;
    let alive = true;
    setDrugAllergies('loading');
    getDrugAllergies(accessToken, loadedProfileId, familyId)
      .catch(() => 'failed' as const)
      .then(value => {
        // The editor may already have reported something newer.
        if (alive) {
          setDrugAllergies(current =>
            current === 'loading' ? value : current,
          );
        }
      });
    return () => {
      alive = false;
    };
  }, [accessToken, familyId, loadedProfileId]);

  const shownProfileId = useRef(loadedProfileId);
  shownProfileId.current = loadedProfileId;
  const syncDrugAllergies = useCallback(
    (value: DrugAllergies | null, savedProfileId: number) => {
      if (savedProfileId === shownProfileId.current) {
        setDrugAllergies(value ?? 'failed');
      }
    },
    [],
  );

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
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      style={[styles.root, { backgroundColor: colors.background }]}
    >
      <View style={styles.header}>
        {onBack ? (
          <Pressable
            accessibilityLabel="Quay lại"
            accessibilityRole="button"
            onPress={onBack}
            style={styles.headerButton}
          >
            <Glyph name="arrowLeft" color={colors.text} size={22} />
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
          ref={scroll}
          innerViewRef={scrollContent}
          contentContainerStyle={styles.content}
          keyboardShouldPersistTaps="handled"
          showsVerticalScrollIndicator={false}
        >
          {selectedTab === 'overview' ? (
            <OverviewTab
              colors={colors}
              accessToken={accessToken}
              familyId={familyId}
              profile={profile}
              drugAllergies={drugAllergies}
              canEdit={canEdit}
              onEdit={() => {
                setSelectedTab('info');
                setEditing(true);
              }}
              onOpenEmergency={() => setSelectedTab('emergency')}
              onOpenGrowth={onOpenGrowth}
              onOpenMedication={onOpenMedication}
              onOpenVaccinations={onOpenVaccinations}
            />
          ) : selectedTab === 'info' ? (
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
              drugAllergyEditor={
                CARE_AGENT_FEATURE_ENABLED && profile.id ? (
                  <DrugAllergyEditor
                    colors={colors}
                    accessToken={accessToken}
                    profileId={profile.id}
                    familyId={familyId}
                    profileName={profile.fullName}
                    readOnly={!canEdit}
                    onSynced={syncDrugAllergies}
                    onSearchCovered={scrollToField}
                  />
                ) : null
              }
            />
          ) : selectedTab === 'growth' ? (
            <GrowthTab colors={colors} onOpenGrowth={onOpenGrowth} />
          ) : selectedTab === 'emergency' ? (
            <EmergencyTab
              colors={colors}
              profile={profile}
              drugAllergies={drugAllergies}
            />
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
    </KeyboardAvoidingView>
  );
}

function InfoTab({
  colors,
  profile,
  editable,
  birthdayInput,
  onBirthdayChange,
  onChange,
  drugAllergyEditor,
}: {
  colors: MediCareColors;
  profile: HealthProfile;
  editable: boolean;
  birthdayInput: string;
  onBirthdayChange: (value: string) => void;
  onChange: (values: Partial<HealthProfile>) => void;
  drugAllergyEditor: React.ReactNode;
}) {
  return (
    <>
      <SectionLabel colors={colors}>Thông tin cá nhân</SectionLabel>
      <View
        style={[
          styles.card,
          { backgroundColor: colors.surface, borderColor: colors.border },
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
          { backgroundColor: colors.surface, borderColor: colors.border },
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
          { backgroundColor: colors.surface, borderColor: colors.border },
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
        {drugAllergyEditor}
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

function OverviewTab({
  colors,
  accessToken,
  familyId,
  profile,
  drugAllergies,
  canEdit,
  onEdit,
  onOpenEmergency,
  onOpenGrowth,
  onOpenMedication,
  onOpenVaccinations,
}: {
  colors: MediCareColors;
  accessToken: string;
  familyId?: number | null;
  profile: HealthProfile;
  drugAllergies: DrugAllergyState;
  canEdit: boolean;
  onEdit: () => void;
  onOpenEmergency: () => void;
  onOpenGrowth?: () => void;
  onOpenMedication?: () => void;
  onOpenVaccinations?: () => void;
}) {
  const [medications, setMedications] = useState<Medication[] | null>(null);
  const [vaccines, setVaccines] = useState<VaccinationSummary | null>(null);
  const [growth, setGrowth] = useState<GrowthRecord | null | undefined>();
  const profileKey = profile.id;

  useEffect(() => {
    if (!profileKey) return;
    let alive = true;
    getMedications(accessToken, profileKey, familyId)
      .then(page => alive && setMedications(activeMedications(page.content)))
      .catch(() => alive && setMedications([]));
    getVaccinations(accessToken, profileKey, familyId)
      .then(
        page =>
          alive &&
          setVaccines(vaccinationSummary(page.content, todayLocalIsoDate())),
      )
      .catch(() => alive && setVaccines(null));
    getGrowthRecords(accessToken, profileKey, familyId)
      .then(page => alive && setGrowth(latestGrowth(page.content) ?? null))
      .catch(() => alive && setGrowth(null));
    return () => {
      alive = false;
    };
  }, [accessToken, familyId, profileKey]);

  const allergies = knownAllergies(profile, drugAllergies);
  const allergyGap = drugAllergyGap(profile, drugAllergies);
  const chronic = meaningfulText(profile.chronicDiseases);
  const facts = [ageLabel(profile.dateOfBirth), genderText(profile.gender)]
    .filter(Boolean)
    .join(' · ');
  const stats: Array<[string, string]> = [
    ['Nhóm máu', bloodTypeLabel(profile.bloodType)],
    ['Chiều cao', profile.height ? `${profile.height} cm` : 'Chưa có'],
    ['Cân nặng', profile.weight ? `${profile.weight} kg` : 'Chưa có'],
  ];
  const vaccinePercent =
    vaccines && vaccines.total > 0
      ? Math.round((vaccines.done / vaccines.total) * 100)
      : 0;

  return (
    <>
      <View style={[styles.overviewCard, cardSurface(colors)]}>
        <View style={styles.profileRow}>
          <View style={styles.profileText}>
            <Text style={[styles.profileName, { color: colors.text }]}>
              {profile.fullName}
            </Text>
            {facts ? (
              <Text style={[styles.statLabel, { color: colors.textSecondary }]}>
                {facts}
              </Text>
            ) : null}
          </View>
          {canEdit ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Sửa thông tin hồ sơ"
              onPress={onEdit}
              style={styles.touchTarget}
            >
              <Text style={[styles.action, { color: colors.primary }]}>
                Sửa
              </Text>
            </Pressable>
          ) : null}
        </View>
        <View style={styles.statRow}>
          {stats.map(([label, value]) => (
            <View
              key={label}
              style={[styles.stat, { backgroundColor: colors.background }]}
            >
              <Text style={[styles.statLabel, { color: colors.textSecondary }]}>
                {label}
              </Text>
              <Text style={[styles.statValue, { color: colors.text }]}>
                {value}
              </Text>
            </View>
          ))}
        </View>
        <View
          accessibilityRole={allergies ? 'alert' : undefined}
          style={[
            styles.allergy,
            {
              backgroundColor: allergies ? colors.errorSoft : colors.background,
            },
          ]}
        >
          {allergies ? (
            <Glyph name="warning" color={colors.error} size={16} />
          ) : null}
          <Text
            style={[
              styles.allergyText,
              { color: allergies ? colors.error : colors.textSecondary },
            ]}
          >
            {allergies
              ? ['Dị ứng: ' + allergies, allergyGap].filter(Boolean).join('. ')
              : allergyGap || 'Chưa ghi nhận dị ứng'}
          </Text>
        </View>
        {chronic ? (
          <Text style={[styles.chronic, { color: colors.textSecondary }]}>
            {`Bệnh nền: ${chronic}`}
          </Text>
        ) : null}
      </View>

      <View style={styles.sectionRow}>
        <SectionLabel colors={colors}>Thuốc đang dùng</SectionLabel>
        {onOpenMedication ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Xem tất cả thuốc"
            onPress={onOpenMedication}
            style={styles.touchTarget}
          >
            <Text style={[styles.sectionLink, { color: colors.primary }]}>
              Tất cả
            </Text>
          </Pressable>
        ) : null}
      </View>
      <View style={[styles.medList, cardSurface(colors)]}>
        {medications === null ? (
          <ActivityIndicator color={colors.primary} style={styles.medLoader} />
        ) : medications.length === 0 ? (
          <Text style={[styles.medEmpty, { color: colors.textSecondary }]}>
            Chưa có thuốc đang dùng.
          </Text>
        ) : (
          medications.slice(0, 3).map((medication, index) => (
            <View
              key={medication.id}
              style={[
                styles.medRow,
                index > 0 && {
                  borderTopWidth: StyleSheet.hairlineWidth,
                  borderTopColor: colors.border,
                },
              ]}
            >
              <IconTile domain="medication" icon="medicine" />
              <View style={styles.profileText}>
                <Text style={[styles.medName, { color: colors.text }]}>
                  {medication.medicineName}
                </Text>
                {medicationLine(medication) ? (
                  <Text
                    style={[styles.statLabel, { color: colors.textSecondary }]}
                  >
                    {medicationLine(medication)}
                  </Text>
                ) : null}
              </View>
            </View>
          ))
        )}
      </View>

      <View style={styles.summaryRow}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Mở tiêm chủng"
          disabled={!onOpenVaccinations}
          onPress={onOpenVaccinations}
          style={({ pressed }) => [
            styles.summaryCard,
            cardSurface(colors),
            pressed && styles.pressedTile,
          ]}
        >
          <View style={styles.summaryHead}>
            <Glyph
              name="vaccine"
              color={domainColors.vaccination.primary}
              size={20}
            />
            <Text style={[styles.summaryTitle, { color: colors.text }]}>
              Tiêm chủng
            </Text>
          </View>
          <Text style={[styles.statValue, { color: colors.text }]}>
            {vaccines && vaccines.total > 0
              ? `${vaccines.done}/${vaccines.total}`
              : '—'}
          </Text>
          <View
            style={[styles.progressTrack, { backgroundColor: colors.border }]}
          >
            <View
              style={[
                styles.progressFill,
                {
                  width: `${vaccinePercent}%`,
                  backgroundColor: domainColors.vaccination.primary,
                },
              ]}
            />
          </View>
          <Text
            style={[
              styles.statLabel,
              {
                color:
                  vaccines && (vaccines.overdue > 0 || vaccines.dueSoon > 0)
                    ? colors.warning
                    : colors.textSecondary,
              },
            ]}
          >
            {vaccines ? vaccinationNote(vaccines) : 'Chưa tải được'}
          </Text>
        </Pressable>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Mở tăng trưởng"
          disabled={!onOpenGrowth}
          onPress={onOpenGrowth}
          style={({ pressed }) => [
            styles.summaryCard,
            cardSurface(colors),
            pressed && styles.pressedTile,
          ]}
        >
          <View style={styles.summaryHead}>
            <Glyph
              name="growth"
              color={domainColors.growth.primary}
              size={20}
            />
            <Text style={[styles.summaryTitle, { color: colors.text }]}>
              Tăng trưởng
            </Text>
          </View>
          <Text style={[styles.statValue, { color: colors.text }]}>
            {growth ? `${growth.weightKg} kg · ${growth.heightCm} cm` : '—'}
          </Text>
          <Text
            style={[
              styles.statLabel,
              {
                color: growth?.isAnomalous
                  ? colors.warning
                  : colors.textSecondary,
              },
            ]}
          >
            {growth === undefined
              ? 'Đang tải'
              : growthNote(growth ?? undefined)}
          </Text>
        </Pressable>
      </View>

      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Mở thông tin khẩn cấp"
        onPress={onOpenEmergency}
        style={({ pressed }) => [
          styles.emergencyRow,
          { borderColor: colors.error, backgroundColor: colors.surface },
          pressed && styles.pressedTile,
        ]}
      >
        <Text style={[styles.emergencyRowText, { color: colors.error }]}>
          Thông tin khẩn cấp và gọi 115
        </Text>
        <Glyph name="arrowRight" color={colors.error} size={18} />
      </Pressable>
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
  drugAllergies,
}: {
  colors: MediCareColors;
  profile: HealthProfile;
  drugAllergies: DrugAllergyState;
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
          Dị ứng:{' '}
          {[
            knownAllergies(profile, drugAllergies),
            drugAllergyGap(profile, drugAllergies),
          ]
            .filter(Boolean)
            .join('. ') ||
            profile.allergies?.trim() ||
            'Không có thông tin'}
        </Text>
        <Text style={styles.emergencyLine}>
          Bệnh nền: {profile.chronicDiseases?.trim() || 'Không có thông tin'}
        </Text>
      </View>
      <SectionLabel colors={colors}>Liên hệ khẩn cấp</SectionLabel>
      <View
        style={[
          styles.card,
          { backgroundColor: colors.surface, borderColor: colors.border },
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

/** The free-text note and the medicines picked from the catalog, together. */
function knownAllergies(profile: HealthProfile, drug: DrugAllergyState) {
  const labels =
    typeof drug === 'object' ? drug.items.map(item => item.label) : [];
  return [meaningfulText(profile.allergies), ...labels]
    .filter(Boolean)
    .join('; ');
}

/** Says what is missing, so an empty list is never read as "no allergy". */
function drugAllergyGap(profile: HealthProfile, drug: DrugAllergyState) {
  if (drug === 'failed') return 'Chưa tải được dị ứng thuốc';
  if (drug === 'loading') return 'Đang tải dị ứng thuốc';
  if (
    typeof drug === 'object' &&
    drug.status === 'NONE' &&
    !meaningfulText(profile.allergies)
  ) {
    return 'Không có dị ứng thuốc';
  }
  return undefined;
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
  touchTarget: {
    minWidth: 48,
    minHeight: 48,
    paddingHorizontal: spacing.xs,
    alignItems: 'center',
    justifyContent: 'center',
  },
  profileRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  profileText: { flex: 1, gap: 2 },
  profileName: { ...typography.section },
  sectionRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  sectionLink: { ...typography.label, marginTop: spacing.xs },
  medList: { paddingHorizontal: spacing.md },
  medLoader: { marginVertical: spacing.md },
  medEmpty: { ...typography.bodySmall, paddingVertical: spacing.md },
  medRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingVertical: spacing.sm,
  },
  medName: { ...typography.label },
  summaryRow: { flexDirection: 'row', gap: spacing.sm },
  summaryCard: { flex: 1, padding: spacing.md, gap: spacing.xs },
  summaryHead: { flexDirection: 'row', alignItems: 'center', gap: spacing.xs },
  summaryTitle: { ...typography.label },
  progressTrack: { height: 6, borderRadius: 3, overflow: 'hidden' },
  progressFill: { height: 6, borderRadius: 3 },
  overviewCard: { padding: spacing.md, gap: spacing.sm },
  statRow: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  stat: {
    flexGrow: 1,
    flexBasis: '30%',
    minWidth: 88,
    borderRadius: radius.sm,
    padding: spacing.sm,
    gap: 2,
  },
  statLabel: { ...typography.bodySmall, fontSize: 12, lineHeight: 16 },
  statValue: { ...typography.section },
  allergy: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.sm,
  },
  allergyText: { ...typography.label },
  chronic: { ...typography.bodySmall },
  pressedTile: { opacity: 0.8 },
  emergencyRow: {
    minHeight: 52,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    marginTop: spacing.xs,
  },
  emergencyRowText: { ...typography.label },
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
