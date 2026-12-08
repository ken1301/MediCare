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
import {
  cardSurface,
  domainColors,
  MediCareColors,
  radius,
  spacing,
  typography,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { IconTile } from '../ui/IconTile';
import { AVATAR_TEXT_MAX_SCALE } from '../ui/a11y';

const houseLogo = require('../assets/medicare_logo_house.png');

type SlideId = 'family' | 'medicine' | 'doctor';

const slides: ReadonlyArray<{
  id: SlideId;
  title: string;
  description: string;
}> = [
  {
    id: 'family',
    title: 'Chăm sóc gia đình',
    description:
      'Lưu hồ sơ sức khỏe và theo dõi thông tin chăm sóc của từng thành viên.',
  },
  {
    id: 'medicine',
    title: 'Nhắc lịch uống thuốc',
    description:
      'Xem giờ uống, tên thuốc và liều dùng trong lịch nhắc của bạn.',
  },
  {
    id: 'doctor',
    title: 'Kết nối với bác sĩ',
    description:
      'Tìm bác sĩ, đặt lịch trực tuyến hoặc tại phòng khám và trao đổi khi buổi tư vấn được duyệt.',
  },
];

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
    <View style={[styles.root, { backgroundColor: colors.background }]}>
      <ScrollView
        contentContainerStyle={[
          styles.content,
          isCompact && styles.compactContent,
        ]}
        showsVerticalScrollIndicator={false}
      >
        <View style={styles.topRow}>
          <View accessible accessibilityLabel="MediCare" style={styles.brand}>
            <View
              style={[styles.logoTile, { backgroundColor: colors.primarySoft }]}
            >
              <Image
                accessible={false}
                source={houseLogo}
                resizeMode="contain"
                style={styles.logo}
              />
            </View>
            <Text style={[styles.wordmark, { color: colors.primary }]}>
              MediCare
            </Text>
          </View>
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
        </View>

        <View style={[styles.hero, isCompact && styles.compactHero]}>
          <View
            accessible={false}
            importantForAccessibility="no-hide-descendants"
            style={[styles.preview, { backgroundColor: colors.primarySoft }]}
          >
            <SlidePreview colors={colors} id={slide.id} />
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
                key={item.id}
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
            {!isLastSlide ? (
              <Glyph name="arrowRight" color={colors.onPrimary} size={20} />
            ) : null}
          </Pressable>
        </View>
      </ScrollView>
    </View>
  );
}

/** A small, decorative piece of the real app for each slide. */
function SlidePreview({ colors, id }: { colors: MediCareColors; id: SlideId }) {
  if (id === 'family') {
    return (
      <View style={styles.previewStack}>
        <PreviewRow
          colors={colors}
          initials="BN"
          title="Bé Na · 4 tuổi"
          meta="Dị ứng: tôm"
          trailing="check"
        />
        <PreviewRow
          colors={colors}
          initials="BH"
          title="Bà Hoa · 72 tuổi"
          meta="Huyết áp · đo hôm nay"
        />
        <PreviewRow
          colors={colors}
          initials="CL"
          title="Chị Lan (bạn)"
          meta="Hồ sơ của bạn"
        />
      </View>
    );
  }
  if (id === 'medicine') {
    return (
      <View style={styles.previewStack}>
        <MedicineRow colors={colors} time="08:00" name="Siro ho · 5ml" done />
        <MedicineRow colors={colors} time="12:00" name="Vitamin D · 1 giọt" />
        <MedicineRow colors={colors} time="20:00" name="Siro ho · 5ml" />
      </View>
    );
  }
  return (
    <View style={styles.previewStack}>
      <View style={[styles.previewCard, cardSurface(colors)]}>
        <View
          style={[
            styles.previewAvatar,
            { backgroundColor: colors.primarySoft },
          ]}
        >
          <Text
            maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
            style={[styles.previewInitials, { color: colors.primary }]}
          >
            TM
          </Text>
        </View>
        <View style={styles.flex}>
          <Text style={[styles.previewTitle, { color: colors.text }]}>
            BS. Trần Minh
          </Text>
          <Text style={[styles.previewMeta, { color: colors.textSecondary }]}>
            Nhi khoa · Đã xác minh
          </Text>
        </View>
      </View>
      <View style={styles.previewChips}>
        {['Tư vấn trực tuyến', 'Khám tại cơ sở'].map((label, chipIndex) => (
          <Text
            key={label}
            style={[
              styles.previewChip,
              chipIndex === 0
                ? { backgroundColor: colors.primary, color: colors.onPrimary }
                : {
                    backgroundColor: colors.surface,
                    color: colors.textSecondary,
                  },
            ]}
          >
            {label}
          </Text>
        ))}
      </View>
    </View>
  );
}

