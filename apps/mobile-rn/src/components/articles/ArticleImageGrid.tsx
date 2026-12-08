import React from 'react';
import { Image, Pressable, StyleSheet, Text, View } from 'react-native';
import { articleImageSource } from '../../api/articles';
import { spacing, typography, type MediCareColors } from '../../theme/tokens';

const GAP = 2;

/**
 * Feed-style image layout: one image fills the frame, two sit side by side,
 * three are one large plus two small, four or more are a 2×2 grid whose last
 * tile shows "+N" for the images not shown.
 */
export function ArticleImageGrid({
  images,
  colors,
  title,
  onOpen,
}: {
  images: string[];
  colors: MediCareColors;
  title: string;
  onOpen: (index: number) => void;
}) {
  if (!images.length) return null;
  const shown = images.slice(0, 4);
  const hidden = images.length - shown.length;

  const tile = (index: number, style: object) => {
    const uri = articleImageSource(shown[index]);
    return (
      <Pressable
        key={`${shown[index]}-${index}`}
        accessibilityRole="imagebutton"
        accessibilityLabel={`Xem ảnh ${index + 1} trên ${images.length} của bài ${title}`}
        onPress={() => onOpen(index)}
        style={[styles.tile, style, { backgroundColor: colors.surfaceMuted }]}
      >
        {uri ? (
          <Image
            source={{ uri }}
            resizeMode="cover"
            style={StyleSheet.absoluteFill}
            accessibilityIgnoresInvertColors
          />
        ) : null}
        {index === shown.length - 1 && hidden > 0 ? (
          <View style={[styles.moreOverlay, { backgroundColor: colors.scrim }]}>
            <Text style={[styles.moreText, { color: colors.onPrimary }]}>
              +{hidden}
            </Text>
          </View>
        ) : null}
      </Pressable>
    );
  };

  if (shown.length === 1) {
    return <View style={styles.frame}>{tile(0, styles.single)}</View>;
  }
  if (shown.length === 2) {
    return (
      <View style={[styles.frame, styles.row, styles.square]}>
        {tile(0, styles.flex)}
        {tile(1, styles.flex)}
      </View>
    );
  }
  if (shown.length === 3) {
    return (
      <View style={[styles.frame, styles.row, styles.square]}>
        {tile(0, styles.flex)}
        <View style={[styles.flex, styles.column]}>
          {tile(1, styles.flex)}
          {tile(2, styles.flex)}
        </View>
      </View>
    );
  }
  return (
    <View style={[styles.frame, styles.column, styles.square]}>
      <View style={[styles.flex, styles.row]}>
        {tile(0, styles.flex)}
        {tile(1, styles.flex)}
      </View>
      <View style={[styles.flex, styles.row]}>
        {tile(2, styles.flex)}
        {tile(3, styles.flex)}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  frame: { marginTop: spacing.sm, overflow: 'hidden' },
  row: { flexDirection: 'row', gap: GAP },
  column: { flexDirection: 'column', gap: GAP },
  square: { aspectRatio: 1 },
  flex: { flex: 1 },
  single: { aspectRatio: 4 / 3 },
  tile: { overflow: 'hidden' },
  moreOverlay: {
    position: 'absolute',
    top: 0,
    right: 0,
    bottom: 0,
    left: 0,
    alignItems: 'center',
    justifyContent: 'center',
  },
  moreText: typography.headline,
});
