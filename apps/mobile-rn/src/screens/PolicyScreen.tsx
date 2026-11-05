import React from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

/** Demo data-use notice. A reviewed production privacy policy is a separate release gate. */
export function PolicyScreen({
  colors,
  onBack,
}: {
  colors: MediCareColors;
  onBack: () => void;
}) {
  const sections = [
    [
      'Dữ liệu bạn nhập',
      'MediCare lưu thông tin tài khoản, hồ sơ sức khỏe, gia đình, thuốc, lịch hẹn và nội dung bạn gửi trong cộng đồng hoặc phòng tư vấn. Hãy chỉ dùng dữ liệu tổng hợp trong bản demo.',
    ],
    [
      'Ngữ cảnh gia đình',
      'Thành viên có quyền trong gia đình có thể xem hoặc chỉnh sửa hồ sơ được chia sẻ tùy vai trò và quyền của hồ sơ. Kiểm tra gia đình và người đang được chăm sóc trước khi nhập dữ liệu.',
    ],
    [
      'Tư vấn bác sĩ',
      'Yêu cầu đặt tư vấn và tin nhắn được chuyển tới bác sĩ tham gia phiên đó. Phòng tư vấn không thay thế dịch vụ cấp cứu.',
    ],
    [
      'Quyền kiểm soát',
      'Bạn có thể sửa thông tin tài khoản và hồ sơ, rời gia đình khi đủ điều kiện, hoặc yêu cầu xóa tài khoản từ mục Thông tin tài khoản. Nếu đang là chủ gia đình, cần chuyển quyền chủ trước.',
    ],
    [
      'Phạm vi bản demo',
      'Bản này chạy với backend local và dữ liệu tổng hợp. Nội dung này giải thích hành vi hiện có; chính sách quyền riêng tư và điều khoản pháp lý cho người dùng thật cần được phê duyệt riêng trước phát hành. AI/OCR đang tắt.',
    ],
  ] as const;
  return (
    <ScrollView
      style={{ backgroundColor: colors.background }}
      contentContainerStyle={styles.content}
    >
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Quay lại từ thông tin dữ liệu"
        onPress={onBack}
        style={styles.back}
      >
        <Text style={[styles.link, { color: colors.primary }]}>← Quay lại</Text>
      </Pressable>
      <Text style={[styles.title, { color: colors.text }]}>
        Thông tin sử dụng dữ liệu
      </Text>
      <Text style={[styles.body, { color: colors.textSecondary }]}>
        Áp dụng cho bản demo MediCare dùng dữ liệu tổng hợp.
      </Text>
      {sections.map(([title, content]) => (
        <View
          key={title}
          style={[
            styles.section,
            {
              backgroundColor: colors.surface,
              borderColor: colors.surfaceMuted,
            },
          ]}
        >
          <Text style={[styles.heading, { color: colors.text }]}>{title}</Text>
          <Text style={[styles.body, { color: colors.textSecondary }]}>
            {content}
          </Text>
        </View>
      ))}
    </ScrollView>
  );
}
const styles = StyleSheet.create({
  content: {
    flexGrow: 1,
    padding: spacing.lg,
    paddingBottom: spacing.xl,
    gap: spacing.md,
  },
  back: { minHeight: 48, justifyContent: 'center', alignSelf: 'flex-start' },
  link: typography.label,
  title: typography.headline,
  heading: typography.section,
  body: { ...typography.body, lineHeight: 23 },
  section: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
});
