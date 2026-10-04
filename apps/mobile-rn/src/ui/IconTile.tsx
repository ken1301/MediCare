import React from 'react';
import { StyleSheet, View } from 'react-native';
import { Glyph } from './Glyph';
import {
  controlSize,
  domainColors,
  iconSize,
  radius,
  type CareDomain,
} from '../theme/tokens';

type GlyphName = Parameters<typeof Glyph>[0]['name'];

export function IconTile({
  domain,
  icon,
  size = 'md',
}: {
  domain: CareDomain;
  icon: GlyphName;
  size?: 'sm' | 'md' | 'lg';
}) {
  const palette = domainColors[domain];
  const isSmall = size === 'sm';
  const isLarge = size === 'lg';
  return (
    <View
      accessible={false}
      style={[
        styles.tile,
        isSmall
          ? styles.smallTile
          : isLarge
          ? styles.largeTile
          : styles.mediumTile,
        { backgroundColor: palette.surface },
      ]}
    >
      <Glyph
        name={icon}
        color={palette.primary}
        size={isSmall ? iconSize.sm : isLarge ? iconSize.lg : iconSize.md}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  tile: {
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  smallTile: {
    width: controlSize.iconTileSmall,
    height: controlSize.iconTileSmall,
  },
  mediumTile: {
    width: controlSize.iconTile,
    height: controlSize.iconTile,
  },
  largeTile: {
    width: controlSize.iconTileLarge,
    height: controlSize.iconTileLarge,
  },
});
