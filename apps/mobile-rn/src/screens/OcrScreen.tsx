import React, { useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { ApiError } from '../api/http';
import { createMedication, type MedicationFrequency } from '../api/medication';
import { parseOcrText, type ParsedMedication } from '../api/ocr';
import { scanPrescriptionText } from '../native/ocrScanner';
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
  onBack,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId?: number | null;
  onBack: () => void;
}) {
  const [rawText, setRawText] = useState('');
  const [consentGiven, setConsentGiven] = useState(false);
  const [parsed, setParsed] = useState<ParsedMedication[]>([]);
  const [isParsing, setParsing] = useState(false);
  const [isScanning, setScanning] = useState(false);
  const [isSaving, setSaving] = useState(false);
  const [saveStatuses, setSaveStatuses] = useState<SaveStatus[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function scan(source: 'camera' | 'gallery') {
    setScanning(true);
    setError(null);
    setNotice(null);
    try {
      const text = await scanPrescriptionText(source);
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
      setNotice(
        'Đã nhận dạng văn bản trên thiết bị. Hãy kiểm tra trước khi gửi AI.',
      );
    } catch (scanError) {
      setError(
        scanError instanceof Error
          ? scanError.message
          : 'Không thể quét toa thuốc.',
      );
    } finally {
      setScanning(false);
    }
  }

  async function analyze() {
    if (!rawText.trim()) {
      setError('Vui lòng nhập nội dung toa thuốc trước khi phân tích.');
      return;
    }
    if (!consentGiven) {
      setError('Bạn cần đồng ý cho phép AI xử lý dữ liệu y tế.');
      return;
    }
    setParsing(true);
    setError(null);
    setNotice(null);
    try {
      const result = await parseOcrText(
        accessToken,
        { rawText: rawText.trim(), consentGiven: true },
        createBatchId(),
      );
      setParsed(result);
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
      setParsing(false);
    }
  }

  async function saveAll() {
    if (!profileId || parsed.length === 0) {
      setError('Chưa có thuốc để lưu vào hồ sơ sức khỏe.');
      return;
    }
    const invalidIndex = parsed.findIndex(item => !item.medicineName.trim());
    if (invalidIndex >= 0) {
      setError(`Vui lòng nhập tên thuốc ở dòng ${invalidIndex + 1}.`);
      return;
    }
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
        const medication = parsed[index];
        await createMedication(accessToken, profileId, {
          medicineName: medication.medicineName.trim(),
          dosage: medication.dosage?.trim() || undefined,
          frequency: normalizeFrequency(medication.frequency),
          timesPerDay: medication.timesPerDay || undefined,
          startDate: todayIsoDate(),
          endDate: medication.durationDays
            ? addDays(todayIsoDate(), medication.durationDays)
            : undefined,
          notes: mergeNotes(medication.frequencySource, medication.notes),
        });
        statuses[index] = 'saved';
        setSaveStatuses([...statuses]);
      }
      setNotice('Đã lưu các thuốc đã phân tích vào lịch thuốc.');
    } catch (requestError) {
      const failedIndex = statuses.findIndex(status => status === 'saving');
      if (failedIndex >= 0) {
        statuses[failedIndex] = 'failed';
        setSaveStatuses([...statuses]);
      }
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể lưu thuốc. Bạn có thể bấm lưu lại để tiếp tục.',
      );
    } finally {
      setSaving(false);
    }
  }

  function updateMedication(index: number, patch: Partial<ParsedMedication>) {
    setParsed(current =>
      current.map((item, itemIndex) =>
        itemIndex === index ? { ...item, ...patch } : item,
      ),
    );
    setSaveStatuses(current =>
      current.map((status, itemIndex) =>
        itemIndex === index && status === 'saved' ? 'pending' : status,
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

      <View style={[styles.card, { backgroundColor: colors.surface }]}>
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
            disabled={isScanning}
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
            disabled={isScanning}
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
          onChangeText={value =>
            setRawText(value.slice(0, MAX_OCR_TEXT_LENGTH))
          }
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
            Tôi đồng ý cho phép AI xử lý dữ liệu y tế để gợi ý thuốc.
          </Text>
        </Pressable>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Phân tích toa thuốc"
          disabled={isParsing}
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
              key={`${index}-${item.medicineName}`}
              colors={colors}
              item={item}
              index={index}
              status={saveStatuses[index] || 'pending'}
              onChange={patch => updateMedication(index, patch)}
            />
          ))}
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Lưu các thuốc đã xác nhận"
            disabled={isSaving || !profileId}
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

type SaveStatus = 'pending' | 'saving' | 'saved' | 'failed';

function MedicationResult({
  colors,
  item,
  index,
  status,
  onChange,
}: {
  colors: MediCareColors;
  item: ParsedMedication;
  index: number;
  status: SaveStatus;
  onChange: (patch: Partial<ParsedMedication>) => void;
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
        value={item.medicineName}
        onChangeText={medicineName => onChange({ medicineName })}
      />
      <Field
        colors={colors}
        label="Liều dùng"
        value={item.dosage || ''}
        onChangeText={dosage => onChange({ dosage })}
      />
      <Field
        colors={colors}
        label="Ghi chú"
        value={item.notes || ''}
        onChangeText={notes => onChange({ notes })}
        multiline
      />
      {item.frequencyRequiresReview ? (
        <Text style={[styles.review, { color: colors.error }]}>
          Cần xác nhận lại tần suất: {item.frequencySource || 'chưa xác định'}.
        </Text>
      ) : null}
    </View>
  );
}

function Field({
  colors,
  label,
  value,
  onChangeText,
  multiline,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  multiline?: boolean;
}) {
  return (
    <View style={styles.field}>
      <Text style={[styles.label, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={label}
        multiline={multiline}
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

function normalizeFrequency(value?: string): MedicationFrequency {
  switch (value) {
    case 'ONCE_DAILY':
    case 'TWICE_DAILY':
    case 'THREE_TIMES_DAILY':
    case 'WEEKLY':
    case 'DAILY':
    case 'EVERY_OTHER_DAY':
    case 'SPECIFIC_DAYS':
    case 'AS_NEEDED':
    case 'CUSTOM':
      return value;
    default:
      return 'CUSTOM';
  }
}

function mergeNotes(frequencySource?: string, notes?: string) {
  return (
    [
      frequencySource ? `Tần suất OCR: ${frequencySource}` : null,
      notes?.trim() || null,
    ]
      .filter(Boolean)
      .join('\n') || undefined
  );
}

function saveStatusLabel(status: SaveStatus) {
  return status === 'saving'
    ? 'Đang lưu'
    : status === 'saved'
    ? 'Đã lưu'
    : status === 'failed'
    ? 'Lỗi, thử lại'
    : 'Chưa lưu';
}

function createBatchId() {
  return `rn-ocr-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

function todayIsoDate() {
  return new Date().toISOString().slice(0, 10);
}

function addDays(start: string, days: number) {
  const date = new Date(`${start}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

const styles = StyleSheet.create({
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
