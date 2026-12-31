import React, {
  forwardRef,
  useImperativeHandle,
  useRef,
  useState,
} from 'react';
import {
  AccessibilityInfo,
  findNodeHandle,
  FlatList,
  Keyboard,
  Modal,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
} from 'react-native';
import DateTimePicker, {
  DateTimePickerAndroid,
} from '@react-native-community/datetimepicker';
import { Glyph } from '../ui/Glyph';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import {
  clampPickerDate,
  formatPickerValue,
  parsePickerValue,
  type PickerValueFormat,
} from './pickerValue';

type Props = {
  colors: MediCareColors;
  label: string;
  mode: 'date' | 'time';
  format: PickerValueFormat;
  value: string;
  onChange: (value: string) => void;
  minimumDate?: Date;
  maximumDate?: Date;
  fallbackDate?: Date;
  androidDisplay?: 'default' | 'calendar' | 'spinner';
  disabled?: boolean;
  onChangeText?: (value: string) => void;
  placeholder?: string;
  keyboardType?: 'numeric';
  maxLength?: number;
  /** Shows the trigger as a small chip with this text among other chips. */
  chip?: { text: string; selected: boolean };
};

export type PickerShortcutHandle = {
  focusForAccessibility: () => void;
};

export function needsCompactDatePicker(width: number, fontScale: number) {
  return (width > 0 && width <= 350) || fontScale >= 1.5;
}

