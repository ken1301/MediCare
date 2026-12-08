import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  addCabinetMedicine,
  createCabinet,
  getCabinetMedicines,
  getFamilyCabinet,
  removeCabinetMedicine,
  updateCabinetMedicine,
  type CabinetMedicine,
  type MedicineCabinet,
} from '../api/cabinet';
import { ApiError } from '../api/http';
import { PickerShortcut } from '../components/PickerShortcut';
import { Glyph } from '../ui/Glyph';
import {
  displayIsoDate,
  maskDisplayDate,
  parseDisplayDate,
  todayLocalIsoDate,
} from './localCalendarDate';
import {
  cardSurface,
  radius,
  spacing,
  typography,
  domainColors,
  type MediCareColors,
} from '../theme/tokens';

type Draft = {
  name: string;
  quantity: string;
  unit: string;
  expiryDate: string;
  notes: string;
};
const emptyDraft = (): Draft => ({
  name: '',
  quantity: '',
  unit: '',
  expiryDate: '',
  notes: '',
});

export function MedicineCabinetScreen({
  accessToken,
  colors,
  familyId,
  onBack,
  onOpenSchedule,
}: {
  accessToken: string;
  colors: MediCareColors;
  familyId: number | null;
  onBack: () => void;
  onOpenSchedule: () => void;
}) {
  const [cabinet, setCabinet] = useState<MedicineCabinet | null>(null);
  const [medicines, setMedicines] = useState<CabinetMedicine[]>([]);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [missing, setMissing] = useState(false);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // Form problems stay next to the form; load failures keep the reload button.
  const [formError, setFormError] = useState<string | null>(null);
  const [editingId, setEditingId] = useState<number | 'new' | null>(null);
  const [draft, setDraft] = useState<Draft>(emptyDraft);

  const load = useCallback(async () => {
    setError(null);
    setLoading(true);
    setCabinet(null);
    setMedicines([]);
    setMissing(false);
    if (!familyId) {
      setLoading(false);
      return;
    }
    let data: MedicineCabinet;
    try {
      data = await getFamilyCabinet(accessToken, familyId);
    } catch (cause) {
      if (cause instanceof ApiError && cause.status === 404) setMissing(true);
      else setError(messageOf(cause, 'Không thể tải tủ thuốc.'));
      setLoading(false);
      return;
    }
    setCabinet(data);
    try {
      const list = await getCabinetMedicines(accessToken, data.id);
      setMedicines(list.content);
      setPage(0);
      setHasMore(!list.last);
    } catch (cause) {
      setError(messageOf(cause, 'Không thể tải danh sách thuốc trong tủ.'));
    } finally {
      setLoading(false);
    }
  }, [accessToken, familyId]);

  useEffect(() => {
    load();
  }, [load]);

  async function loadMore() {
    if (!cabinet || !hasMore || loading) return;
    setLoading(true);
    try {
      const next = page + 1;
      const data = await getCabinetMedicines(accessToken, cabinet.id, next);
      setMedicines(current => [...current, ...data.content]);
      setPage(next);
      setHasMore(!data.last);
    } catch (cause) {
      setError(messageOf(cause, 'Không thể tải thêm thuốc.'));
    } finally {
      setLoading(false);
    }
  }

  async function makeCabinet() {
    if (!familyId || busy) return;
    setBusy(true);
    setError(null);
    try {
      await createCabinet(accessToken, familyId);
      await load();
    } catch (cause) {
      setError(messageOf(cause, 'Không thể tạo tủ thuốc.'));
    } finally {
      setBusy(false);
    }
  }

  async function save() {
    if (!cabinet || editingId === null || busy) return;
    const name = draft.name.trim();
    const quantity = Number(draft.quantity.replace(',', '.'));
    const expiryDate = draft.expiryDate.trim()
      ? parseDisplayDate(draft.expiryDate)
      : null;
    if (
      !name ||
      name.length > 200 ||
      !Number.isFinite(quantity) ||
      quantity < (editingId === 'new' ? 0.001 : 0) ||
      quantity > 999999999.999 ||
      !/^\d+(?:[.,]\d{1,3})?$/.test(draft.quantity.trim()) ||
      draft.unit.trim().length > 50 ||
      draft.notes.trim().length > 2000 ||
      (draft.expiryDate.trim() &&
        (!expiryDate || expiryDate < todayLocalIsoDate()))
    ) {
      setFormError(
        'Kiểm tra tên thuốc, số lượng (tối đa 3 số thập phân) và ngày hết hạn.',
      );
      return;
    }
    if (
      editingId !== 'new' &&
      medicines.some(item => item.id === editingId && item.expiryDate) &&
      !expiryDate
    ) {
      setFormError(
        'Hiện chưa thể bỏ ngày hết hạn của thuốc. Hãy chọn ngày mới.',
      );
      return;
    }
    const body = {
      medicineName: name,
      quantity,
      unit: draft.unit.trim(),
      notes: draft.notes.trim(),
      ...(expiryDate ? { expiryDate } : {}),
    };
    setBusy(true);
    setFormError(null);
    try {
      if (editingId === 'new')
        await addCabinetMedicine(accessToken, cabinet.id, body);
      else
        await updateCabinetMedicine(accessToken, cabinet.id, editingId, body);
      setEditingId(null);
      setDraft(emptyDraft());
      await load();
    } catch (cause) {
      setFormError(messageOf(cause, 'Không thể lưu thuốc trong tủ.'));
    } finally {
      setBusy(false);
    }
  }

  function remove(item: CabinetMedicine) {
    if (!cabinet || busy) return;
    Alert.alert(
      'Xóa khỏi tủ thuốc?',
      `Xóa ${item.medicineName} khỏi tủ thuốc gia đình?`,
      [
        { text: 'Hủy', style: 'cancel' },
        {
          text: 'Xóa',
          style: 'destructive',
          onPress: async () => {
            setBusy(true);
            setError(null);
            try {
              await removeCabinetMedicine(accessToken, cabinet.id, item.id);
              await load();
            } catch (cause) {
              setError(messageOf(cause, 'Không thể xóa thuốc.'));
            } finally {
              setBusy(false);
            }
          },
        },
      ],
    );
  }

  return (
    <ScrollView
      keyboardShouldPersistTaps="handled"
      style={{ backgroundColor: colors.background }}
      contentContainerStyle={styles.content}
    >
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Quay lại gia đình"
        onPress={onBack}
        style={styles.backLink}
      >
        <Glyph name="arrowLeft" color={colors.primary} size={20} />
        <Text style={[styles.label, { color: colors.primary }]}>Gia đình</Text>
      </Pressable>
      <View style={styles.heading}>
        <View style={[styles.headingIcon, { backgroundColor: colors.surface }]}>
          <Glyph
            name="medicine"
            color={domainColors.medication.primary}
            size={28}
          />
        </View>
        <View style={styles.headingText}>
          <Text style={[styles.title, { color: colors.text }]}>
            Tủ thuốc gia đình
          </Text>
          <Text style={[styles.body, { color: colors.textSecondary }]}>
            Theo dõi thuốc và hạn dùng của cả nhà
          </Text>
        </View>
      </View>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Xem lịch uống thuốc theo hồ sơ đang chăm sóc"
        onPress={onOpenSchedule}
        style={({ pressed }) => [
          styles.scheduleLink,
          {
            backgroundColor: colors.surface,
            borderColor: colors.border,
            borderLeftColor: domainColors.medication.primary,
          },
          pressed && styles.disabled,
        ]}
      >
        <Glyph
          name="calendar"
          color={domainColors.medication.primary}
          size={22}
        />
        <View style={styles.headingText}>
          <Text style={[styles.label, { color: colors.text }]}>
            Lịch uống thuốc
          </Text>
          <Text style={[styles.body, { color: colors.textSecondary }]}>
            Theo hồ sơ đang chăm sóc
          </Text>
        </View>
        <Glyph name="arrowRight" color={colors.primary} size={18} />
      </Pressable>
      {!familyId ? (
        <Text style={[styles.body, { color: colors.textSecondary }]}>
          Hãy chọn gia đình trước khi mở tủ thuốc.
        </Text>
      ) : null}
      {error ? (
        <Text
          accessibilityRole="alert"
          style={[styles.body, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : null}
      {error ? (
        <Button label="Tải lại tủ thuốc" colors={colors} onPress={load} />
      ) : null}
      {loading && !cabinet ? (
        <ActivityIndicator color={colors.primary} />
      ) : null}
      {missing && familyId ? (
        <View style={[styles.emptyCard, cardSurface(colors)]}>
          <Text style={[styles.section, { color: colors.text }]}>
            Chưa có tủ thuốc
          </Text>
          <Text style={[styles.body, { color: colors.textSecondary }]}>
            Tạo tủ thuốc để lưu tên, số lượng và hạn dùng của thuốc trong gia
            đình.
          </Text>
          <Button
            label="Tạo tủ thuốc gia đình"
            colors={colors}
            onPress={makeCabinet}
            disabled={busy}
            primary
          />
        </View>
      ) : null}
      {cabinet ? (
        <>
          <View style={styles.sectionHeader}>
            <Text style={[styles.section, { color: colors.text }]}>
              {cabinet.name && cabinet.name !== 'Tủ thuốc gia đình'
                ? cabinet.name
                : 'Thuốc đang lưu'}
            </Text>
            <Text style={[styles.body, { color: colors.textSecondary }]}>
              {medicines.length}
              {hasMore ? '+' : ''} thuốc
            </Text>
          </View>
          {editingId === null && medicines.length > 0 ? (
            <Button
              label="Thêm thuốc vào tủ"
              colors={colors}
              onPress={() => {
                setDraft(emptyDraft());
                setEditingId('new');
                setFormError(null);
                setError(null);
              }}
              disabled={busy}
              primary
            />
          ) : null}
          {editingId !== null ? (
            <View
              style={[
                styles.form,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.border,
                },
              ]}
            >
              <Text style={[styles.section, { color: colors.text }]}>
                {editingId === 'new' ? 'Thêm thuốc' : 'Sửa thuốc'}
              </Text>
              <Field
                label="Tên thuốc"
                value={draft.name}
                onChangeText={name =>
                  setDraft(current => ({ ...current, name }))
                }
                colors={colors}
              />
              <Field
                label="Số lượng"
                value={draft.quantity}
                onChangeText={quantity =>
                  setDraft(current => ({ ...current, quantity }))
                }
                colors={colors}
                keyboardType="decimal-pad"
              />
              <Field
                label="Đơn vị"
                value={draft.unit}
                onChangeText={unit =>
                  setDraft(current => ({ ...current, unit }))
                }
                colors={colors}
              />
              <PickerShortcut
                colors={colors}
                label="Ngày hết hạn"
                mode="date"
                format="display-date"
                value={draft.expiryDate}
                onChange={expiryDate =>
                  setDraft(current => ({ ...current, expiryDate }))
                }
                minimumDate={new Date()}
                onChangeText={value =>
                  setDraft(current => ({
                    ...current,
                    expiryDate: maskDisplayDate(value, current.expiryDate),
                  }))
                }
                keyboardType="numeric"
                maxLength={10}
                placeholder="DD/MM/YYYY"
              />
              <Field
                label="Ghi chú"
                value={draft.notes}
                onChangeText={notes =>
                  setDraft(current => ({ ...current, notes }))
                }
                colors={colors}
              />
              <View style={styles.row}>
                <Button
                  label={
                    editingId === 'new' ? 'Hủy thêm thuốc' : 'Hủy sửa thuốc'
                  }
                  colors={colors}
                  onPress={() => {
                    setEditingId(null);
                    setFormError(null);
                  }}
                  disabled={busy}
                />
                <Button
                  label="Lưu thuốc trong tủ"
                  colors={colors}
                  onPress={save}
                  disabled={busy}
                  primary
                />
              </View>
              {formError ? (
                <Text
                  accessibilityRole="alert"
                  accessibilityLiveRegion="polite"
                  style={[styles.body, { color: colors.error }]}
                >
                  {formError}
                </Text>
              ) : null}
            </View>
          ) : null}
          {!medicines.length && !loading && editingId === null ? (
            <View
              style={[
                styles.emptyCard,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.border,
                },
              ]}
            >
              <Glyph
                name="medicine"
                color={domainColors.medication.primary}
                size={32}
              />
              <Text style={[styles.section, { color: colors.text }]}>
                Chưa lưu thuốc nào
              </Text>
              <Text style={[styles.body, { color: colors.textSecondary }]}>
                Thêm thuốc để theo dõi số lượng và hạn dùng. Lịch uống thuốc
                được quản lý riêng theo hồ sơ đang chăm sóc.
              </Text>
              <Button
                label="Thêm thuốc vào tủ"
                colors={colors}
                onPress={() => {
                  setDraft(emptyDraft());
                  setEditingId('new');
                  setFormError(null);
                  setError(null);
                }}
                disabled={busy}
                primary
              />
            </View>
          ) : null}
          {medicines.map(item => (
            <View
              key={item.id}
              style={[
                styles.card,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.border,
                },
              ]}
            >
              <Text style={[styles.section, { color: colors.text }]}>
                {item.medicineName}
              </Text>
              <Text style={[styles.body, { color: colors.textSecondary }]}>
                {item.quantity} {item.unit || 'đơn vị'} · Hạn dùng:{' '}
                {item.expiryDate
                  ? displayIsoDate(item.expiryDate)
                  : 'Chưa cập nhật'}
              </Text>
              {item.isExpired || item.isExpiring || item.isLowStock ? (
                <Text style={[styles.body, { color: colors.error }]}>
                  {item.isExpired
                    ? 'Đã hết hạn'
                    : item.isExpiring
                    ? 'Sắp hết hạn'
                    : 'Sắp hết thuốc'}
                </Text>
              ) : null}
              {item.notes ? (
                <Text style={[styles.body, { color: colors.textSecondary }]}>
                  {item.notes}
                </Text>
              ) : null}
              <View style={styles.row}>
                <Button
                  label={`Sửa ${item.medicineName}`}
                  text="Sửa"
                  colors={colors}
                  onPress={() => {
                    setEditingId(item.id);
                    setFormError(null);
                    setDraft({
                      name: item.medicineName,
                      quantity: String(item.quantity),
                      unit: item.unit || '',
                      expiryDate: item.expiryDate
                        ? displayIsoDate(item.expiryDate)
                        : '',
                      notes: item.notes || '',
                    });
                  }}
                  disabled={busy}
                />
                <Button
                  label={`Xóa ${item.medicineName}`}
                  text="Xóa"
                  colors={colors}
                  onPress={() => remove(item)}
                  disabled={busy}
                />
              </View>
            </View>
          ))}
          {hasMore ? (
            <Button
              label="Tải thêm thuốc trong tủ"
              colors={colors}
              onPress={loadMore}
              disabled={loading}
            />
          ) : null}
        </>
      ) : null}
    </ScrollView>
  );
}

