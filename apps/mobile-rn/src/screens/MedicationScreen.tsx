import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Modal,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
  type ScrollViewInstance,
} from 'react-native';
import {
  checkInMedication,
  createMedication,
  getMedications,
  getTodayMedicationLogs,
  updateMedication,
  type MedicationCreateRequest,
  type MedicationFrequency,
  type Medication,
  type MedicationLog,
  type MedicineUnit,
} from '../api/medication';
import { ApiError } from '../api/http';
import { PickerShortcut } from '../components/PickerShortcut';
import { CareContextBanner } from '../components/CareContextBanner';
import { todayLocalIsoDate } from './localCalendarDate';
import { Glyph } from '../ui/Glyph';
import { IconTile } from '../ui/IconTile';
import {
  domainColors,
  radius,
  spacing,
  typography,
  uiColors,
  type MediCareColors,
} from '../theme/tokens';

export function MedicationScreen({
  colors,
  accessToken,
  profileId,
  familyId,
  profileName,
  familyName,
  canEdit = true,
  onBack,
  onOpenOcr,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId?: number | null;
  familyId?: number | null;
  profileName?: string;
  familyName?: string;
  canEdit?: boolean;
  onBack?: () => void;
  onOpenOcr?: () => void;
}) {
  const [medications, setMedications] = useState<Medication[]>([]);
  const [logs, setLogs] = useState<MedicationLog[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [isEditorOpen, setEditorOpen] = useState(false);
  const [editingMedication, setEditingMedication] = useState<Medication | null>(
    null,
  );
  const [draft, setDraft] = useState<MedicationCreateRequest>(() =>
    emptyDraft(),
  );
  const [isSaving, setSaving] = useState(false);
  const scrollRef = useRef<ScrollViewInstance>(null);
  const { width, fontScale } = useWindowDimensions();
  const compactHeader = width <= 380 || fontScale >= 1.5;

  const load = useCallback(async () => {
    if (!profileId) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const [medicationPage, today] = await Promise.all([
        getMedications(accessToken, profileId, familyId),
        getTodayMedicationLogs(accessToken, profileId, familyId),
      ]);
      setMedications(medicationPage.content);
      setLogs(today);
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải lịch thuốc.',
      );
    } finally {
      setLoading(false);
    }
  }, [accessToken, profileId, familyId]);

  useEffect(() => {
    load();
  }, [load]);

  async function checkIn(log: MedicationLog) {
    if (!canEdit) return;
    try {
      await checkInMedication(accessToken, log.id, 'TAKEN', familyId);
      setLogs(current =>
        current.map(item =>
          item.id === log.id
            ? { ...item, status: 'TAKEN', takenTime: new Date().toISOString() }
            : item,
        ),
      );
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể cập nhật lịch thuốc.',
      );
      scrollRef.current?.scrollTo({ y: 0, animated: true });
    }
  }

  function openCreate() {
    if (!canEdit) return;
    setEditingMedication(null);
    setDraft(emptyDraft());
    setError(null);
    setEditorOpen(true);
  }

  function openEdit(medication: Medication) {
    if (!canEdit) return;
    setEditingMedication(medication);
    setDraft({
      medicineName: medication.medicineName,
      dosage: medication.dosage,
      doseQuantity: medication.doseQuantity,
      doseUnit: medication.doseUnit as MedicationCreateRequest['doseUnit'],
      frequency: (medication.frequency as MedicationFrequency) || 'ONCE_DAILY',
      timesPerDay: medication.timesPerDay,
      timeSlots: medication.timeSlots,
      startDate: medication.startDate || todayLocalIsoDate(),
      endDate: medication.endDate,
      notes: medication.notes,
    });
    setError(null);
    setEditorOpen(true);
  }

  async function saveMedication() {
    if (!canEdit) return;
    if (!profileId || !draft.medicineName.trim() || !draft.startDate) {
      setError('Vui lòng nhập tên thuốc và ngày bắt đầu.');
      scrollRef.current?.scrollTo({ y: 0, animated: true });
      return;
    }
    if (draft.doseQuantity != null && draft.doseQuantity <= 0) {
      setError('Số lượng liều phải lớn hơn 0.');
      scrollRef.current?.scrollTo({ y: 0, animated: true });
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const payload = {
        ...draft,
        doseQuantity: draft.doseQuantity ?? undefined,
        doseUnit:
          draft.doseQuantity != null ? draft.doseUnit || 'TABLET' : undefined,
        medicineName: draft.medicineName.trim(),
        dosage: draft.dosage?.trim() || undefined,
        notes: draft.notes?.trim() || undefined,
        timeSlots: draft.timeSlots?.filter(Boolean),
      };
      if (editingMedication) {
        await updateMedication(
          accessToken,
          editingMedication.id,
          payload,
          familyId,
        );
      } else {
        await createMedication(accessToken, profileId, payload, familyId);
      }
      setEditorOpen(false);
      await load();
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể lưu đơn thuốc.',
      );
      scrollRef.current?.scrollTo({ y: 0, animated: true });
    } finally {
      setSaving(false);
    }
  }

  const isScheduleEmpty = logs.length === 0 && medications.length === 0;

  return (
    <View style={[styles.root, { backgroundColor: colors.background }]}>
      <View style={[styles.header, compactHeader && styles.headerCompact]}>
        <View style={styles.headerControls}>
          {onBack ? (
            <Pressable
              accessibilityLabel="Quay lại"
              accessibilityRole="button"
              onPress={onBack}
              style={styles.backButton}
            >
              <Text style={[styles.backText, { color: colors.primary }]}>
                ←
              </Text>
            </Pressable>
          ) : null}
          <IconTile domain="medication" icon="medicine" size="sm" />
        </View>
        <View
          style={[styles.headerBody, compactHeader && styles.headerBodyCompact]}
        >
          <Text style={[styles.title, { color: colors.text }]}>
            {compactHeader ? 'Lịch thuốc' : 'Lịch uống thuốc'}
          </Text>
          <Text
            style={[styles.headerSubtitle, { color: colors.textSecondary }]}
          >
            {compactHeader
              ? 'Theo hồ sơ đang xem'
              : 'Liều dùng và giờ uống theo hồ sơ đang xem'}
          </Text>
        </View>
      </View>

      <ScrollView
        ref={scrollRef}
        contentContainerStyle={styles.content}
        keyboardShouldPersistTaps="handled"
        showsVerticalScrollIndicator={false}
      >
        <CareContextBanner
          colors={colors}
          profileName={profileName}
          familyName={familyName}
          canEdit={canEdit}
        />
        {error ? (
          <Text
            accessibilityRole="alert"
            style={[styles.error, { color: colors.error }]}
          >
            {error}
          </Text>
        ) : null}
        {!profileId ? (
          <Empty
            colors={colors}
            title="Chưa có hồ sơ sức khỏe"
            text="Hoàn tất hồ sơ để bắt đầu theo dõi thuốc."
          />
        ) : isLoading ? (
          <ActivityIndicator color={colors.primary} style={styles.loader} />
        ) : isEditorOpen && canEdit ? (
          <>
            {onOpenOcr ? (
              <Pressable
                accessibilityRole="button"
                accessibilityLabel="Phân tích toa thuốc bằng AI"
                onPress={onOpenOcr}
                style={[
                  styles.ocrButton,
                  { borderColor: domainColors.ai.primary },
                ]}
              >
                <Glyph
                  name="medicine"
                  color={domainColors.ai.primary}
                  size={20}
                />
                <Text
                  style={[
                    styles.ocrButtonText,
                    { color: domainColors.ai.primary },
                  ]}
                >
                  Quét toa thuốc bằng AI
                </Text>
              </Pressable>
            ) : null}
            <MedicationEditor
              colors={colors}
              draft={draft}
              isSaving={isSaving}
              isEditing={Boolean(editingMedication)}
              onCancel={() => setEditorOpen(false)}
              onChange={setDraft}
              onSave={saveMedication}
            />
          </>
        ) : isScheduleEmpty ? (
          <View
            style={[styles.emptySchedule, { backgroundColor: colors.surface }]}
          >
            <Text style={[styles.emptyScheduleTitle, { color: colors.text }]}>
              Chưa có lịch thuốc
            </Text>
            <Text
              style={[styles.emptyScheduleText, { color: colors.textMuted }]}
            >
              {canEdit
                ? 'Tạo lịch để theo dõi giờ uống.'
                : 'Chưa có lịch thuốc cho hồ sơ này.'}
            </Text>
            {canEdit ? (
              <Pressable
                accessibilityLabel="Tạo lịch đầu tiên"
                accessibilityRole="button"
                onPress={openCreate}
                style={[
                  styles.createFirstButton,
                  { backgroundColor: colors.primary },
                ]}
              >
                <Text
                  style={[styles.createFirstText, { color: colors.onPrimary }]}
                >
                  Tạo lịch đầu tiên
                </Text>
              </Pressable>
            ) : null}
          </View>
        ) : (
          <>
            {logs.length ? (
              <>
                <Text style={[styles.sectionTitle, { color: colors.text }]}>
                  Hôm nay
                </Text>
                {logs.map(log => (
                  <LogCard
                    key={log.id}
                    colors={colors}
                    log={log}
                    canEdit={canEdit}
                    onCheckIn={() => checkIn(log)}
                  />
                ))}
              </>
            ) : null}
            {medications.length ? (
              <>
                <Text style={[styles.sectionTitle, { color: colors.text }]}>
                  Đơn thuốc đang theo dõi
                </Text>
                {medications.map(medication => (
                  <MedicationCard
                    key={medication.id}
                    colors={colors}
                    medication={medication}
                    canEdit={canEdit}
                    onEdit={() => openEdit(medication)}
                  />
                ))}
              </>
            ) : null}
          </>
        )}
      </ScrollView>

      {profileId &&
      canEdit &&
      !isLoading &&
      !isEditorOpen &&
      !isScheduleEmpty ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Thêm đơn thuốc"
          onPress={openCreate}
          style={({ pressed }) => [
            styles.fab,
            { backgroundColor: colors.primary },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.fabText, { color: colors.onPrimary }]}>+</Text>
        </Pressable>
      ) : null}
    </View>
  );
}

