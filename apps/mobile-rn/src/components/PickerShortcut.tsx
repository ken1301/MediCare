import React, { useState } from 'react';
import {
  Keyboard,
  Modal,
  Platform,
  Pressable,
  StyleSheet,
  Text,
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
};

/** Keeps typed input available while making the platform picker the primary path. */
export function PickerShortcut({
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
}: Props) {
  const [isOpen, setOpen] = useState(false);
  const [selection, setSelection] = useState(() => fallbackDate || new Date());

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

  return (
    <>
      <Pressable
        accessibilityLabel={label}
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
          styles.trigger,
          { borderColor: colors.primary, backgroundColor: colors.primarySoft },
          pressed && styles.pressed,
          disabled && styles.disabled,
        ]}
      >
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
      </Pressable>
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
                    style={[styles.actionText, { color: colors.textSecondary }]}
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
  triggerContent: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  triggerText: { ...typography.label, flexShrink: 1 },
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
