import React, {
  forwardRef,
  useImperativeHandle,
  useRef,
  useState,
} from 'react';
import {
  AccessibilityInfo,
  findNodeHandle,
  Keyboard,
  Modal,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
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
  disabled?: boolean;
  onChangeText?: (value: string) => void;
  placeholder?: string;
  keyboardType?: 'numeric';
  maxLength?: number;
};

export type PickerShortcutHandle = {
  focusForAccessibility: () => void;
};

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
      disabled = false,
      onChangeText,
      placeholder,
      keyboardType,
      maxLength,
    },
    ref,
  ) {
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
      if (Platform.OS === 'android') {
        DateTimePickerAndroid.open({
          value: selected,
          mode,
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
            ? `Đã chọn ${value}. Nhấn để thay đổi.`
            : mode === 'date'
            ? 'Mở bộ chọn ngày.'
            : 'Mở bộ chọn giờ.'
        }
        accessibilityRole="button"
        accessibilityState={{ disabled }}
        accessibilityValue={{ text: value || 'Chưa chọn' }}
        disabled={disabled}
        onPress={open}
        style={({ pressed }) => [
          onChangeText ? styles.pickerIconButton : styles.trigger,
          onChangeText
            ? { backgroundColor: colors.primarySoft }
            : {
                borderColor: colors.primary,
                backgroundColor: colors.primarySoft,
              },
          pressed && styles.pressed,
          disabled && styles.disabled,
        ]}
      >
        {onChangeText ? (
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
        {Platform.OS === 'ios' ? (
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
                <DateTimePicker
                  value={selection}
                  mode={mode}
                  display="spinner"
                  locale="vi-VN"
                  minimumDate={minimumDate}
                  maximumDate={maximumDate}
                  onValueChange={(_event, date) => setSelection(date)}
                />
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
  },
  sheetTitle: typography.section,
  actions: {
    flexDirection: 'row',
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
