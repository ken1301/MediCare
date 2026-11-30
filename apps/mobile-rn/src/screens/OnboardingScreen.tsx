import React, { useEffect, useState } from 'react';
import {
  Image,
  BackHandler,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
  useWindowDimensions,
} from 'react-native';
import { markOnboardingCompleted } from '../auth/session';
import { MediCareColors, radius, spacing, typography } from '../theme/tokens';
import { Glyph } from '../ui/Glyph';

const houseLogo = require('../assets/medicare_logo_house.png');

const slides = [
  {
    title: 'Chăm sóc gia đình',
    description:
      'Lưu hồ sơ sức khỏe và theo dõi thông tin chăm sóc của từng thành viên.',
    glyph: 'family' as const,
  },
  {
    title: 'Nhắc lịch uống thuốc',
    description:
      'Xem giờ uống, tên thuốc và liều dùng trong lịch nhắc của bạn.',
    glyph: 'medicine' as const,
  },
  {
    title: 'Kết nối với bác sĩ',
    description:
      'Tìm bác sĩ, đặt lịch trực tuyến hoặc tại phòng khám và trao đổi khi buổi tư vấn được duyệt.',
    glyph: 'calendar' as const,
  },
] as const;

type OnboardingScreenProps = {
  colors: MediCareColors;
  onComplete: () => void;
};

export function OnboardingScreen({
  colors,
  onComplete,
}: OnboardingScreenProps) {
  const { height, fontScale } = useWindowDimensions();
  const isCompact = height < 640 || fontScale >= 1.3;
  const [index, setIndex] = useState(0);
  const slide = slides[index];
  const isLastSlide = index === slides.length - 1;

  useEffect(() => {
    if (index === 0) return;
    const back = BackHandler.addEventListener('hardwareBackPress', () => {
      setIndex(current => Math.max(0, current - 1));
      return true;
    });
    return () => back.remove();
  }, [index]);

  async function finish() {
    try {
      await markOnboardingCompleted();
    } catch {
      // Continue for this session; a later launch can safely show onboarding again.
    } finally {
      onComplete();
    }
  }

  return (
    <View style={[styles.root, { backgroundColor: colors.surface }]}>
      <View
        pointerEvents="none"
        style={[styles.topCircle, { backgroundColor: colors.primarySoft }]}
      />
      <View
        pointerEvents="none"
        style={[styles.bottomCircle, { backgroundColor: colors.surfaceLow }]}
      />
      <ScrollView
        contentContainerStyle={[
          styles.content,
          isCompact && styles.compactContent,
        ]}
        showsVerticalScrollIndicator={false}
      >
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Bỏ qua hướng dẫn"
          onPress={finish}
          style={({ pressed }) => [
            styles.skipButton,
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.skipText, { color: colors.textSecondary }]}>
            Bỏ qua
          </Text>
        </Pressable>

        <View style={[styles.hero, isCompact && styles.compactHero]}>
          <View
            style={[
              styles.logoBackdrop,
              isCompact && styles.compactLogoBackdrop,
              { backgroundColor: colors.primarySoft },
            ]}
          >
            {index === 0 ? (
              <View
                accessible
                accessibilityLabel="MediCare"
                style={styles.brand}
              >
                <Image
                  accessible={false}
                  source={houseLogo}
                  resizeMode="contain"
                  style={[styles.logo, isCompact && styles.compactLogo]}
                />
                <Text style={[styles.wordmark, { color: colors.primary }]}>
                  MediCare
                </Text>
              </View>
            ) : (
              <Glyph
                color={colors.primary}
                name={slide.glyph}
                size={isCompact ? 80 : 96}
              />
            )}
          </View>
          <Text style={[styles.title, { color: colors.text }]}>
            {slide.title}
          </Text>
          <Text style={[styles.description, { color: colors.textSecondary }]}>
            {slide.description}
          </Text>
        </View>

        <View style={styles.footer}>
          <View
            accessible
            accessibilityLabel={`Trang ${index + 1} trên ${slides.length}`}
            style={[styles.dots, isCompact && styles.compactDots]}
          >
            {slides.map((item, itemIndex) => (
              <View
                key={item.title}
                style={[
                  styles.dot,
                  {
                    backgroundColor:
                      itemIndex === index ? colors.primary : colors.outline,
                  },
                  itemIndex === index && styles.activeDot,
                ]}
              />
            ))}
          </View>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={isLastSlide ? 'Bắt đầu' : 'Tiếp theo'}
            onPress={() =>
              isLastSlide ? finish() : setIndex(value => value + 1)
            }
            style={({ pressed }) => [
              styles.nextButton,
              { backgroundColor: colors.primary },
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.nextText, { color: colors.onPrimary }]}>
              {isLastSlide ? 'Bắt đầu' : 'Tiếp theo'}
            </Text>
          </Pressable>
        </View>
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: {
    flexGrow: 1,
    paddingHorizontal: spacing.xl,
    paddingTop: spacing.xs,
    paddingBottom: spacing.xl,
  },
  compactContent: {
    paddingHorizontal: spacing.md,
    paddingTop: 0,
    paddingBottom: spacing.md,
  },
  topCircle: {
    borderRadius: 150,
    height: 300,
    position: 'absolute',
    right: -100,
    top: -115,
    width: 300,
  },
  bottomCircle: {
    borderRadius: 120,
    bottom: -110,
    height: 240,
    left: -145,
    position: 'absolute',
    width: 240,
  },
  skipButton: {
    alignSelf: 'flex-end',
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  skipText: typography.label,
  hero: {
    alignItems: 'center',
    flexGrow: 1,
    justifyContent: 'center',
    paddingVertical: spacing.xl,
  },
  compactHero: { paddingVertical: spacing.md },
  logoBackdrop: {
    alignItems: 'center',
    borderRadius: radius.lg,
    height: 216,
    justifyContent: 'center',
    marginBottom: spacing.xl,
    maxWidth: 240,
    width: '100%',
  },
  compactLogoBackdrop: {
    height: 176,
    marginBottom: spacing.md,
  },
  brand: { alignItems: 'center' },
  logo: { height: 132, width: 132 },
  compactLogo: { height: 108, width: 108 },
  wordmark: {
    ...typography.title,
    fontSize: 26,
    lineHeight: 34,
    marginTop: spacing.xs,
  },
  title: {
    ...typography.title,
    fontSize: 22,
    lineHeight: 30,
    textAlign: 'center',
  },
  description: {
    ...typography.body,
    marginTop: spacing.sm,
    maxWidth: 420,
    textAlign: 'center',
  },
  footer: { width: '100%' },
  dots: {
    alignItems: 'center',
    flexDirection: 'row',
    justifyContent: 'center',
    marginBottom: spacing.lg,
  },
  compactDots: { marginBottom: spacing.md },
  dot: {
    borderRadius: radius.pill,
    height: 8,
    marginHorizontal: spacing.xs,
    width: 8,
  },
  activeDot: { width: 32 },
  nextButton: {
    alignItems: 'center',
    borderRadius: radius.pill,
    minHeight: 52,
    justifyContent: 'center',
    paddingVertical: spacing.xs,
  },
  nextText: { ...typography.label, fontSize: 16, lineHeight: 23 },
  pressed: { opacity: 0.72 },
});
