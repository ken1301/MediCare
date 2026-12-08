import React from 'react';
import { Modal, Pressable, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export type ActionSheetItem = {
  label: string;
  onPress: () => void;
  destructive?: boolean;
};

/**
 * Bottom list of actions for a post or comment. Android's Alert shows at most
 * three buttons, so menus with more choices use this sheet instead.
 */
export function ActionSheet({
  colors,
  title,
  items,
  onClose,
}: {
  colors: MediCareColors;
  title: string;
  items: ActionSheetItem[];
  onClose: () => void;
}) {
  return (
    <Modal visible transparent animationType="slide" onRequestClose={onClose}>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Đóng tùy chọn"
        onPress={onClose}
        style={[styles.backdrop, { backgroundColor: colors.scrim }]}
      />
      <SafeAreaView
        edges={['bottom']}
        style={[styles.sheet, { backgroundColor: colors.surface }]}
      >
        <View accessibilityViewIsModal style={styles.body}>
          <Text
            accessibilityRole="header"
            numberOfLines={2}
            style={[styles.title, { color: colors.textSecondary }]}
          >
            {title}
          </Text>
          {items.map(item => (
            <Pressable
              key={item.label}
              accessibilityRole="button"
              accessibilityLabel={item.label}
              onPress={() => {
                onClose();
                item.onPress();
              }}
              style={({ pressed }) => [
                styles.item,
                { borderTopColor: colors.divider },
                pressed && { backgroundColor: colors.surfaceLow },
              ]}
            >
              <Text
                style={[
                  styles.itemText,
                  { color: item.destructive ? colors.error : colors.text },
                ]}
              >
                {item.label}
              </Text>
            </Pressable>
          ))}
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Hủy"
            onPress={onClose}
            style={[styles.item, { borderTopColor: colors.divider }]}
          >
            <Text style={[styles.itemText, { color: colors.primary }]}>Hủy</Text>
          </Pressable>
        </View>
      </SafeAreaView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: { flex: 1 },
  sheet: {
    borderTopLeftRadius: radius.sheet,
    borderTopRightRadius: radius.sheet,
  },
  body: { paddingHorizontal: spacing.lg, paddingTop: spacing.md },
  title: { ...typography.bodySmall, paddingBottom: spacing.sm },
  item: {
    minHeight: 52,
    justifyContent: 'center',
    borderTopWidth: StyleSheet.hairlineWidth,
  },
  itemText: typography.body,
});