function LogCard({
  colors,
  log,
  canEdit,
  onCheckIn,
}: {
  colors: MediCareColors;
  log: MedicationLog;
  canEdit: boolean;
  onCheckIn: () => void;
}) {
  const completed = log.status === 'TAKEN' || log.status === 'SKIPPED';
  return (
    <View
      style={[
        styles.card,
        { backgroundColor: colors.surface, borderColor: colors.outline },
      ]}
    >
      <View style={styles.cardHeader}>
        <IconTile domain="medication" icon="medicine" />
        <Text style={[styles.cardTitle, { color: colors.text }]}>
          {log.medicineName}
        </Text>
      </View>
      <Text style={[styles.cardText, { color: colors.textSecondary }]}>
        {log.dosage || 'Theo liều kê đơn'} · {formatTime(log.scheduledTime)}
      </Text>
      {completed ? (
        <Text
          style={[
            styles.status,
            {
              color:
                log.status === 'TAKEN' ? colors.success : colors.textSecondary,
            },
          ]}
        >
          {log.status === 'TAKEN' ? 'Đã uống' : 'Đã bỏ qua'}
        </Text>
      ) : canEdit ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Đánh dấu đã uống ${log.medicineName}`}
          onPress={onCheckIn}
          style={({ pressed }) => [
            styles.checkButton,
            { backgroundColor: colors.success },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.checkText, { color: colors.onPrimary }]}>
            Đã uống
          </Text>
        </Pressable>
      ) : null}
    </View>
  );
}

function MedicationCard({
  colors,
  medication,
  canEdit,
  onEdit,
}: {
  colors: MediCareColors;
  medication: Medication;
  canEdit: boolean;
  onEdit: () => void;
}) {
  return (
    <View
      style={[
        styles.card,
        { backgroundColor: colors.surface, borderColor: colors.outline },
      ]}
    >
      <View style={styles.cardHeader}>
        <IconTile domain="medication" icon="medicine" />
        <Text style={[styles.cardTitle, { color: colors.text }]}>
          {medication.medicineName}
        </Text>
      </View>
      <Text style={[styles.cardText, { color: colors.textSecondary }]}>
        {medication.dosage || 'Chưa có liều dùng'}
      </Text>
      {medication.doseQuantity != null && medication.doseUnit ? (
        <Text style={[styles.cardText, { color: colors.textSecondary }]}>
          Mỗi lần: {medication.doseQuantity}{' '}
          {medicineUnitLabel(medication.doseUnit)}
        </Text>
      ) : null}
      <Text style={[styles.cardText, { color: colors.textSecondary }]}>
        {medicationFrequencyLabel(medication.frequency)} ·{' '}
        {(medication.timeSlots || []).join(', ') || 'Chưa đặt giờ'}
      </Text>
      {canEdit ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Chỉnh sửa ${medication.medicineName}`}
          onPress={onEdit}
          style={({ pressed }) => [
            styles.editButton,
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.editText, { color: colors.primary }]}>Sửa</Text>
        </Pressable>
      ) : null}
    </View>
  );
}

