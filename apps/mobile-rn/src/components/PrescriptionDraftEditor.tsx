import React from 'react';
import { Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { displayIsoDate, parseDisplayDate } from '../screens/localCalendarDate';
import { suggestMedicineName } from '../screens/medicineCatalog';
import {
  TIMES_PER_DAY_CHOICES,
  addDays,
  draftProblem,
  parseTimeSlots,
  slotsFor,
  uncertainText,
  weekdays,
  type OcrDraft,
  type UncertainField,
} from '../screens/ocrParse';
import { Glyph } from '../ui/Glyph';
import {
  cardSurface,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { CareButton } from './CareCardParts';
import { PickerShortcut } from './PickerShortcut';

/** Every field of one scanned medicine, opened to be checked or corrected. */
export function PrescriptionDraftEditor({
  colors,
  number,
  draft,
  hasFailed,
  defaultDate,
  sharedWarning,
  splitNote,
  showProblem,
  onChange,
  onRemove,
  onClose,
}: {
  colors: MediCareColors;
  number: number;
  draft: OcrDraft;
  /** The last attempt to save this medicine did not go through. */
  hasFailed: boolean;
  defaultDate: string;
  sharedWarning?: string;
  /** Why the same medicine has more than one card. */
  splitNote?: string;
  showProblem: boolean;
  onChange: (patch: Partial<OcrDraft>) => void;
  onRemove: () => void;
  /** The user has checked this medicine against the paper. */
  onClose: () => void;
}) {
  const suffix = ` (thuốc ${number})`;
  const problem = showProblem ? draftProblem(draft) : null;
  const toCheck = uncertainText(draft);
  const suggestion = suggestMedicineName(draft.medicineName);
  const unsure = (field: UncertainField) =>
    Boolean(draft.uncertainFields?.includes(field));
  const frequencyUnsure = draft.needsReview || unsure('timesPerDay');
  // Editing a field is the user checking it, so its mark goes away.
  const edit = (field: UncertainField, patch: Partial<OcrDraft>) =>
    onChange({
      ...patch,
      ...(draft.uncertainFields
        ? { uncertainFields: draft.uncertainFields.filter(f => f !== field) }
        : null),
    });

  return (
    <View
      style={[
        styles.draft,
        cardSurface(colors),
        hasFailed || problem ? { borderColor: colors.error } : null,
      ]}
    >
      <View style={styles.draftHeader}>
        <Text style={[styles.draftTitle, { color: colors.text }]}>
          Thuốc {number}
          {hasFailed ? ' · Chưa lưu được' : ''}
        </Text>
        <Pressable
          accessibilityLabel={`Bỏ thuốc ${number}`}
          accessibilityRole="button"
          hitSlop={8}
          onPress={onRemove}
          style={({ pressed }) => [
            styles.removeButton,
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.removeText, { color: colors.error }]}>Bỏ</Text>
        </Pressable>
      </View>
      {toCheck ? (
        <Text style={[styles.helper, { color: colors.warning }]}>
          {toCheck}
        </Text>
      ) : null}
      <Field
        colors={colors}
        label="Tên thuốc *"
        accessibilityLabel={`Tên thuốc${suffix}`}
        uncertain={unsure('name')}
        maxLength={200}
        value={draft.medicineName}
        onChangeText={medicineName => edit('name', { medicineName })}
      />
      {suggestion ? (
        <View style={styles.suggestion}>
          <Text style={[styles.helper, { color: colors.textSecondary }]}>
            {`Có phải ${suggestion}?`}
          </Text>
          <Pressable
            accessibilityLabel={`Đổi tên thuốc ${number} thành ${suggestion}`}
            accessibilityRole="button"
            onPress={() => edit('name', { medicineName: suggestion })}
            style={({ pressed }) => [
              styles.suggestionButton,
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.removeText, { color: colors.primary }]}>
              Dùng tên này
            </Text>
          </Pressable>
        </View>
      ) : null}
      {splitNote ? (
        <Text style={[typography.bodySmall, { color: colors.textSecondary }]}>
          {splitNote}
        </Text>
      ) : null}
      {sharedWarning ? (
        <View style={[styles.caution, { backgroundColor: colors.warningSoft }]}>
          <Glyph name="warning" color={colors.warning} size={18} />
          <Text style={[styles.cautionText, { color: colors.warning }]}>
            {`${sharedWarning} Hỏi bác sĩ hoặc dược sĩ trước khi dùng cùng lúc.`}
          </Text>
        </View>
      ) : null}
      <Field
        colors={colors}
        label="Liều mỗi lần"
        accessibilityLabel={`Liều mỗi lần${suffix}`}
        uncertain={unsure('dose')}
        maxLength={100}
        placeholder="Ví dụ: 1 viên, 5ml"
        value={draft.dosage}
        // A typed dose replaces the parsed number and unit.
        onChangeText={dosage =>
          edit('dose', { dosage, doseQuantity: undefined, doseUnit: undefined })
        }
      />
      <View
        accessible
        accessibilityLabel={`Tần suất dùng${suffix}${
          frequencyUnsure ? ', cần kiểm tra lại' : ''
        }`}
        style={styles.fieldLabelRow}
      >
        <Text style={[styles.label, { color: colors.textSecondary }]}>
          Tần suất dùng
        </Text>
        {frequencyUnsure ? <UnsureTag colors={colors} /> : null}
      </View>
      {draft.needsReview ? (
        <Text style={[styles.helper, { color: colors.warning }]}>
          Chưa đọc được số lần dùng. Hãy chọn theo đơn.
        </Text>
      ) : null}
      <View style={styles.chips}>
        {TIMES_PER_DAY_CHOICES.map(times => (
          <Chip
            key={times}
            colors={colors}
            label={`${times} lần`}
            accessibilityLabel={`Thuốc ${number}: ${times} lần mỗi ngày`}
            selected={
              !draft.asNeeded && !draft.weekly && draft.timesPerDay === times
            }
            onPress={() =>
              edit('timesPerDay', {
                timesPerDay: times,
                asNeeded: false,
                weekly: false,
                timeSlots: slotsFor(times),
                needsReview: false,
              })
            }
          />
        ))}
        <Chip
          colors={colors}
          label="Mỗi tuần"
          accessibilityLabel={`Thuốc ${number}: mỗi tuần một lần`}
          selected={!draft.asNeeded && Boolean(draft.weekly)}
          onPress={() =>
            edit('timesPerDay', {
              weekly: true,
              firstDate: undefined,
              asNeeded: false,
              timesPerDay: 1,
              timeSlots: slotsFor(1),
              needsReview: false,
            })
          }
        />
        <Chip
          colors={colors}
          label="Khi cần"
          accessibilityLabel={`Thuốc ${number}: dùng khi cần`}
          selected={draft.asNeeded}
          onPress={() =>
            edit('timesPerDay', {
              asNeeded: true,
              weekly: false,
              timesPerDay: undefined,
              timeSlots: [],
              needsReview: false,
            })
          }
        />
      </View>
      {!draft.asNeeded ? (
        <>
          <PickerShortcut
            colors={colors}
            mode="date"
            format="display-date"
            label={draft.weekly ? 'Ngày uống đầu tiên *' : 'Ngày bắt đầu'}
            value={displayIsoDate(
              draft.firstDate ?? (draft.weekly ? '' : defaultDate),
            )}
            onChange={value =>
              onChange({ firstDate: parseDisplayDate(value) ?? undefined })
            }
          />
          {draft.weekly ? (
            <Text
              accessibilityLiveRegion="polite"
              style={[styles.helper, { color: colors.textSecondary }]}
            >
              {draft.firstDate
                ? [
                    weekdays[new Date(draft.firstDate).getUTCDay()],
                    ...[0, 7, 14]
                      .filter(
                        offset =>
                          !draft.durationDays || offset < draft.durationDays,
                      )
                      .map(offset =>
                        displayIsoDate(addDays(draft.firstDate!, offset)),
                      ),
                  ].join(' · ')
                : draft.weekday != null
                ? 'Theo đơn: ' +
                  weekdays[draft.weekday] +
                  '. Chọn ngày để xác nhận.'
                : 'Chọn ngày đầu để xác nhận thứ trong tuần.'}
            </Text>
          ) : null}
        </>
      ) : null}
      {!draft.asNeeded && draft.timesPerDay ? (
        <Field
          // Remount when the count changes so the default times show again.
          key={`slots-${draft.weekly ? 'weekly' : draft.timesPerDay}`}
          colors={colors}
          label="Giờ nhắc uống"
          accessibilityLabel={`Giờ nhắc uống${suffix}`}
          defaultValue={draft.timeSlots.join(', ')}
          placeholder="08:00, 20:00"
          onChangeText={value => onChange({ timeSlots: parseTimeSlots(value) })}
        />
      ) : null}
      <Field
        colors={colors}
        label="Số ngày dùng"
        accessibilityLabel={`Số ngày dùng${suffix}`}
        uncertain={unsure('duration')}
        keyboardType="number-pad"
        maxLength={3}
        placeholder="Để trống nếu chưa rõ"
        value={draft.durationDays ? String(draft.durationDays) : ''}
        onChangeText={value => {
          const days = Number(value.replace(/\D/g, ''));
          edit('duration', { durationDays: days > 0 ? days : undefined });
        }}
      />
      <Field
        colors={colors}
        label="Ghi chú theo đơn"
        accessibilityLabel={`Ghi chú${suffix}`}
        maxLength={2000}
        multiline
        value={draft.notes}
        onChangeText={notes => onChange({ notes })}
      />
      {problem ? (
        <Text
          accessibilityRole="alert"
          style={[styles.helper, { color: colors.error }]}
        >
          {problem}
        </Text>
      ) : null}
      <CareButton
        colors={colors}
        label="Xong"
        accessibilityLabel={`Xong thuốc ${number}`}
        variant="outline"
        onPress={onClose}
      />
    </View>
  );
}

/** The "Kiểm tra lại" mark beside a value the parser only guessed. */
function UnsureTag({ colors }: { colors: MediCareColors }) {
  return (
    <View style={[styles.unsureTag, { backgroundColor: colors.warningSoft }]}>
      <Glyph name="warning" color={colors.warning} size={14} />
      <Text style={[styles.unsureText, { color: colors.warning }]}>
        Kiểm tra lại
      </Text>
    </View>
  );
}

function Field({
  colors,
  label,
  accessibilityLabel,
  multiline,
  uncertain,
  ...input
}: {
  colors: MediCareColors;
  label: string;
  accessibilityLabel: string;
  multiline?: boolean;
  /** The parser guessed this value; ask the user to check it. */
  uncertain?: boolean;
  value?: string;
  defaultValue?: string;
  placeholder?: string;
  maxLength?: number;
  keyboardType?: 'number-pad';
  onChangeText: (value: string) => void;
}) {
  return (
    <View style={styles.field}>
      <View style={styles.fieldLabelRow}>
        <Text style={[styles.label, { color: colors.textSecondary }]}>
          {label}
        </Text>
        {uncertain ? <UnsureTag colors={colors} /> : null}
      </View>
      <TextInput
        {...input}
        accessibilityLabel={
          uncertain
            ? `${accessibilityLabel}, cần kiểm tra lại`
            : accessibilityLabel
        }
        multiline={multiline}
        placeholderTextColor={colors.textMuted}
        style={[
          styles.input,
          {
            backgroundColor: colors.background,
            borderColor: uncertain ? colors.warning : colors.outline,
            color: colors.text,
          },
          uncertain && styles.unsureInput,
          multiline && styles.multiline,
        ]}
        textAlignVertical={multiline ? 'top' : 'center'}
      />
    </View>
  );
}

function Chip({
  colors,
  label,
  accessibilityLabel,
  selected,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  accessibilityLabel: string;
  selected: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityLabel={accessibilityLabel}
      accessibilityRole="radio"
      accessibilityState={{ selected, checked: selected }}
      onPress={onPress}
      style={({ pressed }) => [
        styles.chip,
        {
          borderColor: selected ? colors.primary : colors.outline,
          backgroundColor: selected ? colors.primarySoft : colors.surface,
        },
        pressed && styles.pressed,
      ]}
    >
      <Text
        style={[
          styles.chipText,
          { color: selected ? colors.primary : colors.text },
        ]}
      >
        {label}
      </Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  helper: { ...typography.bodySmall, flexShrink: 1 },
  label: typography.label,
  caution: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: spacing.sm,
    borderRadius: radius.md,
    padding: spacing.sm,
  },
  cautionText: { ...typography.bodySmall, flex: 1 },
  draft: { padding: spacing.md, gap: spacing.sm },
  draftHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
  draftTitle: { ...typography.label, flex: 1 },
  removeButton: {
    minHeight: 48,
    minWidth: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  removeText: typography.label,
  suggestion: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.xs,
  },
  suggestionButton: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  field: { gap: spacing.xs },
  fieldLabelRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.xs,
  },
  unsureTag: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xxs,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.xs,
  },
  unsureText: typography.bodySmall,
  unsureInput: { borderWidth: 2 },
  input: {
    ...typography.body,
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.sm,
  },
  multiline: { minHeight: 76, paddingTop: spacing.sm },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  chip: {
    minHeight: 48,
    minWidth: 64,
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  chipText: typography.label,
  pressed: { opacity: 0.78 },
});
