import React, { useEffect, useRef, useState } from 'react';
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
import { articleImageSource } from '../../api/articles';
import { radius, spacing, typography, uiColors } from '../../theme/tokens';

/** Full-screen viewer for an article's images; swipe sideways to move between them. */
export function ImageViewerModal({
  images,
  startIndex,
  onClose,
}: {
  images: string[];
  startIndex: number;
  onClose: () => void;
}) {
  const { width } = useWindowDimensions();
  const [index, setIndex] = useState(startIndex);
  const scroller = useRef<React.ElementRef<typeof ScrollView>>(null);

  useEffect(() => {
    const timer = setTimeout(
      () => scroller.current?.scrollTo({ x: startIndex * width, animated: false }),
      0,
    );
    return () => clearTimeout(timer);
  }, [startIndex, width]);

  return (
    <Modal visible transparent animationType="fade" onRequestClose={onClose}>
      <SafeAreaView style={styles.backdrop}>
        <View style={styles.topBar}>
          <Text
            accessibilityLiveRegion="polite"
            style={styles.counter}
          >{`${index + 1} / ${images.length}`}</Text>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Đóng xem ảnh"
            onPress={onClose}
            style={styles.close}
          >
            <Text style={styles.closeText}>✕</Text>
          </Pressable>
        </View>
        <ScrollView
          ref={scroller}
          horizontal
          pagingEnabled
          showsHorizontalScrollIndicator={false}
          onMomentumScrollEnd={event =>
            setIndex(
              Math.round(event.nativeEvent.contentOffset.x / Math.max(width, 1)),
            )
          }
        >
          {images.map((url, position) => {
            const uri = articleImageSource(url);
            return (
              <View key={`${url}-${position}`} style={[styles.page, { width }]}>
                {uri ? (
                  <Image
                    source={{ uri }}
                    resizeMode="contain"
                    style={styles.image}
                    accessibilityLabel={`Ảnh ${position + 1} trên ${images.length}`}
                    accessibilityIgnoresInvertColors
                  />
                ) : null}
              </View>
            );
          })}
        </ScrollView>
      </SafeAreaView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: { flex: 1, backgroundColor: uiColors.shadowStrong },
  topBar: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: spacing.md,
    minHeight: 56,
  },
  counter: { ...typography.label, color: uiColors.onPrimary },
  close: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: uiColors.heroOverlay,
  },
  closeText: { ...typography.title, color: uiColors.onPrimary },
  page: { flex: 1, justifyContent: 'center' },
  image: { width: '100%', height: '100%' },
});