function PreviewRow({
  colors,
  initials,
  title,
  meta,
  trailing,
}: {
  colors: MediCareColors;
  initials: string;
  title: string;
  meta: string;
  trailing?: 'check';
}) {
  return (
    <View style={[styles.previewCard, cardSurface(colors)]}>
      <View
        style={[styles.previewAvatar, { backgroundColor: colors.primarySoft }]}
      >
        <Text
          maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
          style={[styles.previewInitials, { color: colors.primary }]}
        >
          {initials}
        </Text>
      </View>
      <View style={styles.flex}>
        <Text style={[styles.previewTitle, { color: colors.text }]}>
          {title}
        </Text>
        <Text style={[styles.previewMeta, { color: colors.textSecondary }]}>
          {meta}
        </Text>
      </View>
      {trailing ? (
        <Glyph name="check" color={colors.primary} size={20} />
      ) : null}
    </View>
  );
}

function MedicineRow({
  colors,
  time,
  name,
  done = false,
}: {
  colors: MediCareColors;
  time: string;
  name: string;
  done?: boolean;
}) {
  return (
    <View style={[styles.previewCard, cardSurface(colors)]}>
      <IconTile domain="medication" icon="medicine" size="sm" />
      <View style={styles.flex}>
        <Text style={[styles.previewTitle, { color: colors.text }]}>
          {name}
        </Text>
        <Text style={[styles.previewMeta, { color: colors.textSecondary }]}>
          {time}
        </Text>
      </View>
      <Text
        style={[
          styles.previewStatus,
          done
            ? {
                color: domainColors.growth.primary,
                backgroundColor: domainColors.growth.surface,
              }
            : {
                color: colors.textSecondary,
                backgroundColor: colors.surfaceLow,
              },
        ]}
      >
        {done ? 'Đã uống' : 'Sắp tới'}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  flex: { flex: 1 },
  content: {
    flexGrow: 1,
    paddingHorizontal: spacing.xl,
    paddingTop: spacing.sm,
    paddingBottom: spacing.xl,
  },
  compactContent: {
    paddingHorizontal: spacing.md,
    paddingTop: 0,
    paddingBottom: spacing.md,
  },
  topRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  brand: { flexDirection: 'row', alignItems: 'center', gap: spacing.xs },
  logoTile: {
    width: 36,
    height: 36,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  logo: { width: 28, height: 26 },
  wordmark: { ...typography.label, fontSize: 17, lineHeight: 22 },
  skipButton: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  skipText: typography.label,
  hero: {
    flexGrow: 1,
    justifyContent: 'center',
    paddingVertical: spacing.xl,
  },
  compactHero: { paddingVertical: spacing.md },
  preview: {
    borderRadius: radius.lg,
    padding: spacing.md,
    marginBottom: spacing.xl,
  },
  previewStack: { gap: spacing.sm },
  previewCard: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
  },
  previewAvatar: {
    width: 40,
    height: 40,
    borderRadius: 20,
    alignItems: 'center',
    justifyContent: 'center',
  },
  previewInitials: typography.label,
  previewTitle: typography.label,
  previewMeta: { ...typography.bodySmall, fontSize: 13, lineHeight: 18 },
  previewStatus: {
    ...typography.label,
    fontSize: 12,
    lineHeight: 16,
    borderRadius: radius.pill,
    overflow: 'hidden',
    paddingHorizontal: spacing.sm,
    paddingVertical: 3,
  },
  previewChips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  previewChip: {
    ...typography.label,
    fontSize: 13,
    lineHeight: 18,
    borderRadius: radius.pill,
    overflow: 'hidden',
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  title: typography.headline,
  description: {
    ...typography.body,
    marginTop: spacing.sm,
    maxWidth: 420,
  },
  footer: { width: '100%' },
  dots: {
    alignItems: 'center',
    flexDirection: 'row',
    marginBottom: spacing.lg,
  },
  compactDots: { marginBottom: spacing.md },
  dot: {
    borderRadius: radius.pill,
    height: 8,
    marginRight: spacing.xs,
    width: 8,
  },
  activeDot: { width: 28 },
  nextButton: {
    alignItems: 'center',
    borderRadius: radius.md,
    flexDirection: 'row',
    gap: spacing.xs,
    minHeight: 52,
    justifyContent: 'center',
    paddingVertical: spacing.xs,
  },
  nextText: { ...typography.label, fontSize: 16, lineHeight: 23 },
  pressed: { opacity: 0.72 },
});
