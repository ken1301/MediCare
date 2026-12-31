import React, { useRef, useState } from 'react';
import {
  Image,
  Modal,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

const DOUBLE_TAP_MS = 300;

/**
 * The photo the text was read from, so the user can compare each card with
 * the paper. If the file is gone (cache cleared, permission lost after a
 * restart) the component hides itself: the cards still work without it.
 */
export function OcrSourceImage({
  colors,
  uri,
}: {
  colors: MediCareColors;
  uri: string;
}) {
  const [broken, setBroken] = useState(false);
  const [open, setOpen] = useState(false);
  const [zoom, setZoom] = useState<1 | 2>(1);
  const lastTap = useRef(0);
  const window = useWindowDimensions();

  if (broken) return null;

  function close() {
    setOpen(false);
    setZoom(1);
    lastTap.current = 0;
  }

  function tapFull() {
    const now = Date.now();
    if (now - lastTap.current < DOUBLE_TAP_MS) {
      setZoom(current => (current === 1 ? 2 : 1));
      lastTap.current = 0;
    } else {
      lastTap.current = now;
    }
  }

  const fullWidth = window.width * zoom;
  const fullHeight = window.height * 0.8 * zoom;

  return (
    <View>
      <Pressable
        accessibilityRole="imagebutton"
        accessibilityLabel="Ảnh toa gốc, chạm để phóng to"
        onPress={() => setOpen(true)}
        style={({ pressed }) => [styles.thumbButton, pressed && styles.pressed]}
      >
        <Image
          source={{ uri }}
          resizeMode="cover"
          style={[styles.thumb, { borderColor: colors.outline }]}
          onError={() => setBroken(true)}
        />
        <Text style={[styles.closeText, { color: colors.primary }]}>
          Xem ảnh
        </Text>
      </Pressable>
      <Modal visible={open} animationType="fade" onRequestClose={close}>
        <SafeAreaView
          style={[styles.viewer, { backgroundColor: colors.background }]}
        >
          <View style={styles.viewerBar}>
            <Text style={[styles.hint, { color: colors.textSecondary }]}>
              Chạm đôi để phóng to hoặc thu nhỏ.
            </Text>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Đóng ảnh toa"
              onPress={close}
              style={({ pressed }) => [
                styles.closeButton,
                { borderColor: colors.primary },
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.closeText, { color: colors.primary }]}>
                Đóng
              </Text>
            </Pressable>
          </View>
          <ScrollView horizontal contentContainerStyle={styles.center}>
            <ScrollView contentContainerStyle={styles.center}>
              <Pressable
                accessibilityRole="image"
                accessibilityLabel="Ảnh toa phóng to, chạm đôi để đổi cỡ"
                onPress={tapFull}
              >
                <Image
                  testID="ocr-source-full"
                  source={{ uri }}
                  resizeMode="contain"
                  style={{ width: fullWidth, height: fullHeight }}
                  onError={() => {
                    close();
                    setBroken(true);
                  }}
                />
              </Pressable>
            </ScrollView>
          </ScrollView>
        </SafeAreaView>
      </Modal>
    </View>
  );
}

const styles = StyleSheet.create({
  thumbButton: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
  },
  thumb: { width: 40, height: 40, borderWidth: 1, borderRadius: radius.sm },
  viewer: { flex: 1 },
  viewerBar: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
    padding: spacing.md,
  },
  hint: { ...typography.bodySmall, flex: 1 },
  closeButton: {
    minHeight: 48,
    minWidth: 48,
    borderWidth: 1,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  closeText: typography.label,
  center: { flexGrow: 1, alignItems: 'center', justifyContent: 'center' },
  pressed: { opacity: 0.78 },
});