function MedicationEditor({
  colors,
  draft,
  isSaving,
  isEditing,
  onCancel,
  onChange,
  onSave,
}: {
  colors: MediCareColors;
  draft: MedicationCreateRequest;
  isSaving: boolean;
  isEditing: boolean;
  onCancel: () => void;
  onChange: React.Dispatch<React.SetStateAction<MedicationCreateRequest>>;
  onSave: () => void;
}) {
  const [isUnitPickerOpen, setUnitPickerOpen] = useState(false);
  const frequencies: MedicationFrequency[] = [
    'ONCE_DAILY',
    'TWICE_DAILY',
    'THREE_TIMES_DAILY',
    'AS_NEEDED',
  ];
  return (
    <View style={[styles.editor, { backgroundColor: colors.surface }]}>
      <View style={styles.editorHeader}>
        <Text style={[styles.editorTitle, { color: colors.text }]}>
          {isEditing ? 'Chỉnh sửa đơn thuốc' : 'Thêm đơn thuốc'}
        </Text>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Đóng"
          onPress={onCancel}
          style={styles.closeButton}
        >
          <Text style={[styles.closeText, { color: colors.textSecondary }]}>
            ×
          </Text>
        </Pressable>
      </View>
      <EditorField
        colors={colors}
        label="Tên thuốc *"
        value={draft.medicineName}
        onChangeText={value =>
          onChange(current => ({ ...current, medicineName: value }))
        }
      />
      <EditorField
        colors={colors}
        label="Liều dùng"
        value={draft.dosage || ''}
        onChangeText={value =>
          onChange(current => ({ ...current, dosage: value }))
        }
      />
      <View style={styles.editorRow}>
        <View style={styles.editorHalf}>
          <EditorField
            colors={colors}
            label="Số lượng"
            keyboardType="decimal-pad"
            value={draft.doseQuantity == null ? '' : String(draft.doseQuantity)}
            onChangeText={value =>
              onChange(current => ({
                ...current,
                doseQuantity: parseNumber(value),
              }))
            }
          />
        </View>
        <View style={styles.editorHalf}>
          <Text style={[styles.editorLabel, { color: colors.textSecondary }]}>
            Đơn vị liều
          </Text>
          <Pressable
            accessibilityLabel={`Chọn đơn vị liều, hiện tại ${medicineUnitLabel(
              draft.doseUnit || 'TABLET',
            )}`}
            accessibilityRole="button"
            onPress={() => setUnitPickerOpen(true)}
            style={({ pressed }) => [
              styles.unitButton,
              {
                backgroundColor: colors.background,
                borderColor: colors.outline,
              },
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.unitButtonText, { color: colors.text }]}>
              {medicineUnitLabel(draft.doseUnit || 'TABLET')}
            </Text>
            <Glyph name="chevronDown" color={colors.textSecondary} size={18} />
          </Pressable>
        </View>
      </View>
      <PickerShortcut
        colors={colors}
        label="Chọn ngày bắt đầu uống thuốc"
        mode="date"
        format="iso-date"
        value={draft.startDate}
        onChange={startDate => onChange(current => ({ ...current, startDate }))}
      />
      <EditorField
        colors={colors}
        label="Ngày bắt đầu *"
        value={draft.startDate}
        onChangeText={value =>
          onChange(current => ({ ...current, startDate: value }))
        }
      />
      <Text style={[styles.unitHint, { color: colors.textMuted }]}>
        Có thể để trống số lượng nếu chỉ muốn ghi chú liều bằng chữ.
      </Text>
      <Text style={[styles.editorLabel, { color: colors.textSecondary }]}>
        Tần suất
      </Text>
      <View style={styles.frequencyRow}>
        {frequencies.map(frequency => (
          <Pressable
            key={frequency}
            accessibilityLabel={`Tần suất ${frequencyLabel(frequency)}`}
            accessibilityRole="radio"
            accessibilityState={{ selected: draft.frequency === frequency }}
            onPress={() => onChange(current => ({ ...current, frequency }))}
            style={[
              styles.frequency,
              {
                backgroundColor:
                  draft.frequency === frequency
                    ? colors.primary
                    : colors.surfaceLow,
                borderColor:
                  draft.frequency === frequency
                    ? colors.primary
                    : colors.outline,
              },
            ]}
          >
            <Text
              style={[
                styles.frequencyText,
                {
                  color:
                    draft.frequency === frequency
                      ? colors.onPrimary
                      : colors.textSecondary,
                },
              ]}
            >
              {frequencyLabel(frequency)}
            </Text>
          </Pressable>
        ))}
      </View>
      <EditorField
        colors={colors}
        label="Giờ uống (cách nhau bằng dấu phẩy)"
        value={(draft.timeSlots || []).join(', ')}
        onChangeText={value =>
          onChange(current => ({
            ...current,
            timeSlots: value
              .split(',')
              .map(item => item.trim())
              .filter(Boolean),
          }))
        }
      />
      <EditorField
        colors={colors}
        label="Ghi chú"
        multiline
        value={draft.notes || ''}
        onChangeText={value =>
          onChange(current => ({ ...current, notes: value }))
        }
      />
      <View style={styles.editorActions}>
        <Pressable
          accessibilityLabel="Hủy chỉnh sửa thuốc"
          accessibilityRole="button"
          onPress={onCancel}
          style={[styles.cancelButton, { borderColor: colors.outline }]}
        >
          <Text style={[styles.cancelText, { color: colors.textSecondary }]}>
            Hủy
          </Text>
        </Pressable>
        <Pressable
          accessibilityLabel="Lưu thuốc"
          accessibilityRole="button"
          disabled={isSaving}
          onPress={onSave}
          style={[
            styles.saveButton,
            { backgroundColor: colors.primary },
            isSaving && styles.disabled,
          ]}
        >
          {isSaving ? (
            <ActivityIndicator color={colors.onPrimary} />
          ) : (
            <Text style={[styles.saveText, { color: colors.onPrimary }]}>
              Lưu
            </Text>
          )}
        </Pressable>
      </View>
      <MedicineUnitPicker
        colors={colors}
        selectedUnit={draft.doseUnit || 'TABLET'}
        visible={isUnitPickerOpen}
        onClose={() => setUnitPickerOpen(false)}
        onSelect={doseUnit => {
          onChange(current => ({ ...current, doseUnit }));
          setUnitPickerOpen(false);
        }}
      />
    </View>
  );
}

