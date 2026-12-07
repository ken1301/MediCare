import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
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
  getFamilyDetail,
  getMyFamilies,
  type FamilyDetail,
  type FamilyMember,
  type FamilySummary,
} from '../api/family';
import { getHealthProfileById } from '../api/healthProfile';
import { ApiError } from '../api/http';
import {
  selectionFromFamilyMember,
  type SelectedCareProfile,
} from '../navigation/careProfile';
import {
  fonts,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { AVATAR_TEXT_MAX_SCALE } from '../ui/a11y';

type FamilyGroup = { summary: FamilySummary; detail: FamilyDetail | null };

export function initialsOf(name: string) {
  const words = name.trim().split(/\s+/).filter(Boolean);
  if (words.length === 0) return '?';
  const first = words[0][0] ?? '';
  const last = words.length > 1 ? words[words.length - 1][0] ?? '' : '';
  return (first + last).toUpperCase();
}

export function memberSubtitle(member: FamilyMember, isSelf: boolean) {
  if (isSelf) return 'Hồ sơ của bạn';
  if (member.isChild) {
    return member.isEditable
      ? 'Người phụ thuộc · bạn quản lý hồ sơ'
      : 'Người phụ thuộc';
  }
  return member.isEditable
    ? 'Tài khoản riêng · bạn được sửa'
    : 'Tài khoản riêng';
}

function roleLabel(role: string) {
  const value = role.toUpperCase();
  if (value === 'OWNER') return 'Bạn là chủ hộ';
  if (value === 'ADMIN') return 'Bạn là quản trị';
  return 'Thành viên';
}

/**
 * One switcher for every family the user belongs to: picking a person also
 * picks the family, so the care context never mixes two households.
 */
export function CareSwitcherSheet({
  visible,
  accessToken,
  colors,
  sessionUserId,
  activeFamilyId,
  selectedProfileId,
  onSelect,
  onClose,
  onManageFamilies,
}: {
  visible: boolean;
  accessToken: string;
  colors: MediCareColors;
  sessionUserId?: number;
  activeFamilyId: number | null;
  selectedProfileId?: number | null;
  onSelect: (selection: SelectedCareProfile) => void;
  onClose: () => void;
  /** Opens family management, optionally straight into create or join. */
  onManageFamilies: (action?: 'create' | 'join') => void;
}) {
  const { fontScale } = useWindowDimensions();
  // Side-by-side buttons wrap badly once text is large.
  const stackActions = fontScale >= 1.3;
  const [groups, setGroups] = useState<FamilyGroup[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [pendingProfileId, setPendingProfileId] = useState<number | null>(null);
  const generation = useRef(0);

  const load = useCallback(async () => {
    const current = ++generation.current;
    setLoading(true);
    setError(null);
    try {
      const families = await getMyFamilies(accessToken);
      const details = await Promise.all(
        families.map(family =>
          getFamilyDetail(accessToken, family.id).catch(() => null),
        ),
      );
      if (current !== generation.current) return;
      setGroups(
        families.map((summary, index) => ({
          summary,
          detail: details[index],
        })),
      );
    } catch (cause) {
      if (current !== generation.current) return;
      setError(
        cause instanceof ApiError
          ? cause.message
          : 'Không thể tải danh sách gia đình.',
      );
    } finally {
      if (current === generation.current) setLoading(false);
    }
  }, [accessToken]);

  useEffect(() => {
    if (visible) load();
    else generation.current += 1;
  }, [visible, load]);

  async function choose(member: FamilyMember, family: FamilySummary) {
    if (!sessionUserId) return;
    const selection = selectionFromFamilyMember(
      member,
      family.id,
      sessionUserId,
      family.name,
    );
    if (!selection || pendingProfileId !== null) return;
    const current = generation.current;
    setPendingProfileId(selection.profileId);
    setError(null);
    try {
      // The server confirms access before the profile becomes care context.
      const profile = await getHealthProfileById(
        accessToken,
        selection.profileId,
        family.id,
      );
      if (current !== generation.current) return;
      if (profile.id !== selection.profileId) {
        throw new Error('Hồ sơ không khớp.');
      }
      onSelect({
        ...selection,
        fullName: profile.fullName || selection.fullName,
      });
    } catch (cause) {
      if (current !== generation.current) return;
      setError(
        cause instanceof ApiError || cause instanceof Error
          ? cause.message
          : 'Không thể chọn hồ sơ này.',
      );
    } finally {
      if (current === generation.current) setPendingProfileId(null);
    }
  }

  return (
    <Modal
      visible={visible}
      transparent
      animationType="slide"
      onRequestClose={onClose}
    >
      <View style={[styles.backdrop, { backgroundColor: colors.scrim }]}>
        <Pressable
          accessibilityLabel="Đóng chọn người"
          accessibilityRole="button"
          onPress={onClose}
          style={styles.dismissArea}
        />
        <SafeAreaView
          edges={['bottom']}
          accessibilityViewIsModal
          style={[styles.sheet, { backgroundColor: colors.background }]}
        >
          <View style={[styles.handle, { backgroundColor: colors.outline }]} />
          <View style={styles.headerRow}>
            <Text
              accessibilityRole="header"
              style={[styles.title, { color: colors.text }]}
            >
              Đang chăm sóc ai?
            </Text>
            <Pressable
              accessibilityLabel="Đóng"
              accessibilityRole="button"
              onPress={onClose}
              style={styles.iconButton}
            >
              <Text style={[styles.close, { color: colors.textSecondary }]}>
                ✕
              </Text>
            </Pressable>
          </View>

          <ScrollView contentContainerStyle={styles.list}>
            {loading && groups.length === 0 ? (
              <ActivityIndicator color={colors.primary} />
            ) : null}
            {error ? (
              <Text
                accessibilityRole="alert"
                style={[styles.error, { color: colors.error }]}
              >
                {error}
              </Text>
            ) : null}
            {!loading && !error && groups.length === 0 ? (
              <Text style={[styles.empty, { color: colors.textSecondary }]}>
                Bạn chưa thuộc gia đình nào. Tạo gia đình hoặc tham gia bằng mã
                để chăm sóc người thân.
              </Text>
            ) : null}
            {groups.map(({ summary, detail }) => (
              <View key={summary.id} style={styles.group}>
                <View style={styles.groupHeader}>
                  <Text
                    accessibilityRole="header"
                    style={[styles.groupName, { color: colors.textSecondary }]}
                  >
                    {summary.name}
                  </Text>
                  <Text style={[styles.groupRole, { color: colors.textMuted }]}>
                    {roleLabel(summary.myRole)}
                  </Text>
                </View>
                {detail === null ? (
                  <Text style={[styles.empty, { color: colors.textSecondary }]}>
                    Không tải được thành viên của gia đình này.
                  </Text>
                ) : !detail.members.some(
                    member => member.profileId && member.profileId > 0,
                  ) ? (
                  <Text style={[styles.empty, { color: colors.textSecondary }]}>
                    Chưa có hồ sơ sức khỏe nào bạn được xem trong gia đình này.
                  </Text>
                ) : (
                  detail.members
                    .filter(member => member.profileId && member.profileId > 0)
                    .map(member => {
                      const isSelf = member.user?.id === sessionUserId;
                      const selected =
                        activeFamilyId === summary.id &&
                        selectedProfileId === member.profileId;
                      const readOnly = member.isEditable !== true;
                      const pending = pendingProfileId === member.profileId;
                      const name = `${member.fullName.trim()}${
                        isSelf ? ' (bạn)' : ''
                      }`;
                      return (
                        <Pressable
                          key={`${summary.id}-${member.profileId}`}
                          accessibilityRole="radio"
                          accessibilityState={{
                            checked: selected,
                            disabled: pendingProfileId !== null,
                          }}
                          accessibilityLabel={`${name}, ${summary.name}${
                            readOnly ? ', chỉ xem' : ''
                          }`}
                          disabled={pendingProfileId !== null}
                          onPress={() => choose(member, summary)}
                          style={({ pressed }) => [
                            styles.person,
                            {
                              backgroundColor: selected
                                ? colors.primarySoft
                                : colors.surface,
                            },
                            pressed && styles.pressed,
                          ]}
                        >
                          <View
                            style={[
                              styles.avatar,
                              { backgroundColor: colors.surfaceLow },
                            ]}
                          >
                            <Text
                              maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
                              style={[
                                styles.initials,
                                { color: colors.primary },
                              ]}
                            >
                              {initialsOf(member.fullName)}
                            </Text>
                          </View>
                          <View style={styles.flex}>
                            <Text
                              style={[
                                selected ? styles.nameSelected : styles.name,
                                { color: colors.text },
                              ]}
                            >
                              {name}
                            </Text>
                            <Text
                              style={[
                                styles.meta,
                                { color: colors.textSecondary },
                              ]}
                            >
                              {memberSubtitle(member, isSelf)}
                            </Text>
                          </View>
                          {pending ? (
                            <ActivityIndicator color={colors.primary} />
                          ) : selected ? (
                            <Glyph
                              name="check"
                              color={colors.primary}
                              size={22}
                            />
                          ) : readOnly ? (
                            <Text
                              style={[
                                styles.badge,
                                {
                                  color: colors.textSecondary,
                                  backgroundColor: colors.surfaceLow,
                                },
                              ]}
                            >
                              Chỉ xem
                            </Text>
                          ) : null}
                        </Pressable>
                      );
                    })
                )}
              </View>
            ))}
          </ScrollView>

          <View style={[styles.manageRow, stackActions && styles.manageColumn]}>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Tạo gia đình"
              onPress={() => onManageFamilies('create')}
              style={({ pressed }) => [
                styles.manage,
                {
                  borderColor: colors.outline,
                  backgroundColor: colors.surface,
                },
                pressed && styles.pressed,
              ]}
            >
              <Glyph name="plus" color={colors.text} size={18} />
              <Text style={[styles.manageText, { color: colors.text }]}>
                Tạo gia đình
              </Text>
            </Pressable>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Tham gia bằng mã"
              onPress={() => onManageFamilies('join')}
              style={({ pressed }) => [
                styles.manage,
                {
                  borderColor: colors.outline,
                  backgroundColor: colors.surface,
                },
                pressed && styles.pressed,
              ]}
            >
              <Glyph name="family" color={colors.text} size={18} />
              <Text style={[styles.manageText, { color: colors.text }]}>
                Tham gia bằng mã
              </Text>
            </Pressable>
          </View>
          <Pressable
            accessibilityRole="link"
            accessibilityLabel="Quản lý thành viên và quyền trong Gia đình của tôi"
            onPress={() => onManageFamilies()}
            hitSlop={8}
          >
            <Text style={[styles.footnote, { color: colors.textMuted }]}>
              Quản lý thành viên và quyền: Tài khoản → Gia đình của tôi
            </Text>
          </Pressable>
        </SafeAreaView>
      </View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: { flex: 1, justifyContent: 'flex-end' },
  dismissArea: { flex: 1 },
  sheet: {
    maxHeight: '88%',
    borderTopLeftRadius: radius.sheet,
    borderTopRightRadius: radius.sheet,
    paddingHorizontal: spacing.md,
    paddingTop: spacing.xs,
    paddingBottom: spacing.md,
    gap: spacing.sm,
  },
  handle: { alignSelf: 'center', width: 40, height: 4, borderRadius: 2 },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  title: { ...typography.title },
  iconButton: {
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  close: { fontSize: 20 },
  list: { gap: spacing.md, paddingBottom: spacing.xs },
  group: { gap: spacing.xxs },
  groupHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    flexWrap: 'wrap',
    gap: spacing.xs,
    paddingHorizontal: spacing.xxs,
    paddingBottom: spacing.xxs,
  },
  groupName: { ...typography.label },
  groupRole: { ...typography.bodySmall, fontSize: 12 },
  person: {
    minHeight: 60,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    borderRadius: radius.md,
  },
  avatar: {
    width: 40,
    height: 40,
    borderRadius: 20,
    alignItems: 'center',
    justifyContent: 'center',
  },
  initials: { fontFamily: fonts.bold, fontWeight: '700', fontSize: 13 },
  flex: { flex: 1 },
  name: { ...typography.body, fontFamily: fonts.medium, fontWeight: '500' },
  nameSelected: {
    ...typography.body,
    fontFamily: fonts.semibold,
    fontWeight: '600',
  },
  meta: { ...typography.bodySmall, fontSize: 12, lineHeight: 17 },
  badge: {
    ...typography.overline,
    paddingHorizontal: spacing.xs,
    paddingVertical: spacing.xxs,
    borderRadius: radius.pill,
    overflow: 'hidden',
  },
  error: { ...typography.bodySmall },
  empty: { ...typography.bodySmall },
  manageRow: { flexDirection: 'row', gap: spacing.sm },
  manageColumn: { flexDirection: 'column' },
  footnote: {
    ...typography.bodySmall,
    fontSize: 12,
    lineHeight: 16,
    textAlign: 'center',
    marginTop: spacing.sm,
  },
  manage: {
    flex: 1,
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
  },
  manageText: { ...typography.label },
  pressed: { opacity: 0.8 },
});
