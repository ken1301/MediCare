import React, { useRef, useState } from 'react';
import {
  ActivityIndicator,
  Modal,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { ApiError } from '../api/http';
import { createMedication, type MedicineUnit } from '../api/medication';
import { parseOcrText, recognizePrescriptionImage } from '../api/ocr';
import { PickerShortcut } from '../components/PickerShortcut';
import { CareContextBanner } from '../components/CareContextBanner';
import {
  buildOcrMedicationRequest,
  createOcrDraft,
  OCR_FREQUENCIES,
  type OcrMedicationDraft,
} from './ocrMedicationDraft';
import {
  scanPrescriptionText,
  pickPrescriptionImage,
} from '../native/ocrScanner';
import { VAIPE_SERVER_ENABLED } from '../config/runtime';
import { Glyph } from '../ui/Glyph';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

const MAX_OCR_TEXT_LENGTH = 10_000;

export function OcrScreen({
  colors,
  accessToken,
  profileId,
  familyId,
  profileName,
  canEdit = true,
  onBack,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId?: number | null;
  familyId?: number | null;
  profileName?: string;
  canEdit?: boolean;
  onBack: () => void;
}) {
  const [rawText, setRawText] = useState('');
  const [engine, setEngine] = useState('mlkit');
  const [consentGiven, setConsentGiven] = useState(false);
  const [parsed, setParsed] = useState<OcrMedicationDraft[]>([]);
  const [isParsing, setParsing] = useState(false);
  const [isScanning, setScanning] = useState(false);
  const [isSaving, setSaving] = useState(false);
  const [saveStatuses, setSaveStatuses] = useState<SaveStatus[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const busy = useRef(false);
  const parseAttempt = useRef({ text: '', key: '' });
  const isBusy = isScanning || isParsing || isSaving;
  const hasUncertainSave = saveStatuses.includes('uncertain');
  const hasSaved = saveStatuses.includes('saved');

  function changeRawText(value: string) {
    if (busy.current || hasUncertainSave) return;
    setRawText(value.slice(0, MAX_OCR_TEXT_LENGTH));
    setParsed([]);
    setSaveStatuses([]);
    setNotice(null);
  }

  async function scan(source: 'camera' | 'gallery') {
    if (busy.current || hasUncertainSave || !canEdit) return;
    if (engine === 'vaipe' && !consentGiven) {
      setError(
        'Bạn cần đồng ý gửi ảnh toa thuốc lên máy chủ để nhận dạng bằng VAIPe.',
      );
      return;
    }
    busy.current = true;
    setScanning(true);
    setError(null);
    setNotice(null);
    try {
      let text: string | null;
      if (engine === 'vaipe') {
        const imageBase64 = await pickPrescriptionImage(source);
        if (imageBase64 === null) return;
        text = (await recognizePrescriptionImage(accessToken, imageBase64))
          .rawText;
      } else {
        text = await scanPrescriptionText(source);
      }
      if (text === null) {
        return;
      }
      if (!text) {
        setError(
          'Không nhận diện được chữ trong ảnh. Bạn có thể nhập hoặc dán văn bản thủ công.',
        );
        return;
      }
      setRawText(text.slice(0, MAX_OCR_TEXT_LENGTH));
      setParsed([]);
      setSaveStatuses([]);
      setNotice(
        engine === 'vaipe'
          ? 'Đã nhận dạng bằng VAIPe trên máy chủ. Hãy kiểm tra kết quả.'
          : 'Đã nhận dạng văn bản trên thiết bị. Hãy kiểm tra trước khi gửi AI.',
      );
    } catch (scanError) {
      setError(
        scanError instanceof Error
          ? scanError.message
          : 'Không thể quét toa thuốc.',
      );
    } finally {
      busy.current = false;
      setScanning(false);
    }
  }

  async function analyze() {
    if (busy.current || hasUncertainSave || hasSaved || !canEdit) return;
    if (!rawText.trim()) {
      setError('Vui lòng nhập nội dung toa thuốc trước khi phân tích.');
      return;
    }
    if (!consentGiven) {
      setError('Bạn cần đồng ý cho phép AI xử lý dữ liệu y tế.');
      return;
    }
    busy.current = true;
    setParsing(true);
    setError(null);
    setNotice(null);
    try {
      if (parseAttempt.current.text !== rawText.trim()) {
        parseAttempt.current = { text: rawText.trim(), key: createBatchId() };
      }
      const result = await parseOcrText(
        accessToken,
        { rawText: rawText.trim(), consentGiven: true },
        parseAttempt.current.key,
      );
      setParsed(result.map(createOcrDraft));
      setSaveStatuses(result.map(() => 'pending'));
      if (result.length === 0) {
        setError('Không nhận diện được thuốc từ nội dung đã nhập.');
      }
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể phân tích nội dung toa thuốc.',
      );
    } finally {
      busy.current = false;
      setParsing(false);
    }
  }

  async function saveAll() {
    if (busy.current || hasUncertainSave || !canEdit) return;
    if (!profileId || parsed.length === 0) {
      setError('Chưa có thuốc để lưu vào hồ sơ sức khỏe.');
      return;
    }
    let payloads;
    try {
      payloads = parsed.map((item, index) => {
        if (saveStatuses[index] === 'saved') return null;
        try {
          return buildOcrMedicationRequest(item);
        } catch (validationError) {
          throw new Error(
            `Thuốc ${index + 1}: ${(validationError as Error).message}`,
          );
        }
      });
    } catch (validationError) {
      setError((validationError as Error).message);
      return;
    }
    busy.current = true;
    setSaving(true);
    setError(null);
    setNotice(null);
    const statuses = [...saveStatuses];
    try {
      for (let index = 0; index < parsed.length; index += 1) {
        if (statuses[index] === 'saved') {
          continue;
        }
        statuses[index] = 'saving';
        setSaveStatuses([...statuses]);
        await createMedication(
          accessToken,
          profileId,
          payloads[index]!,
          familyId,
        );
        statuses[index] = 'saved';
        setSaveStatuses([...statuses]);
      }
      setNotice('Đã lưu các thuốc đã phân tích vào lịch thuốc.');
    } catch (requestError) {
      const failedIndex = statuses.findIndex(status => status === 'saving');
      if (failedIndex >= 0) {
        statuses[failedIndex] =
          requestError instanceof ApiError &&
          requestError.status >= 400 &&
          requestError.status < 500
            ? 'failed'
            : 'uncertain';
        setSaveStatuses([...statuses]);
      }
      setError(
        statuses.includes('uncertain')
          ? 'Chưa xác định được kết quả lưu. Hãy quay lại lịch thuốc để kiểm tra trước khi tạo lại, tránh lưu trùng.'
          : requestError instanceof ApiError
          ? requestError.message
          : 'Không thể lưu thuốc. Bạn có thể bấm lưu lại để tiếp tục.',
      );
    } finally {
      busy.current = false;
      setSaving(false);
    }
  }

  function updateMedication(index: number, patch: Partial<OcrMedicationDraft>) {
    if (
      busy.current ||
      hasUncertainSave ||
      !canEdit ||
      saveStatuses[index] === 'saved'
    )
      return;
    setParsed(current =>
      current.map((item, itemIndex) =>
        itemIndex === index
          ? { ...item, ...patch, confirmed: patch.confirmed ?? false }
          : item,
      ),
    );
  }

  return (
    <ScrollView
      contentContainerStyle={styles.content}
      keyboardShouldPersistTaps="handled"
      style={{ backgroundColor: colors.background }}
    >
      <Pressable
        accessibilityLabel="Quay lại"
        accessibilityRole="button"
        onPress={onBack}
        disabled={isBusy}
        style={({ pressed }) => [styles.backButton, pressed && styles.pressed]}
      >
        <Text style={[styles.backText, { color: colors.text }]}>‹</Text>
      </Pressable>
      <View style={styles.titleRow}>
        <View style={styles.titleBody}>
          <Text style={[styles.title, { color: colors.text }]}>
            Phân tích toa thuốc
          </Text>
          <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
            Kiểm tra lại kết quả AI trước khi lưu vào lịch thuốc
          </Text>
        </View>
        <View
          style={[styles.iconBadge, { backgroundColor: colors.primarySoft }]}
        >
          <Glyph name="medicine" color={colors.primary} size={24} />
        </View>
      </View>

      <CareContextBanner
        colors={colors}
        profileName={profileName}
        canEdit={canEdit}
      />

      <View style={[styles.card, { backgroundColor: colors.surface }]}>
        {VAIPE_SERVER_ENABLED ? (
          <ChoiceField
            colors={colors}
            label="Bộ nhận dạng"
            value={engine}
            options={[
              { value: 'mlkit', label: 'ML Kit trên thiết bị' },
              { value: 'vaipe', label: 'VAIPe trên máy chủ' },
            ]}
            disabled={isBusy || hasUncertainSave || !canEdit}
            onChange={value => {
              setEngine(value);
              setConsentGiven(false);
              changeRawText('');
            }}
          />
        ) : null}
        <Text style={[styles.sectionTitle, { color: colors.text }]}>
          Nội dung toa thuốc
        </Text>
        <Text style={[styles.helper, { color: colors.textSecondary }]}>
          Dán văn bản OCR hoặc nhập thủ công nội dung trên toa.
        </Text>
        <View style={styles.scanActions}>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Chụp ảnh toa thuốc"
            disabled={isBusy || hasUncertainSave || !canEdit}
            onPress={() => scan('camera')}
            style={({ pressed }) => [
              styles.scanButton,
              { borderColor: colors.primary },
              isScanning && styles.disabled,
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.scanButtonText, { color: colors.primary }]}>
              Chụp ảnh
            </Text>
          </Pressable>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Chọn ảnh toa thuốc từ thư viện"
            disabled={isBusy || hasUncertainSave || !canEdit}
            onPress={() => scan('gallery')}
            style={({ pressed }) => [
              styles.scanButton,
              { borderColor: colors.outline },
              isScanning && styles.disabled,
              pressed && styles.pressed,
            ]}
          >
            <Text
              style={[styles.scanButtonText, { color: colors.textSecondary }]}
            >
              Thư viện
            </Text>
          </Pressable>
        </View>
        <TextInput
          accessibilityLabel="Nội dung toa thuốc"
          multiline
          editable={!isBusy && !hasUncertainSave && canEdit}
          onChangeText={changeRawText}
          placeholder="Ví dụ: Paracetamol 500mg, uống 1 viên ngày 2 lần..."
          placeholderTextColor={colors.textMuted}
          style={[
            styles.textArea,
            {
              backgroundColor: colors.background,
              borderColor: colors.outline,
              color: colors.text,
            },
          ]}
          textAlignVertical="top"
          value={rawText}
        />
        <Text style={[styles.counter, { color: colors.textMuted }]}>
          {rawText.length}/{MAX_OCR_TEXT_LENGTH}
        </Text>
        <Pressable
          accessibilityLabel="Đồng ý cho phép AI xử lý dữ liệu y tế"
          accessibilityRole="checkbox"
          accessibilityState={{ checked: consentGiven }}
          onPress={() => setConsentGiven(current => !current)}
          disabled={isBusy || hasUncertainSave || !canEdit}
          style={({ pressed }) => [
            styles.consentRow,
            pressed && styles.pressed,
          ]}
        >
          <View
            style={[
              styles.checkbox,
              {
                borderColor: consentGiven ? colors.primary : colors.outline,
                backgroundColor: consentGiven
                  ? colors.primary
                  : colors.background,
              },
            ]}
          >
            {consentGiven ? (
              <Glyph name="check" color={colors.onPrimary} size={16} />
            ) : null}
          </View>
          <Text style={[styles.consentText, { color: colors.text }]}>
            {engine === 'vaipe'
              ? 'Tôi đồng ý gửi ảnh toa thuốc lên máy chủ VAIPe và gửi văn bản cho dịch vụ AI để trích xuất thông tin thuốc.'
              : 'Tôi đồng ý gửi văn bản toa thuốc cho dịch vụ AI để trích xuất thông tin thuốc.'}
          </Text>
        </Pressable>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Phân tích toa thuốc"
          disabled={isBusy || hasUncertainSave || hasSaved || !canEdit}
          onPress={analyze}
          style={({ pressed }) => [
            styles.primaryButton,
            { backgroundColor: colors.primary },
            isParsing && styles.disabled,
            pressed && styles.pressed,
          ]}
        >
          {isParsing ? (
            <ActivityIndicator color={colors.onPrimary} />
          ) : (
            <Text style={[styles.buttonText, { color: colors.onPrimary }]}>
              Phân tích bằng AI
            </Text>
          )}
        </Pressable>
      </View>

      {error ? (
        <Text style={[styles.feedback, { color: colors.error }]}>{error}</Text>
      ) : null}
      {notice ? (
        <Text style={[styles.feedback, { color: colors.success }]}>
          {notice}
        </Text>
      ) : null}

      {parsed.length > 0 ? (
        <View style={[styles.card, { backgroundColor: colors.surface }]}>
          <Text style={[styles.sectionTitle, { color: colors.text }]}>
            Kiểm tra kết quả
          </Text>
          <Text style={[styles.helper, { color: colors.textSecondary }]}>
            AI chỉ hỗ trợ nhập liệu. Hãy xác nhận với bác sĩ trước khi sử dụng
            thuốc.
          </Text>
          {parsed.map((item, index) => (
            <MedicationResult
              key={index}
              colors={colors}
              item={item}
              index={index}
              status={saveStatuses[index] || 'pending'}
              disabled={
                isBusy ||
                hasUncertainSave ||
                !canEdit ||
                saveStatuses[index] === 'saved'
              }
              onChange={patch => updateMedication(index, patch)}
            />
          ))}
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Lưu các thuốc đã xác nhận"
            disabled={
              isBusy ||
              hasUncertainSave ||
              !profileId ||
              !canEdit ||
              saveStatuses.every(status => status === 'saved')
            }
            onPress={saveAll}
            style={({ pressed }) => [
              styles.primaryButton,
              { backgroundColor: colors.primary },
              (isSaving || !profileId) && styles.disabled,
              pressed && styles.pressed,
            ]}
          >
            {isSaving ? (
              <ActivityIndicator color={colors.onPrimary} />
            ) : (
              <Text style={[styles.buttonText, { color: colors.onPrimary }]}>
                Lưu vào lịch thuốc
              </Text>
            )}
          </Pressable>
        </View>
      ) : null}
    </ScrollView>
  );
}

type SaveStatus = 'pending' | 'saving' | 'saved' | 'failed' | 'uncertain';

function MedicationResult({
  colors,
  item,
  index,
  status,
  disabled,
  onChange,
}: {
  colors: MediCareColors;
  item: OcrMedicationDraft;
  index: number;
  status: SaveStatus;
  disabled: boolean;
  onChange: (patch: Partial<OcrMedicationDraft>) => void;
}) {
  return (
    <View style={[styles.result, { borderColor: colors.outline }]}>
      <View style={styles.resultHeader}>
        <Text style={[styles.resultTitle, { color: colors.text }]}>
          Thuốc {index + 1}
        </Text>
        <Text
          style={[
            styles.status,
            {
              color:
                status === 'failed'
                  ? colors.error
                  : status === 'saved'
                  ? colors.success
                  : colors.textMuted,
            },
          ]}
        >
          {saveStatusLabel(status)}
        </Text>
      </View>
      <Field
        colors={colors}
        label="Tên thuốc *"
        disabled={disabled}
        value={item.medicineName}
        onChangeText={medicineName => onChange({ medicineName })}
      />
      <Field
        colors={colors}
        label="Liều dùng"
        disabled={disabled}
        value={item.dosage || ''}
        onChangeText={dosage => onChange({ dosage })}
      />
      <Field
        colors={colors}
        label="Ghi chú"
        disabled={disabled}
        value={item.notes || ''}
        onChangeText={notes => onChange({ notes })}
        multiline
      />
      <ChoiceField
        colors={colors}
        label="Tần suất"
        value={item.frequency || ''}
        options={OCR_FREQUENCIES}
        disabled={disabled}
        onChange={frequency =>
          onChange({ frequency, frequencyRequiresReview: false, timeSlots: [] })
        }
      />
      <PickerShortcut
        colors={colors}
        label="Ngày bắt đầu"
        mode="date"
        format="iso-date"
        value={item.startDate}
        disabled={disabled}
        onChange={startDate => onChange({ startDate })}
      />
      <Field
        colors={colors}
        label="Số ngày dùng"
        value={item.durationInput}
        disabled={disabled}
        numeric
        onChangeText={durationInput => onChange({ durationInput })}
      />
      <Field
        colors={colors}
        label="Liều mỗi lần"
        value={item.doseQuantityInput}
        disabled={disabled}
        numeric
        onChangeText={doseQuantityInput => onChange({ doseQuantityInput })}
      />
      <ChoiceField
        colors={colors}
        label="Đơn vị liều"
        value={item.doseUnit || ''}
        disabled={disabled}
        options={DOSE_UNITS}
        onChange={doseUnit =>
          onChange({
            doseUnit: (doseUnit || undefined) as MedicineUnit | undefined,
          })
        }
      />
      {item.frequency !== 'AS_NEEDED' ? (
        <View>
          {item.timeSlots.map((time, slotIndex) => (
            <View key={slotIndex} style={styles.timeRow}>
              <View style={styles.timePicker}>
                <PickerShortcut
                  colors={colors}
                  label={`Giờ uống ${slotIndex + 1}`}
                  mode="time"
                  format="time"
                  value={time}
                  disabled={disabled}
                  onChange={value =>
                    onChange({
                      timeSlots: item.timeSlots.map((slot, i) =>
                        i === slotIndex ? value : slot,
                      ),
                    })
                  }
                />
              </View>
              <Pressable
                accessibilityRole="button"
                accessibilityLabel={`Xóa giờ uống ${slotIndex + 1}`}
                disabled={disabled}
                style={styles.iconButton}
                onPress={() =>
                  onChange({
                    timeSlots: item.timeSlots.filter((_, i) => i !== slotIndex),
                  })
                }
              >
                <Text style={[styles.removeText, { color: colors.error }]}>
                  ×
                </Text>
              </Pressable>
            </View>
          ))}
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Thêm giờ uống"
            disabled={disabled || item.timeSlots.length >= 24}
            style={styles.addTime}
            onPress={() => onChange({ timeSlots: [...item.timeSlots, ''] })}
          >
            <Glyph name="plus" color={colors.primary} size={22} />
            <Text style={{ color: colors.primary }}>Thêm giờ uống</Text>
          </Pressable>
        </View>
      ) : null}
      {item.frequencyRequiresReview ? (
        <Text style={[styles.review, { color: colors.error }]}>
          Cần xác nhận lại tần suất: {item.frequencySource || 'chưa xác định'}.
        </Text>
      ) : null}
      <Pressable
        accessibilityRole="checkbox"
        accessibilityLabel={`Xác nhận thuốc ${index + 1}`}
        accessibilityState={{ checked: item.confirmed, disabled }}
        disabled={disabled}
        style={styles.consentRow}
        onPress={() => onChange({ confirmed: !item.confirmed })}
      >
        <View
          style={[
            styles.checkbox,
            {
              borderColor: colors.primary,
              backgroundColor: item.confirmed
                ? colors.primary
                : colors.background,
            },
          ]}
        >
          {item.confirmed ? (
            <Glyph name="check" color={colors.onPrimary} size={16} />
          ) : null}
        </View>
        <Text style={[styles.consentText, { color: colors.text }]}>
          Đã kiểm tra thông tin và lịch uống của thuốc này
        </Text>
      </Pressable>
    </View>
  );
}

function Field({
  colors,
  label,
  value,
  onChangeText,
  multiline,
  disabled,
  numeric,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  multiline?: boolean;
  disabled?: boolean;
  numeric?: boolean;
}) {
  return (
    <View style={styles.field}>
      <Text style={[styles.label, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={label}
        multiline={multiline}
        editable={!disabled}
        keyboardType={numeric ? 'decimal-pad' : 'default'}
        onChangeText={onChangeText}
        placeholderTextColor={colors.textMuted}
        style={[
          styles.input,
          {
            backgroundColor: colors.background,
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

function saveStatusLabel(status: SaveStatus) {
  return status === 'saving'
    ? 'Đang lưu'
    : status === 'saved'
    ? 'Đã lưu'
    : status === 'failed'
    ? 'Lỗi, thử lại'
    : status === 'uncertain'
    ? 'Cần kiểm tra lịch thuốc'
    : 'Chưa lưu';
}

const DOSE_UNITS = [
  { value: '', label: 'Chưa chọn' },
  { value: 'TABLET', label: 'Viên nén' },
  { value: 'CAPSULE', label: 'Viên nang' },
  { value: 'ML', label: 'ml' },
  { value: 'MG', label: 'mg' },
  { value: 'G', label: 'g' },
  { value: 'DROP', label: 'Giọt' },
  { value: 'PUFF', label: 'Nhát hít' },
  { value: 'SACHET', label: 'Gói' },
  { value: 'PIECE', label: 'Cái' },
  { value: 'VIAL', label: 'Lọ' },
  { value: 'AMPOULE', label: 'Ống' },
  { value: 'TUBE', label: 'Tuýp' },
  { value: 'SPRAY', label: 'Nhát xịt' },
  { value: 'PATCH', label: 'Miếng dán' },
  { value: 'BOTTLE', label: 'Chai' },
  { value: 'DOSE', label: 'Liều' },
  { value: 'OTHER', label: 'Khác' },
];

function ChoiceField({
  colors,
  label,
  value,
  options,
  disabled,
  onChange,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  options: { value: string; label: string }[];
  disabled: boolean;
  onChange: (value: string) => void;
}) {
  const [open, setOpen] = useState(false);
  return (
    <View>
      <Text style={[styles.label, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel={label}
        disabled={disabled}
        onPress={() => setOpen(true)}
        style={[
          styles.option,
          styles.choiceBorder,
          { borderColor: colors.outline },
        ]}
      >
        <Text style={[styles.consentText, { color: colors.text }]}>
          {options.find(option => option.value === value)?.label || 'Chưa chọn'}
        </Text>
        <Glyph name="chevronDown" color={colors.textSecondary} size={20} />
      </Pressable>
      <Modal transparent visible={open} onRequestClose={() => setOpen(false)}>
        <View style={styles.modalRoot}>
          <View style={[styles.modalBody, { backgroundColor: colors.surface }]}>
            <Text style={[styles.sectionTitle, { color: colors.text }]}>
              {label}
            </Text>
            <ScrollView>
              {options.map(option => (
                <Pressable
                  key={option.value}
                  accessibilityRole="radio"
                  accessibilityLabel={option.label}
                  accessibilityState={{ selected: option.value === value }}
                  style={styles.option}
                  onPress={() => {
                    onChange(option.value);
                    setOpen(false);
                  }}
                >
                  <Text style={[styles.consentText, { color: colors.text }]}>
                    {option.label}
                  </Text>
                  {option.value === value ? (
                    <Glyph name="check" color={colors.primary} size={20} />
                  ) : null}
                </Pressable>
              ))}
            </ScrollView>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Đóng lựa chọn"
              style={styles.option}
              onPress={() => setOpen(false)}
            >
              <Text style={{ color: colors.primary }}>Đóng</Text>
            </Pressable>
          </View>
        </View>
      </Modal>
    </View>
  );
}

function createBatchId() {
  return `rn-ocr-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

const styles = StyleSheet.create({
  removeText: { fontSize: 24 },
  choiceBorder: { borderWidth: 1, borderRadius: 8 },
  timeRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.xs },
  timePicker: { flex: 1 },
  iconButton: {
    width: 48,
    height: 48,
    justifyContent: 'center',
    alignItems: 'center',
  },
  addTime: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  modalRoot: {
    flex: 1,
    justifyContent: 'center',
    padding: spacing.lg,
    backgroundColor: 'rgba(0,0,0,0.4)',
  },
  modalBody: { maxHeight: '80%', borderRadius: 8, padding: spacing.md },
  option: {
    minHeight: 48,
    padding: spacing.sm,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.md },
  backButton: { width: 48, height: 48, justifyContent: 'center' },
  backText: { fontSize: 36, lineHeight: 40 },
  titleRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  titleBody: { flex: 1 },
  title: typography.headline,
  subtitle: { ...typography.bodySmall, marginTop: spacing.xs },
  iconBadge: {
    width: 52,
    height: 52,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  card: { borderRadius: radius.lg, padding: spacing.md, gap: spacing.sm },
  sectionTitle: typography.title,
  helper: typography.bodySmall,
  scanActions: { flexDirection: 'row', gap: spacing.sm },
  scanButton: {
    minHeight: 48,
    flex: 1,
    borderRadius: radius.pill,
    borderWidth: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
    paddingHorizontal: spacing.sm,
  },
  scanButtonText: typography.label,
  textArea: {
    minHeight: 156,
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.sm,
    fontSize: 15,
    lineHeight: 22,
  },
  counter: { ...typography.bodySmall, textAlign: 'right' },
  consentRow: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  checkbox: {
    width: 24,
    height: 24,
    borderRadius: 6,
    borderWidth: 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  consentText: { ...typography.bodySmall, flex: 1 },
  primaryButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  buttonText: typography.label,
  feedback: typography.bodySmall,
  result: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.sm,
    gap: spacing.sm,
  },
  resultHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  resultTitle: typography.label,
  status: typography.bodySmall,
  field: { gap: spacing.xs },
  label: typography.label,
  input: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.sm,
    fontSize: 15,
  },
  multiline: {
    minHeight: 76,
    paddingTop: spacing.sm,
    textAlignVertical: 'top',
  },
  review: typography.bodySmall,
  pressed: { opacity: 0.78 },
  disabled: { opacity: 0.55 },
});