/** Keeps typed input available while making the platform picker the primary path. */
export const PickerShortcut = forwardRef<PickerShortcutHandle, Props>(
  function PickerShortcutComponent(
    {
      colors,
      label,
      mode,
      format,
      value,
      onChange,
      minimumDate,
      maximumDate,
      fallbackDate,
      androidDisplay,
      disabled = false,
      onChangeText,
      placeholder,
      keyboardType,
      maxLength,
      chip,
    },
    ref,
  ) {
    const { width, fontScale } = useWindowDimensions();
    // Some Android 16 dialogs ignore the spinner display and overlap their
    // month header at large font sizes.
    const useCompactDate =
      Platform.OS === 'android' &&
      mode === 'date' &&
      androidDisplay === undefined &&
      needsCompactDatePicker(width, fontScale);
    const [isOpen, setOpen] = useState(false);
    const [selection, setSelection] = useState(
      () => fallbackDate || new Date(),
    );
    const pickerButtonRef = useRef<React.ElementRef<typeof Pressable> | null>(
      null,
    );

    useImperativeHandle(
      ref,
      () => ({
        focusForAccessibility: () => {
          const node = findNodeHandle(pickerButtonRef.current);
          if (node != null) AccessibilityInfo.setAccessibilityFocus(node);
        },
      }),
      [],
    );

    function open() {
      Keyboard.dismiss();
      const selected = clampPickerDate(
        parsePickerValue(value, format, fallbackDate || new Date()),
        mode === 'date' ? minimumDate : undefined,
        mode === 'date' ? maximumDate : undefined,
      );
      if (Platform.OS === 'android' && !useCompactDate) {
        DateTimePickerAndroid.open({
          value: selected,
          mode,
          display: androidDisplay,
          is24Hour: true,
          minimumDate,
          maximumDate,
          onValueChange: (_event, date) =>
            onChange(formatPickerValue(date, format)),
        });
        return;
      }
      setSelection(selected);
      setOpen(true);
    }

    const pickerButton = (
      <Pressable
        ref={pickerButtonRef}
        accessibilityLabel={
          onChangeText ? `Chọn ${label.replace(/\s*\*$/, '')}` : label
        }
        accessibilityHint={
          value
            ? `Đã chọn ${chip?.text ?? value}. Nhấn để thay đổi.`
            : mode === 'date'
            ? 'Mở bộ chọn ngày.'
            : 'Mở bộ chọn giờ.'
        }
        accessibilityRole="button"
        accessibilityState={{ disabled, selected: chip?.selected }}
        accessibilityValue={{ text: chip?.text ?? (value || 'Chưa chọn') }}
        disabled={disabled}
        onPress={open}
        style={({ pressed }) => [
          chip
            ? styles.chip
            : onChangeText
            ? styles.pickerIconButton
            : styles.trigger,
          chip
            ? {
                borderColor: chip.selected ? colors.primary : colors.outline,
                backgroundColor: chip.selected
                  ? colors.primarySoft
                  : colors.surface,
              }
            : onChangeText
            ? { backgroundColor: colors.primarySoft }
            : {
                borderColor: colors.primary,
                backgroundColor: colors.primarySoft,
              },
          pressed && styles.pressed,
          disabled && styles.disabled,
        ]}
      >
        {chip ? (
          <Text
            style={[
              styles.chipText,
              { color: chip.selected ? colors.primary : colors.text },
            ]}
          >
            {chip.text}
          </Text>
        ) : onChangeText ? (
          <Glyph
            name={mode === 'date' ? 'calendar' : 'clock'}
            color={colors.primary}
            size={20}
          />
        ) : (
          <View style={styles.triggerContent}>
            <Glyph
              name={mode === 'date' ? 'calendar' : 'clock'}
              color={colors.primary}
              size={20}
            />
            <Text style={[styles.triggerText, { color: colors.primary }]}>
              {label}
              {value ? ` · ${value}` : ''}
            </Text>
          </View>
        )}
      </Pressable>
    );

    return (
      <>
        {onChangeText ? (
          <View style={styles.field}>
            <Text style={[styles.fieldLabel, { color: colors.textSecondary }]}>
              {label}
            </Text>
            <View
              style={[
                styles.inputRow,
                {
                  borderColor: colors.outline,
                  backgroundColor: colors.background,
                },
                disabled && styles.disabled,
              ]}
            >
              <TextInput
                accessibilityLabel={label}
                accessibilityState={{ disabled }}
                editable={!disabled}
                keyboardType={keyboardType}
                maxLength={maxLength}
                onChangeText={onChangeText}
                placeholder={placeholder}
                placeholderTextColor={colors.textMuted}
                style={[styles.manualInput, { color: colors.text }]}
                value={value}
              />
              {pickerButton}
            </View>
          </View>
        ) : (
          pickerButton
        )}
        {Platform.OS === 'ios' || useCompactDate ? (
          <Modal
            animationType="slide"
            transparent
            visible={isOpen}
            onRequestClose={() => setOpen(false)}
          >
            <View style={styles.modalRoot}>
              <Pressable
                accessibilityLabel="Đóng bộ chọn"
                accessibilityRole="button"
                onPress={() => setOpen(false)}
                style={styles.backdrop}
              />
              <View style={[styles.sheet, { backgroundColor: colors.surface }]}>
                <Text style={[styles.sheetTitle, { color: colors.text }]}>
                  {label}
                </Text>
                {useCompactDate ? (
                  isOpen ? (
                    <CompactDateOptions
                      colors={colors}
                      value={selection}
                      minimumDate={minimumDate}
                      maximumDate={maximumDate}
                      onChange={setSelection}
                    />
                  ) : null
                ) : (
                  <DateTimePicker
                    value={selection}
                    mode={mode}
                    display="spinner"
                    locale="vi-VN"
                    minimumDate={minimumDate}
                    maximumDate={maximumDate}
                    onValueChange={(_event, date) => setSelection(date)}
                  />
                )}
                <View style={styles.actions}>
                  <Pressable
                    accessibilityLabel="Hủy chọn"
                    accessibilityRole="button"
                    onPress={() => setOpen(false)}
                    style={styles.action}
                  >
                    <Text
                      style={[
                        styles.actionText,
                        { color: colors.textSecondary },
                      ]}
                    >
                      Hủy
                    </Text>
                  </Pressable>
                  <Pressable
                    accessibilityLabel="Áp dụng lựa chọn"
                    accessibilityRole="button"
                    onPress={() => {
                      onChange(formatPickerValue(selection, format));
                      setOpen(false);
                    }}
                    style={[styles.action, { backgroundColor: colors.primary }]}
                  >
                    <Text
                      style={[styles.actionText, { color: colors.onPrimary }]}
                    >
                      Xong
                    </Text>
                  </Pressable>
                </View>
              </View>
            </View>
          </Modal>
        ) : null}
      </>
    );
  },
);
PickerShortcut.displayName = 'PickerShortcut';

const dateParts = [
  ['day', 'Ngày'],
  ['month', 'Tháng'],
  ['year', 'Năm'],
] as const;

