import { Platform, type ColorSchemeName } from 'react-native';

export const spacing = {
  xxs: 4,
  xs: 8,
  sm: 12,
  md: 16,
  lg: 20,
  xl: 24,
  xxl: 32,
  xxxl: 40,
  xxxxl: 48,
} as const;

/** Calm, consistent corners: controls 10–14, cards 16, sheets 24. */
export const radius = {
  sm: 10,
  md: 14,
  lg: 20,
  card: 16,
  sheet: 24,
  pill: 999,
} as const;

export const iconSize = { sm: 18, md: 24, lg: 32 } as const;
export const controlSize = {
  touch: 48,
  iconTileSmall: 40,
  iconTile: 48,
  iconTileLarge: 64,
  button: 52,
} as const;
export const motion = { fast: 140, normal: 200, slow: 280 } as const;

/**
 * Be Vietnam Pro ships one file per weight. Android resolves a custom font by
 * file name, so each weight is its own family; pair it with the matching
 * fontWeight so iOS and Android pick the same face without synthetic bolding.
 */
const beVietnam = {
  regular: 'BeVietnamPro-Regular',
  medium: 'BeVietnamPro-Medium',
  semibold: 'BeVietnamPro-SemiBold',
  bold: 'BeVietnamPro-Bold',
} as const;

export const fonts = {
  regular:
    Platform.select({ default: beVietnam.regular }) ?? beVietnam.regular,
  medium: Platform.select({ default: beVietnam.medium }) ?? beVietnam.medium,
  semibold:
    Platform.select({ default: beVietnam.semibold }) ?? beVietnam.semibold,
  bold: Platform.select({ default: beVietnam.bold }) ?? beVietnam.bold,
} as const;

/** A domain keeps the same visual identity across dashboard, detail and status UI. */
export const domainColors = {
  brand: { primary: '#00629D', surface: '#E3F0FA' },
  medication: { primary: '#B3403D', surface: '#FDECEC' },
  appointment: { primary: '#7A5200', surface: '#FFF2D6' },
  vaccination: { primary: '#5E46A0', surface: '#EFEAFB' },
  growth: { primary: '#24764B', surface: '#E6F4EC' },
  communication: { primary: '#00629D', surface: '#E3F0FA' },
  community: { primary: '#4B4590', surface: '#EEEDFA' },
  ai: { primary: '#5E46A0', surface: '#EFEAFB' },
  warning: { primary: '#7A5200', surface: '#FFF2D6' },
  danger: { primary: '#B3261E', surface: '#FDECEC' },
} as const;

export type CareDomain = keyof typeof domainColors;

const light = {
  primary: domainColors.brand.primary,
  primaryStrong: '#004A77',
  primarySoft: domainColors.brand.surface,
  background: '#F4F7FA',
  surface: '#FFFFFF',
  surfaceLow: '#EEF2F6',
  surfaceMuted: '#E8EEF3',
  text: '#0F1B26',
  textSecondary: '#4A5866',
  textMuted: '#56636F',
  /** Input and control borders: visible against white (≥3:1 is not required for decoration). */
  outline: '#C9D3DC',
  /** Hairline around cards and list groups. */
  border: '#E1E8EF',
  divider: '#EEF2F6',
  statusBlue: '#0B70DA',
  statusBlueDark: '#0058BF',
  onPrimary: '#FFFFFF',
  success: domainColors.growth.primary,
  successSoft: domainColors.growth.surface,
  warning: domainColors.warning.primary,
  warningSoft: domainColors.warning.surface,
  error: domainColors.danger.primary,
  errorSoft: domainColors.danger.surface,
  scrim: 'rgba(15,27,38,0.45)',
} as const;

const dark = {
  ...light,
  background: '#101418',
  surface: '#1B2025',
  surfaceLow: '#252B31',
  surfaceMuted: '#303840',
  text: '#EEF1F5',
  textSecondary: '#C5CCD4',
  textMuted: '#AAB7C5',
  outline: '#596572',
  border: '#303840',
  divider: '#252B31',
  primarySoft: '#234B6B',
  onPrimary: '#FFFFFF',
} as const;

export type MediCareColors = {
  [Key in keyof typeof light]: string;
};

/** Static visual tokens used by StyleSheet definitions that cannot receive a theme prop. */
export const uiColors = {
  shadow: '#001D34',
  shadowStrong: '#000000',
  divider: '#EEF2F6',
  inputBackground: '#FFFFFF',
  googleBlue: '#4285F4',
  onboardingTop: '#F1F8FF',
  onboardingBottom: '#F8FAFF',
  homeStatusText: '#D7EAFF',
  homeStatusBorder: 'rgba(255,255,255,0.38)',
  heroOverlay: 'rgba(255,255,255,0.16)',
  heroOverlayBorder: 'rgba(255,255,255,0.24)',
  onPrimary: '#FFFFFF',
} as const;

export function getColors(scheme: ColorSchemeName): MediCareColors {
  return scheme === 'dark' ? dark : light;
}

/** Sentence-case type scale. Body 16, labels 14, never below 12. */
export const typography = {
  display: {
    fontFamily: fonts.bold,
    fontSize: 28,
    lineHeight: 36,
    fontWeight: '700' as const,
    letterSpacing: -0.4,
  },
  headline: {
    fontFamily: fonts.bold,
    fontSize: 22,
    lineHeight: 30,
    fontWeight: '700' as const,
    letterSpacing: -0.3,
  },
  title: {
    fontFamily: fonts.semibold,
    fontSize: 18,
    lineHeight: 26,
    fontWeight: '600' as const,
  },
  section: {
    fontFamily: fonts.semibold,
    fontSize: 16,
    lineHeight: 24,
    fontWeight: '600' as const,
  },
  body: {
    fontFamily: fonts.regular,
    fontSize: 16,
    lineHeight: 24,
    fontWeight: '400' as const,
  },
  bodySmall: {
    fontFamily: fonts.regular,
    fontSize: 14,
    lineHeight: 21,
    fontWeight: '400' as const,
  },
  label: {
    fontFamily: fonts.semibold,
    fontSize: 14,
    lineHeight: 20,
    fontWeight: '600' as const,
  },
  overline: {
    fontFamily: fonts.semibold,
    fontSize: 12,
    lineHeight: 16,
    fontWeight: '600' as const,
    letterSpacing: 0,
  },
} as const;

/** Card surface shared by every list group and panel. */
export function cardSurface(colors: MediCareColors) {
  return {
    backgroundColor: colors.surface,
    borderColor: colors.border,
    borderWidth: 1,
    borderRadius: radius.card,
  } as const;
}