function MedicineUnitPicker({
  colors,
  selectedUnit,
  visible,
  onClose,
  onSelect,
}: {
  colors: MediCareColors;
  selectedUnit: MedicineUnit;
  visible: boolean;
  onClose: () => void;
  onSelect: (unit: MedicineUnit) => void;
}) {
  const units: MedicineUnit[] = [
    'TABLET',
    'CAPSULE',
    'ML',
    'MG',
    'G',
    'DROP',
    'PUFF',
    'SACHET',
    'PIECE',
    'VIAL',
    'AMPOULE',
    'TUBE',
    'SPRAY',
    'PATCH',
    'BOTTLE',
    'DOSE',
    'OTHER',
  ];

  return (
    <Modal
      animationType="slide"
      onRequestClose={onClose}
      transparent
      visible={visible}
    >
      <View style={styles.unitModalBackdrop}>
        <View
          accessibilityViewIsModal
          style={[styles.unitModal, { backgroundColor: colors.surface }]}
        >
          <View style={styles.unitModalHeader}>
            <Text style={[styles.editorTitle, { color: colors.text }]}>
              Chọn đơn vị liều
            </Text>
            <Pressable
              accessibilityLabel="Đóng danh sách đơn vị liều"
              accessibilityRole="button"
              onPress={onClose}
              style={styles.closeButton}
            >
              <Text style={[styles.closeText, { color: colors.textSecondary }]}>
                ×
              </Text>
            </Pressable>
          </View>
          <ScrollView>
            {units.map(unit => (
              <Pressable
                accessibilityLabel={medicineUnitLabel(unit)}
                key={unit}
                accessibilityRole="radio"
                accessibilityState={{ selected: selectedUnit === unit }}
                onPress={() => onSelect(unit)}
                style={[
                  styles.unitOption,
                  {
                    backgroundColor:
                      selectedUnit === unit
                        ? colors.primarySoft
                        : colors.surface,
                    borderColor: colors.outline,
                  },
                ]}
              >
                <Text style={[styles.unitOptionText, { color: colors.text }]}>
                  {medicineUnitLabel(unit)}
                </Text>
                {selectedUnit === unit ? (
                  <Glyph name="check" color={colors.primary} size={20} />
                ) : null}
              </Pressable>
            ))}
          </ScrollView>
        </View>
      </View>
    </Modal>
  );
}

