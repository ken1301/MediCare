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

export const radius = {
  sm: 12,
  md: 20,
  lg: 28,
  card: 24,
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
const fontFamilies = {
  heading:
    Platform.select({
      android: 'manrope_regular',
      ios: 'Manrope',
      default: 'manrope_regular',
    }) ?? 'sans-serif',
  body:
    Platform.select({
      android: 'inter_regular',
      ios: 'Inter',
      default: 'inter_regular',
    }) ?? 'sans-serif',
} as const;

/** A domain keeps the same visual identity across dashboard, detail and status UI. */
export const domainColors = {
  brand: { primary: '#00629D', surface: '#CFE5FF' },
  medication: { primary: '#B64A47', surface: '#FFF0ED' },
  appointment: { primary: '#94600A', surface: '#FFF3DA' },
  vaccination: { primary: '#6E55A3', surface: '#F2EEFB' },
  growth: { primary: '#24764B', surface: '#E9F5EC' },
  communication: { primary: '#116896', surface: '#EAF4FA' },
  community: { primary: '#514B97', surface: '#EFEEFA' },
  ai: { primary: '#6E55A3', surface: '#F2EEFB' },
  warning: { primary: '#94600A', surface: '#FFF3DA' },
  danger: { primary: '#BA1A1A', surface: '#FCEDEA' },
} as const;

export type CareDomain = keyof typeof domainColors;

const light = {
  primary: domainColors.brand.primary,
  primaryStrong: '#00558A',
  primarySoft: domainColors.brand.surface,
  background: '#F7FAFE',
  surface: '#FFFFFF',
  surfaceLow: '#F1F4F8',
  surfaceMuted: '#E5E8EC',
  text: '#181C1F',
  textSecondary: '#404751',
  textMuted: '#64748B',
  outline: '#BFC7D3',
  statusBlue: '#0B70DA',
  statusBlueDark: '#0058BF',
  onPrimary: '#FFFFFF',
  success: domainColors.growth.primary,
  error: '#BA1A1A',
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
  divider: '#E5E8EC',
  inputBackground: '#E0F0FF',
  googleBlue: '#4285F4',
  onboardingTop: '#F1F8FF',
  onboardingBottom: '#F8FAFF',
  homeStatusText: '#D7EAFF',
  homeStatusBorder: 'rgba(255,255,255,0.38)',
  heroOverlay: 'rgba(255,255,255,0.14)',
  heroOverlayBorder: 'rgba(255,255,255,0.24)',
  onPrimary: '#FFFFFF',
} as const;

export function getColors(scheme: ColorSchemeName): MediCareColors {
  return scheme === 'dark' ? dark : light;
}

export const typography = {
  display: {
    fontFamily: fontFamilies.heading,
    fontSize: 30,
    lineHeight: 38,
    fontWeight: '700' as const,
    letterSpacing: -0.4,
  },
  headline: {
    fontFamily: fontFamilies.heading,
    fontSize: 26,
    lineHeight: 34,
    fontWeight: '700' as const,
    letterSpacing: -0.2,
  },
  title: {
    fontFamily: fontFamilies.heading,
    fontSize: 20,
    lineHeight: 27,
    fontWeight: '700' as const,
  },
  section: {
    fontFamily: fontFamilies.heading,
    fontSize: 18,
    lineHeight: 25,
    fontWeight: '700' as const,
  },
  body: {
    fontFamily: fontFamilies.body,
    fontSize: 16,
    lineHeight: 25,
    fontWeight: '400' as const,
  },
  bodySmall: {
    fontFamily: fontFamilies.body,
    fontSize: 14,
    lineHeight: 21,
    fontWeight: '400' as const,
  },
  label: {
    fontFamily: fontFamilies.body,
    fontSize: 14,
    lineHeight: 20,
    fontWeight: '600' as const,
  },
  overline: {
    fontFamily: fontFamilies.body,
    fontSize: 12,
    lineHeight: 17,
    fontWeight: '600' as const,
    letterSpacing: 0.3,
  },
} as const;