function CompactDateOptions({
  colors,
  value,
  minimumDate,
  maximumDate,
  onChange,
}: {
  colors: MediCareColors;
  value: Date;
  minimumDate?: Date;
  maximumDate?: Date;
  onChange: (date: Date) => void;
}) {
  const [part, setPart] = useState<(typeof dateParts)[number][0]>('day');
  const { fontScale } = useWindowDimensions();
  const rowHeight = Math.max(
    48,
    Math.ceil(typography.label.lineHeight * fontScale) + 8,
  );
  const year = value.getFullYear();
  const month = value.getMonth() + 1;
  const day = value.getDate();
  const current = { year, month, day };
  const firstYear = minimumDate?.getFullYear() ?? Math.min(1900, year);
  const lastYear = maximumDate?.getFullYear() ?? Math.max(2100, year);
  const minYear = minimumDate?.getFullYear() === year;
  const maxYear = maximumDate?.getFullYear() === year;
  const minMonth = minYear && minimumDate?.getMonth() === month - 1;
  const maxMonth = maxYear && maximumDate?.getMonth() === month - 1;
  const first = {
    year: firstYear,
    month: minYear && minimumDate ? minimumDate.getMonth() + 1 : 1,
    day: minMonth && minimumDate ? minimumDate.getDate() : 1,
  }[part];
  const last = {
    year: lastYear,
    month: maxYear && maximumDate ? maximumDate.getMonth() + 1 : 12,
    day:
      maxMonth && maximumDate
        ? maximumDate.getDate()
        : new Date(year, month, 0).getDate(),
  }[part];
  const options = Array.from(
    { length: last - first + 1 },
    (_, index) => first + index,
  );
  const activeLabel = dateParts.find(([key]) => key === part)?.[1];

  function select(option: number) {
    const next = { ...current, [part]: option };
    const daysInMonth = new Date(next.year, next.month, 0).getDate();
    onChange(
      clampPickerDate(
        new Date(next.year, next.month - 1, Math.min(next.day, daysInMonth)),
        minimumDate,
        maximumDate,
      ),
    );
  }

  return (
    <>
      <View style={styles.dateParts}>
        {dateParts.map(([key, name]) => (
          <Pressable
            key={key}
            accessibilityLabel={`Đổi ${name.toLowerCase()}`}
            accessibilityRole="tab"
            accessibilityState={{ selected: part === key }}
            accessibilityValue={{ text: String(current[key]) }}
            onPress={() => setPart(key)}
            style={[
              styles.datePart,
              {
                backgroundColor:
                  part === key ? colors.primarySoft : colors.surfaceLow,
              },
            ]}
          >
            <Text style={[styles.actionText, { color: colors.text }]}>
              {name} {current[key]}
            </Text>
          </Pressable>
        ))}
      </View>
      <FlatList
        key={part}
        data={options}
        keyExtractor={String}
        initialScrollIndex={current[part] - first}
        getItemLayout={(_, index) => ({
          length: rowHeight,
          offset: rowHeight * index,
          index,
        })}
        style={[styles.dateList, { maxHeight: rowHeight * 4 }]}
        renderItem={({ item }) => {
          const selected = current[part] === item;
          return (
            <Pressable
              accessibilityLabel={`${activeLabel} ${item}`}
              accessibilityRole="radio"
              accessibilityState={{ selected }}
              onPress={() => select(item)}
              style={[
                styles.dateOption,
                { height: rowHeight },
                selected && { backgroundColor: colors.primarySoft },
              ]}
            >
              <Text style={[styles.actionText, { color: colors.text }]}>
                {item}
              </Text>
              {selected ? (
                <Glyph name="check" color={colors.primary} size={20} />
              ) : null}
            </Pressable>
          );
        }}
      />
    </>
  );
}

const styles = StyleSheet.create({
  trigger: {
    alignSelf: 'stretch',
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    justifyContent: 'center',
    marginTop: spacing.xs,
    marginBottom: spacing.sm,
  },
  chip: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
    borderRadius: radius.pill,
    borderWidth: 1,
  },
  chipText: typography.bodySmall,
  triggerContent: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  triggerText: { ...typography.label, flexShrink: 1 },
  field: { gap: spacing.xs },
  fieldLabel: typography.label,
  inputRow: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.md,
    flexDirection: 'row',
    alignItems: 'center',
    overflow: 'hidden',
  },
  manualInput: {
    flex: 1,
    minWidth: 0,
    minHeight: 48,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    fontSize: 16,
  },
  pickerIconButton: {
    width: 48,
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  pressed: { opacity: 0.75 },
  disabled: { opacity: 0.5 },
  modalRoot: { flex: 1, justifyContent: 'flex-end' },
  backdrop: { ...StyleSheet.absoluteFill, backgroundColor: 'rgba(0,0,0,0.4)' },
  sheet: {
    borderTopLeftRadius: radius.lg,
    borderTopRightRadius: radius.lg,
    padding: spacing.lg,
    maxHeight: '95%',
  },
  sheetTitle: typography.section,
  dateParts: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    marginVertical: spacing.sm,
  },
  datePart: {
    flexGrow: 1,
    minHeight: 48,
    justifyContent: 'center',
    alignItems: 'center',
    padding: spacing.xs,
    borderRadius: radius.sm,
  },
  dateList: { marginBottom: spacing.sm, flexGrow: 0, flexShrink: 1 },
  dateOption: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: spacing.sm,
    borderRadius: radius.sm,
  },
  actions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'flex-end',
    gap: spacing.sm,
  },
  action: {
    minHeight: 48,
    minWidth: 80,
    paddingHorizontal: spacing.md,
    justifyContent: 'center',
    alignItems: 'center',
    borderRadius: radius.md,
  },
  actionText: typography.label,
});