function EditorField({
  colors,
  label,
  value,
  onChangeText,
  keyboardType,
  multiline,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  keyboardType?: 'default' | 'decimal-pad';
  multiline?: boolean;
}) {
  return (
    <View style={styles.editorField}>
      <Text style={[styles.editorLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={label}
        keyboardType={keyboardType}
        multiline={multiline}
        onChangeText={onChangeText}
        placeholderTextColor={colors.textMuted}
        style={[
          styles.editorInput,
          {
            backgroundColor: colors.background,
            borderColor: colors.outline,
            color: colors.text,
          },
          multiline && styles.editorMultiline,
        ]}
        value={value}
      />
    </View>
  );
}

function emptyDraft(): MedicationCreateRequest {
  return {
    medicineName: '',
    doseUnit: 'TABLET',
    frequency: 'ONCE_DAILY',
    timesPerDay: 1,
    timeSlots: ['08:00'],
    startDate: todayLocalIsoDate(),
  };
}

function medicineUnitLabel(unit: MedicineUnit) {
  switch (unit) {
    case 'TABLET':
      return 'Viên';
    case 'CAPSULE':
      return 'Viên nang';
    case 'ML':
      return 'ml';
    case 'MG':
      return 'mg';
    case 'G':
      return 'g';
    case 'DROP':
      return 'Giọt';
    case 'PUFF':
      return 'Nhát xịt';
    case 'SACHET':
      return 'Gói';
    case 'PIECE':
      return 'Miếng';
    case 'VIAL':
      return 'Lọ';
    case 'AMPOULE':
      return 'Ống thuốc';
    case 'TUBE':
      return 'Tuýp';
    case 'SPRAY':
      return 'Lần xịt';
    case 'PATCH':
      return 'Miếng dán';
    case 'BOTTLE':
      return 'Chai';
    case 'DOSE':
      return 'Liều';
    case 'OTHER':
      return 'Khác';
  }
}

function parseNumber(value: string) {
  const trimmed = value.trim();
  if (!trimmed) return undefined;
  const number = Number(trimmed);
  return Number.isFinite(number) ? number : undefined;
}

function frequencyLabel(frequency: MedicationFrequency) {
  switch (frequency) {
    case 'TWICE_DAILY':
      return '2 lần/ngày';
    case 'THREE_TIMES_DAILY':
      return '3 lần/ngày';
    case 'AS_NEEDED':
      return 'Khi cần';
    default:
      return '1 lần/ngày';
  }
}

function medicationFrequencyLabel(frequency?: string) {
  switch (frequency) {
    case 'ONCE_DAILY':
    case 'TWICE_DAILY':
    case 'THREE_TIMES_DAILY':
    case 'AS_NEEDED':
      return frequencyLabel(frequency);
    default:
      return frequency || 'Theo lịch';
  }
}

function Empty({
  colors,
  title,
  text,
}: {
  colors: MediCareColors;
  title: string;
  text: string;
}) {
  return (
    <View style={[styles.empty, { backgroundColor: colors.surface }]}>
      <Text style={[styles.emptyTitle, { color: colors.text }]}>{title}</Text>
      <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
        {text}
      </Text>
    </View>
  );
}
function formatTime(value: string) {
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? value
    : date.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  header: {
    minHeight: 72,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingHorizontal: spacing.md,
  },
  headerCompact: {
    minHeight: 0,
    flexDirection: 'column',
    alignItems: 'stretch',
    gap: spacing.xs,
    paddingVertical: spacing.sm,
  },
  headerControls: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  headerBody: { flex: 1 },
  headerBodyCompact: { flex: 0 },
  headerSubtitle: typography.bodySmall,
  content: {
    paddingHorizontal: spacing.md,
    paddingBottom: 112,
    gap: spacing.md,
  },
  title: { ...typography.title, fontSize: 22, lineHeight: 30 },
  backButton: {
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
    marginLeft: -spacing.sm,
  },
  backText: { fontSize: 30, lineHeight: 34 },
  ocrButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    borderWidth: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
    paddingHorizontal: spacing.md,
  },
  ocrButtonText: typography.label,
  error: typography.bodySmall,
  loader: { marginVertical: spacing.xxl },
  sectionTitle: { ...typography.section, marginTop: spacing.sm },
  emptySchedule: {
    borderRadius: radius.card,
    padding: spacing.md,
    alignItems: 'flex-start',
    gap: spacing.xs,
  },
  emptyScheduleTitle: typography.title,
  emptyScheduleText: { ...typography.bodySmall },
  createFirstButton: {
    minHeight: 48,
    alignSelf: 'flex-start',
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.xl,
  },
  createFirstText: typography.label,
  fab: {
    position: 'absolute',
    right: spacing.lg,
    bottom: spacing.lg,
    width: 64,
    height: 64,
    borderRadius: 22,
    alignItems: 'center',
    justifyContent: 'center',
    shadowColor: uiColors.shadowStrong,
    shadowOpacity: 0.22,
    shadowRadius: 7,
    shadowOffset: { width: 0, height: 4 },
    elevation: 7,
  },
  fabText: { fontSize: 38, lineHeight: 42, fontWeight: '400' },
  card: {
    minHeight: 88,
    borderRadius: radius.md,
    borderWidth: StyleSheet.hairlineWidth,
    padding: spacing.md,
    gap: spacing.sm,
  },
  cardHeader: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  cardTitle: { ...typography.section, flex: 1 },
  cardText: typography.body,
  status: { ...typography.label, alignSelf: 'flex-start' },
  checkButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    alignSelf: 'flex-start',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  checkText: typography.label,
  empty: { borderRadius: radius.md, padding: spacing.lg },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, marginTop: spacing.xs },
  pressed: { opacity: 0.78 },
  editButton: {
    minHeight: 48,
    alignSelf: 'flex-start',
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  editText: typography.label,
  editor: { borderRadius: radius.lg, padding: spacing.md, gap: spacing.sm },
  editorHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  editorTitle: typography.title,
  closeButton: {
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  closeText: { fontSize: 28, lineHeight: 32 },
  editorField: { gap: spacing.xs },
  unitButton: {
    minHeight: 48,
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.sm,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  unitButtonText: typography.label,
  unitHint: typography.bodySmall,
  unitModalBackdrop: {
    flex: 1,
    justifyContent: 'flex-end',
    backgroundColor: 'rgba(12, 25, 38, 0.42)',
  },
  unitModal: {
    maxHeight: '78%',
    borderTopLeftRadius: radius.lg,
    borderTopRightRadius: radius.lg,
    padding: spacing.md,
    gap: spacing.sm,
  },
  unitModalHeader: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  unitOption: {
    minHeight: 52,
    borderBottomWidth: StyleSheet.hairlineWidth,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: spacing.sm,
  },
  unitOptionText: typography.body,
  editorLabel: typography.label,
  editorInput: {
    minHeight: 48,
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.sm,
    fontSize: 16,
  },
  editorMultiline: {
    minHeight: 82,
    textAlignVertical: 'top',
    paddingTop: spacing.sm,
  },
  editorRow: { gap: spacing.sm },
  editorHalf: { width: '100%' },
  frequencyRow: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  frequency: {
    borderRadius: radius.pill,
    borderWidth: 1,
    paddingHorizontal: spacing.sm,
    minHeight: 48,
    justifyContent: 'center',
    paddingVertical: spacing.sm,
  },
  frequencyText: typography.bodySmall,
  editorActions: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    gap: spacing.sm,
    marginTop: spacing.sm,
  },
  cancelButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    borderWidth: 1,
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  cancelText: typography.label,
  saveButton: {
    minHeight: 48,
    minWidth: 90,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  saveText: typography.label,
  disabled: { opacity: 0.65 },
});