function Field({
  label,
  value,
  onChangeText,
  colors,
  keyboardType,
}: {
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  colors: MediCareColors;
  keyboardType?: 'decimal-pad';
}) {
  return (
    <View style={styles.stack}>
      <Text style={[styles.label, { color: colors.text }]}>{label}</Text>
      <TextInput
        accessibilityLabel={label}
        value={value}
        onChangeText={onChangeText}
        keyboardType={keyboardType}
        style={[
          styles.input,
          { color: colors.text, borderColor: colors.border },
        ]}
      />
    </View>
  );
}
function Button({
  label,
  text,
  colors,
  onPress,
  disabled = false,
  primary = false,
}: {
  label: string;
  /** Shorter visible text when the spoken label repeats long data. */
  text?: string;
  colors: MediCareColors;
  onPress: () => void;
  disabled?: boolean;
  primary?: boolean;
}) {
  const background = { backgroundColor: colors.primary };
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      style={[
        styles.button,
        { borderColor: colors.primary },
        primary && background,
        disabled && styles.disabled,
      ]}
    >
      <Text
        style={[
          styles.label,
          { color: primary ? colors.onPrimary : colors.primary },
        ]}
      >
        {text ?? label}
      </Text>
    </Pressable>
  );
}
function messageOf(cause: unknown, fallback: string) {
  return cause instanceof ApiError ? cause.message : fallback;
}
const styles = StyleSheet.create({
  content: {
    flexGrow: 1,
    padding: spacing.lg,
    paddingBottom: spacing.xl,
    gap: spacing.md,
  },
  title: typography.headline,
  section: typography.section,
  body: typography.bodySmall,
  label: typography.label,
  stack: { gap: spacing.xs },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  backLink: {
    minHeight: 48,
    alignSelf: 'flex-start',
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
  },
  heading: { flexDirection: 'row', alignItems: 'center', gap: spacing.md },
  headingIcon: {
    width: 52,
    height: 52,
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  headingText: { flex: 1, gap: spacing.xxs },
  scheduleLink: {
    minHeight: 64,
    borderRadius: radius.sm,
    borderWidth: StyleSheet.hairlineWidth,
    borderLeftWidth: 4,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  sectionHeader: {
    flexDirection: 'row',
    alignItems: 'baseline',
    justifyContent: 'space-between',
    gap: spacing.sm,
    marginTop: spacing.sm,
  },
  emptyCard: {
    borderRadius: radius.sm,
    borderWidth: StyleSheet.hairlineWidth,
    padding: spacing.md,
    gap: spacing.sm,
  },
  form: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
  card: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
  input: {
    ...typography.body,
    borderWidth: 1,
    borderRadius: radius.sm,
    minHeight: 48,
    paddingHorizontal: spacing.sm,
  },
  button: {
    minHeight: 48,
    alignSelf: 'flex-start',
    justifyContent: 'center',
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
  },
  disabled: { opacity: 0.5 },
});
