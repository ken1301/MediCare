import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Alert,
  ActivityIndicator,
  Keyboard,
  KeyboardAvoidingView,
  type LayoutChangeEvent,
  Modal,
  Pressable,
  Platform,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
  type ScrollViewInstance,
} from 'react-native';
import {
  completeMedication,
  createMedication,
  deleteMedication,
  getMedications,
  getTodayMedicationLogs,
  getMedicationLog,
  updateMedication,
  type MedicationCreateRequest,
  type MedicationFrequency,
  type Medication,
  type MedicationLog,
  type MedicineUnit,
} from '../api/medication';
import { ApiError } from '../api/http';
import { PickerShortcut } from '../components/PickerShortcut';
import { CareContextBanner } from '../components/CareContextBanner';
import { DoseNoticeBar, DoseRow } from '../components/DoseRow';
import {
  displayIsoDate,
  maskDisplayDate,
  parseDisplayDate,
  todayLocalIsoDate,
} from './localCalendarDate';
import {
  dosePeriod,
  doseText,
  isDoseDue,
  isDoseLate,
  medicineUnitLabel,
} from './medicationDose';
import { isMedicationInUse } from './healthOverview';
import { useDoseCheckIn } from './useDoseCheckIn';
import { Glyph } from '../ui/Glyph';
import {
  cardSurface,
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { ScreenHeader } from '../components/ScreenHeader';

export function MedicationScreen({
  colors,
  accessToken,
  profileId,
  familyId,
  profileName,
  familyName,
  canEdit = true,
  onBack,
  onOpenOcr,
  notificationLogId,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId?: number | null;
  familyId?: number | null;
  profileName?: string;
  familyName?: string;
  canEdit?: boolean;
  onBack?: () => void;
  onOpenOcr?: () => void;
  notificationLogId?: number;
}) {
  const [medications, setMedications] = useState<Medication[]>([]);
  const [linkedLog, setLinkedLog] = useState<MedicationLog | null>(null);
  const [logs, setLogs] = useState<MedicationLog[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [isEditorOpen, setEditorOpen] = useState(false);
  const [editingMedication, setEditingMedication] = useState<Medication | null>(
    null,
  );
  const [draft, setDraft] = useState<MedicationCreateRequest>(() =>
    emptyDraft(),
  );
  const [showDetails, setShowDetails] = useState(false);
  const [isSaving, setSaving] = useState(false);
  const doses = useDoseCheckIn({ accessToken, profileId, familyId });
  const { forgetSaved } = doses;
  const [actionKey, setActionKey] = useState<string | null>(null);
  const [hasMoreMedications, setHasMoreMedications] = useState(false);
  const [loadingMoreMedications, setLoadingMoreMedications] = useState(false);
  const medicationPageRef = useRef(0);
  const loadGeneration = useRef(0);
  const notificationTargetScroll = useRef<number | null>(null);
  const context = useRef({ accessToken, profileId, familyId, canEdit });
  context.current = { accessToken, profileId, familyId, canEdit };
  const scrollRef = useRef<ScrollViewInstance>(null);
  const { width, fontScale } = useWindowDimensions();
  const compactHeader = width <= 380 || fontScale >= 1.5;

  useEffect(() => {
    notificationTargetScroll.current = null;
  }, [notificationLogId]);

  const load = useCallback(async () => {
    const generation = ++loadGeneration.current;
    setLinkedLog(null);
    if (!profileId) {
      setMedications([]);
      setHasMoreMedications(false);
      setLogs([]);
      setError(null);
      setLoading(false);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const [medicationPage, today] = await Promise.all([
        getMedications(accessToken, profileId, familyId),
        getTodayMedicationLogs(accessToken, profileId, familyId),
      ]);
      if (loadGeneration.current !== generation) return;
      if (
        notificationLogId &&
        !today.some(item => item.id === notificationLogId)
      ) {
        try {
          const linked = await getMedicationLog(
            accessToken,
            profileId,
            notificationLogId,
            familyId,
          );
          if (generation !== loadGeneration.current) return;
          if (
            linked?.id === notificationLogId &&
            linked.healthProfileId === profileId
          ) {
            setLinkedLog(linked);
          }
        } catch (cause) {
          if (generation !== loadGeneration.current) return;
          if (
            cause instanceof ApiError &&
            (cause.status === 401 || cause.status === 403)
          )
            throw cause;
          // The linked dose can be gone while today's list remains usable.
        }
      }
      medicationPageRef.current = 0;
      setHasMoreMedications(medicationPage.last === false);
      setMedications(
        medicationPage.content.filter(
          medication => medication.healthProfileId === profileId,
        ),
      );
      setLogs(today);
      forgetSaved();
    } catch (requestError) {
      if (loadGeneration.current !== generation) return;
      setHasMoreMedications(false);
      setLogs([]);
      setMedications([]);
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải lịch thuốc.',
      );
    } finally {
      if (loadGeneration.current === generation) setLoading(false);
    }
  }, [accessToken, profileId, familyId, notificationLogId, forgetSaved]);

  async function loadMoreMedications() {
    if (!profileId || !hasMoreMedications || loadingMoreMedications) return;
    const requestContext = { accessToken, profileId, familyId, canEdit };
    const generation = loadGeneration.current;
    const nextPage = medicationPageRef.current + 1;
    setLoadingMoreMedications(true);
    try {
      const page = await getMedications(
        accessToken,
        profileId,
        familyId,
        nextPage,
      );
      if (
        generation !== loadGeneration.current ||
        !isCurrentContext(requestContext)
      )
        return;
      medicationPageRef.current = nextPage;
      setHasMoreMedications(page.last === false);
      setMedications(current => [
        ...current,
        ...page.content.filter(
          item =>
            item.healthProfileId === profileId &&
            !current.some(existing => existing.id === item.id),
        ),
      ]);
    } catch (requestError) {
      if (isCurrentContext(requestContext))
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : 'Không thể tải thêm đơn thuốc.',
        );
    } finally {
      if (isCurrentContext(requestContext)) setLoadingMoreMedications(false);
    }
  }

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    setActionKey(null);
    setSaving(false);
    setEditorOpen(false);
    setEditingMedication(null);
  }, [accessToken, profileId, familyId, canEdit]);

  function isCurrentContext(requestContext: typeof context.current) {
    return (
      context.current.accessToken === requestContext.accessToken &&
      context.current.profileId === requestContext.profileId &&
      context.current.familyId === requestContext.familyId &&
      context.current.canEdit === requestContext.canEdit
    );
  }

  function scrollToTarget(event: LayoutChangeEvent) {
    if (
      !notificationLogId ||
      notificationTargetScroll.current === notificationLogId
    )
      return;
    notificationTargetScroll.current = notificationLogId;
    const targetY = event.nativeEvent.layout.y;
    requestAnimationFrame(() =>
      scrollRef.current?.scrollTo({
        y: Math.max(0, targetY - spacing.md),
        animated: true,
      }),
    );
  }

  async function runMedicationAction(
    medication: Medication,
    action: 'complete' | 'delete',
  ) {
    if (!canEdit || actionKey !== null) return;
    const requestContext = { accessToken, profileId, familyId, canEdit };
    if (!isCurrentContext(requestContext)) return;
    setActionKey(`medication:${medication.id}`);
    setError(null);
    try {
      if (action === 'complete') {
        await completeMedication(accessToken, medication.id, familyId);
      } else {
        await deleteMedication(accessToken, medication.id, familyId);
      }
      if (!isCurrentContext(requestContext)) return;
      await load();
    } catch (requestError) {
      if (!isCurrentContext(requestContext)) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : action === 'complete'
          ? 'Không thể hoàn tất đơn thuốc.'
          : 'Không thể xóa đơn thuốc.',
      );
      scrollRef.current?.scrollTo({ y: 0, animated: true });
    } finally {
      if (isCurrentContext(requestContext)) setActionKey(null);
    }
  }

  function confirmDelete(medication: Medication) {
    if (!canEdit || actionKey !== null) return;
    Alert.alert('Xóa đơn thuốc?', `Xóa lịch dùng ${medication.medicineName}?`, [
      { text: 'Hủy', style: 'cancel' },
      {
        text: 'Xóa',
        style: 'destructive',
        onPress: () => runMedicationAction(medication, 'delete'),
      },
    ]);
  }

  function openCreate() {
    if (!canEdit) return;
    setEditingMedication(null);
    setDraft(emptyDraft());
    setShowDetails(false);
    setError(null);
    setEditorOpen(true);
    scrollRef.current?.scrollTo({ y: 0, animated: false });
  }

  function openEdit(medication: Medication) {
    if (!canEdit) return;
    setEditingMedication(medication);
    setDraft({
      medicineName: medication.medicineName,
      dosage: medication.dosage,
      doseQuantity: medication.doseQuantity,
      doseUnit: medication.doseUnit as MedicationCreateRequest['doseUnit'],
      frequency: (medication.frequency as MedicationFrequency) || 'ONCE_DAILY',
      timesPerDay: medication.timesPerDay,
      timeSlots: medication.timeSlots,
      startDate: displayIsoDate(medication.startDate || todayLocalIsoDate()),
      endDate: medication.endDate,
      notes: medication.notes,
    });
    setShowDetails(true);
    setError(null);
    setEditorOpen(true);
    scrollRef.current?.scrollTo({ y: 0, animated: false });
  }

  async function saveMedication() {
    if (!canEdit) return;
    const requestContext = { accessToken, profileId, familyId, canEdit };
    if (!isCurrentContext(requestContext)) return;
    if (!profileId || !draft.medicineName.trim()) {
      setError('Vui lòng nhập tên thuốc và ngày bắt đầu.');
      scrollRef.current?.scrollTo({ y: 0, animated: true });
      return;
    }
    const startDate = parseDisplayDate(draft.startDate || '');
    if (!startDate) {
      setShowDetails(true);
      setError('Nhập ngày bắt đầu hợp lệ theo định dạng DD/MM/YYYY.');
      scrollRef.current?.scrollTo({ y: 0, animated: true });
      return;
    }
    // NaN is what an unreadable amount becomes; it must not be saved as "none".
    if (draft.doseQuantity != null && !(draft.doseQuantity > 0)) {
      setError('Số lượng phải là một số lớn hơn 0.');
      scrollRef.current?.scrollTo({ y: 0, animated: true });
      return;
    }
    const timeSlots = (draft.timeSlots || []).filter(Boolean);
    const timeSlotError = validateTimeSlots(draft.frequency, timeSlots);
    if (timeSlotError) {
      setShowDetails(true);
      setError(timeSlotError);
      scrollRef.current?.scrollTo({ y: 0, animated: true });
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const payload = {
        ...draft,
        startDate,
        doseQuantity: draft.doseQuantity ?? undefined,
        doseUnit:
          draft.doseQuantity != null ? draft.doseUnit || 'TABLET' : undefined,
        medicineName: draft.medicineName.trim(),
        dosage: draft.dosage?.trim() || undefined,
        notes: draft.notes?.trim() || undefined,
        timesPerDay: timeSlots.length || undefined,
        timeSlots,
      };
      if (editingMedication) {
        await updateMedication(
          accessToken,
          editingMedication.id,
          payload,
          familyId,
        );
      } else {
        await createMedication(accessToken, profileId, payload, familyId);
      }
      if (!isCurrentContext(requestContext)) return;
      setEditorOpen(false);
      await load();
    } catch (requestError) {
      if (!isCurrentContext(requestContext)) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể lưu đơn thuốc.',
      );
      scrollRef.current?.scrollTo({ y: 0, animated: true });
    } finally {
      if (isCurrentContext(requestContext)) setSaving(false);
    }
  }

  const isScheduleEmpty = logs.length === 0 && medications.length === 0;
  const doseStatus = (log: MedicationLog): string =>
    doses.marks[log.id] ?? log.status;
  const logDose = (log: MedicationLog) =>
    doseText(log) ??
    doseText(medications.find(item => item.id === log.medicationId));
  const periods = groupByPeriod(logs);

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      style={[styles.root, { backgroundColor: colors.background }]}
    >
      <ScreenHeader
        colors={colors}
        title={compactHeader ? 'Lịch thuốc' : 'Lịch uống thuốc'}
        subtitleLines={2}
        subtitle={
          [profileName, familyName, !canEdit && 'Chỉ xem']
            .filter(Boolean)
            .join(' · ') || 'Theo hồ sơ đang xem'
        }
        onBack={onBack}
      />

      <ScrollView
        ref={scrollRef}
        contentContainerStyle={styles.content}
        keyboardDismissMode="on-drag"
        keyboardShouldPersistTaps="handled"
        showsVerticalScrollIndicator={false}
      >
        {canEdit ? null : (
          <CareContextBanner
            colors={colors}
            profileName={profileName}
            familyName={familyName}
            canEdit={canEdit}
          />
        )}
        {error ? (
          <Text
            accessibilityRole="alert"
            style={[styles.error, { color: colors.error }]}
          >
            {error}
          </Text>
        ) : null}
        {!isEditorOpen &&
        linkedLog &&
        linkedLog.id === notificationLogId &&
        !isLoading &&
        !error ? (
          <View
            style={[
              styles.card,
              styles.notificationTargetCard,
              { backgroundColor: colors.surface, borderColor: colors.primary },
            ]}
          >
            <Text
              accessibilityRole="header"
              style={[
                styles.notificationTargetBadge,
                { color: colors.primary },
              ]}
            >
              Từ thông báo · Chỉ xem
            </Text>
            <Text style={[styles.cardTitle, { color: colors.text }]}>
              {linkedLog.medicineName}
            </Text>
            <Text style={[styles.cardText, { color: colors.textSecondary }]}>
              {new Date(linkedLog.scheduledTime).toLocaleDateString('vi-VN')} ·{' '}
              {formatTime(linkedLog.scheduledTime)}
            </Text>
            <Text style={[styles.cardText, { color: colors.textSecondary }]}>
              {linkedLog.status === 'TAKEN'
                ? 'Đã uống'
                : linkedLog.status === 'SKIPPED'
                ? 'Đã bỏ qua'
                : 'Chưa ghi nhận đã uống'}
            </Text>
          </View>
        ) : null}
        {!isEditorOpen &&
        notificationLogId &&
        !linkedLog &&
        profileId &&
        !isLoading &&
        !error &&
        !logs.some(log => log.id === notificationLogId) ? (
          <View
            accessibilityRole="alert"
            style={[
              styles.notificationTargetNotice,
              { borderColor: colors.warning, backgroundColor: colors.surface },
            ]}
          >
            <Text
              style={[styles.notificationTargetTitle, { color: colors.text }]}
            >
              Không tìm thấy liều thuốc này trong lịch hôm nay
            </Text>
            <Text
              style={[
                styles.notificationTargetText,
                { color: colors.textSecondary },
              ]}
            >
              Lịch có thể đã thay đổi kể từ khi gửi thông báo. Tải lại để kiểm
              tra.
            </Text>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Tải lại liều thuốc từ thông báo"
              onPress={load}
              style={styles.notificationTargetRetry}
            >
              <Text
                style={[
                  styles.notificationTargetRetryText,
                  { color: colors.primary },
                ]}
              >
                Tải lại
              </Text>
            </Pressable>
          </View>
        ) : null}
        {profileId && canEdit && !isLoading && !isEditorOpen ? (
          <View
            style={[styles.addActions, fontScale >= 1.3 && styles.addStacked]}
          >
            {onOpenOcr ? (
              <AddAction
                colors={colors}
                icon="scan"
                label="Quét đơn"
                accessibilityLabel="Quét đơn thuốc"
                onPress={onOpenOcr}
              />
            ) : null}
            <AddAction
              colors={colors}
              icon="plus"
              label="Nhập tay"
              accessibilityLabel="Nhập tay lịch uống thuốc"
              outlined={Boolean(onOpenOcr)}
              onPress={openCreate}
            />
          </View>
        ) : null}
        {!profileId ? (
          <Empty
            colors={colors}
            title="Chưa có hồ sơ sức khỏe"
            text="Hoàn tất hồ sơ để bắt đầu theo dõi thuốc."
          />
        ) : isLoading ? (
          <ActivityIndicator color={colors.primary} style={styles.loader} />
        ) : isEditorOpen && canEdit ? (
          <MedicationEditor
            key={editingMedication?.id ?? 'new'}
            colors={colors}
            draft={draft}
            isSaving={isSaving}
            isEditing={Boolean(editingMedication)}
            onCancel={() => setEditorOpen(false)}
            onChange={setDraft}
            onSave={saveMedication}
            showDetails={showDetails}
            onToggleDetails={() => setShowDetails(current => !current)}
          />
        ) : isScheduleEmpty ? (
          <View
            style={[
              styles.emptySchedule,
              {
                backgroundColor: colors.surface,
                borderColor: colors.border,
                borderLeftColor: domainColors.medication.primary,
              },
            ]}
          >
            <Text style={[styles.emptyScheduleTitle, { color: colors.text }]}>
              Chưa có lịch thuốc
            </Text>
            <Text
              style={[styles.emptyScheduleText, { color: colors.textMuted }]}
            >
              {canEdit
                ? 'Quét đơn hoặc nhập tay để theo dõi giờ uống.'
                : 'Chưa có lịch thuốc cho hồ sơ này.'}
            </Text>
          </View>
        ) : (
          <>
            {periods.map(({ period, items }) => {
              const pending = items.filter(
                log => doseStatus(log) === 'PENDING',
              );
              const canTickAll =
                canEdit &&
                pending.length > 1 &&
                pending.every(log => isDoseDue(log.scheduledTime));
              return (
                <View
                  key={period}
                  onLayout={
                    items.some(log => log.id === notificationLogId)
                      ? scrollToTarget
                      : undefined
                  }
                >
                  <Text
                    accessibilityRole="header"
                    style={[styles.sectionTitle, { color: colors.text }]}
                  >
                    {period}
                  </Text>
                  <View style={[styles.group, cardSurface(colors)]}>
                    {items.map((log, index) => {
                      const status = doseStatus(log);
                      return (
                        <DoseRow
                          key={log.id}
                          colors={colors}
                          name={log.medicineName}
                          details={[
                            formatTime(log.scheduledTime),
                            logDose(log) ?? 'Theo liều kê đơn',
                          ]}
                          state={
                            status === 'TAKEN'
                              ? 'taken'
                              : status === 'SKIPPED'
                              ? 'skipped'
                              : isDoseLate(log.scheduledTime)
                              ? 'late'
                              : 'pending'
                          }
                          highlighted={log.id === notificationLogId}
                          showDivider={index < items.length - 1}
                          onToggle={
                            canEdit && status !== 'SKIPPED'
                              ? () =>
                                  doses.mark(
                                    [{ id: log.id, name: log.medicineName }],
                                    status === 'TAKEN' ? 'PENDING' : 'TAKEN',
                                  )
                              : undefined
                          }
                        />
                      );
                    })}
                    {canTickAll ? (
                      <Pressable
                        accessibilityRole="button"
                        accessibilityLabel={`Đánh dấu cả buổi ${period.toLocaleLowerCase(
                          'vi-VN',
                        )} đã uống`}
                        onPress={() =>
                          doses.mark(
                            pending.map(log => ({
                              id: log.id,
                              name: log.medicineName,
                            })),
                            'TAKEN',
                          )
                        }
                        style={({ pressed }) => [
                          styles.tickAll,
                          { borderColor: colors.outline },
                          pressed && styles.pressed,
                        ]}
                      >
                        <Text
                          style={[styles.editText, { color: colors.primary }]}
                        >
                          Đánh dấu cả buổi đã uống
                        </Text>
                      </Pressable>
                    ) : null}
                  </View>
                </View>
              );
            })}
            {medications.length ? (
              <>
                {medicationGroups(medications).map(({ title, items }) => (
                  <React.Fragment key={title}>
                    <Text style={[styles.sectionTitle, { color: colors.text }]}>
                      {title}
                    </Text>
                    {items.map(medication => (
                      <MedicationCard
                        key={medication.id}
                        colors={colors}
                        medication={medication}
                        canEdit={canEdit}
                        onEdit={() => openEdit(medication)}
                        actionKey={actionKey}
                        onComplete={() =>
                          runMedicationAction(medication, 'complete')
                        }
                        onDelete={() => confirmDelete(medication)}
                      />
                    ))}
                  </React.Fragment>
                ))}
                {hasMoreMedications ? (
                  <Pressable
                    accessibilityLabel="Tải thêm đơn thuốc"
                    accessibilityRole="button"
                    disabled={loadingMoreMedications}
                    onPress={loadMoreMedications}
                    style={styles.loadMoreButton}
                  >
                    <Text style={[styles.editText, { color: colors.primary }]}>
                      {loadingMoreMedications
                        ? 'Đang tải…'
                        : 'Tải thêm đơn thuốc'}
                    </Text>
                  </Pressable>
                ) : null}
              </>
            ) : null}
          </>
        )}
      </ScrollView>
      <DoseNoticeBar
        colors={colors}
        notice={doses.notice}
        onUndo={doses.undo}
        onClose={doses.dismissNotice}
      />
    </KeyboardAvoidingView>
  );
}

/** Doses by part of the day, in the order they are taken. */
function groupByPeriod(logs: MedicationLog[]) {
  const groups: { period: string; items: MedicationLog[] }[] = [];
  [...logs]
    .sort((a, b) => a.scheduledTime.localeCompare(b.scheduledTime))
    .forEach(log => {
      const period = dosePeriod(log.scheduledTime);
      const group = groups.find(item => item.period === period);
      if (group) group.items.push(log);
      else groups.push({ period, items: [log] });
    });
  return groups;
}

function AddAction({
  colors,
  icon,
  label,
  accessibilityLabel,
  outlined = false,
  onPress,
}: {
  colors: MediCareColors;
  icon: 'scan' | 'plus';
  label: string;
  accessibilityLabel: string;
  outlined?: boolean;
  onPress: () => void;
}) {
  const color = outlined ? colors.primary : colors.onPrimary;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel}
      onPress={onPress}
      style={({ pressed }) => [
        styles.addAction,
        outlined
          ? { backgroundColor: colors.surface, borderColor: colors.outline }
          : { backgroundColor: colors.primary, borderColor: colors.primary },
        pressed && styles.pressed,
      ]}
    >
      <Glyph name={icon} color={color} size={20} />
      <Text style={[styles.editText, { color }]}>{label}</Text>
    </Pressable>
  );
}

function medicationGroups(medications: Medication[]) {
  return [
    {
      title: 'Đang dùng',
      items: medications.filter(item => isMedicationInUse(item)),
    },
    {
      title: 'Đã dùng xong',
      items: medications.filter(item => !isMedicationInUse(item)),
    },
  ].filter(group => group.items.length > 0);
}

function MedicationCard({
  colors,
  medication,
  canEdit,
  onEdit,
  actionKey,
  onComplete,
  onDelete,
}: {
  colors: MediCareColors;
  medication: Medication;
  canEdit: boolean;
  onEdit: () => void;
  actionKey: string | null;
  onComplete: () => void;
  onDelete: () => void;
}) {
  const active =
    medication.status !== 'COMPLETED' && medication.status !== 'CANCELLED';
  const isBusy = actionKey === `medication:${medication.id}`;
  const [showMore, setShowMore] = useState(false);
  const counted = doseText({ ...medication, dosage: undefined });
  const facts = [
    doseText(medication) ?? 'Chưa có liều dùng',
    medicationFrequencyLabel(medication.frequency),
    (medication.timeSlots || []).join(', '),
  ].filter(Boolean);
  return (
    <View style={[styles.medicine, cardSurface(colors)]}>
      <View style={styles.medicineHeader}>
        <View style={styles.medicineText}>
          <Text style={[styles.medicineName, { color: colors.text }]}>
            {medication.medicineName}
          </Text>
          <Text style={[styles.medicineMeta, { color: colors.textSecondary }]}>
            {facts.join(' · ')}
          </Text>
        </View>
        {canEdit && active ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={`Chỉnh sửa ${medication.medicineName}`}
            disabled={actionKey !== null}
            onPress={onEdit}
            style={({ pressed }) => [
              styles.editButton,
              pressed && styles.pressed,
              actionKey !== null && styles.disabled,
            ]}
          >
            <Text style={[styles.editText, { color: colors.primary }]}>
              Sửa
            </Text>
          </Pressable>
        ) : null}
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`${
            canEdit ? 'Thêm lựa chọn cho' : 'Xem chi tiết'
          } ${medication.medicineName}`}
          accessibilityState={{ expanded: showMore }}
          onPress={() => setShowMore(current => !current)}
          style={({ pressed }) => [
            styles.moreButton,
            pressed && styles.pressed,
          ]}
        >
          <Glyph name="more" color={colors.textSecondary} size={22} />
        </Pressable>
      </View>
      {showMore ? (
        <Text style={[styles.medicineMeta, { color: colors.textSecondary }]}>
          {[
            `Bắt đầu từ ${displayIsoDate(medication.startDate || '')}`,
            medication.endDate && `đến ${displayIsoDate(medication.endDate)}`,
            counted && counted !== doseText(medication) && `mỗi lần ${counted}`,
            medication.notes?.trim(),
          ]
            .filter(Boolean)
            .join(' · ')}
        </Text>
      ) : null}
      {showMore && canEdit ? (
        <View style={styles.medicationActions}>
          {active ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={`Hoàn tất ${medication.medicineName}`}
              disabled={actionKey !== null}
              onPress={onComplete}
              style={({ pressed }) => [
                styles.editButton,
                pressed && styles.pressed,
                actionKey !== null && styles.disabled,
              ]}
            >
              {isBusy ? (
                <ActivityIndicator color={colors.primary} />
              ) : (
                <Text style={[styles.editText, { color: colors.primary }]}>
                  Hoàn tất
                </Text>
              )}
            </Pressable>
          ) : null}
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={`Xóa ${medication.medicineName}`}
            disabled={actionKey !== null}
            onPress={onDelete}
            style={({ pressed }) => [
              styles.editButton,
              pressed && styles.pressed,
              actionKey !== null && styles.disabled,
            ]}
          >
            <Text style={[styles.editText, { color: colors.error }]}>Xóa</Text>
          </Pressable>
        </View>
      ) : null}
    </View>
  );
}

function MedicationEditor({
  colors,
  draft,
  isSaving,
  isEditing,
  onCancel,
  onChange,
  onSave,
  showDetails,
  onToggleDetails,
}: {
  colors: MediCareColors;
  draft: MedicationCreateRequest;
  isSaving: boolean;
  isEditing: boolean;
  onCancel: () => void;
  onChange: React.Dispatch<React.SetStateAction<MedicationCreateRequest>>;
  onSave: () => void;
  showDetails: boolean;
  onToggleDetails: () => void;
}) {
  const { fontScale } = useWindowDimensions();
  const stacked = fontScale >= 1.3;
  const [quantityText, setQuantityText] = useState(() =>
    draft.doseQuantity == null
      ? ''
      : String(draft.doseQuantity).replace('.', ','),
  );
  const [keyboardVisible, setKeyboardVisible] = useState(false);
  const [isUnitPickerOpen, setUnitPickerOpen] = useState(false);
  const [timeSlotText, setTimeSlotText] = useState(() =>
    (draft.timeSlots || []).join(', '),
  );
  function selectFrequency(frequency: MedicationFrequency) {
    const expected = fixedTimeSlotCount(frequency);
    const current = parseTimeSlots(timeSlotText);
    const timeSlots =
      expected != null && current.length !== expected
        ? defaultTimeSlots(frequency)
        : current;
    setTimeSlotText(timeSlots.join(', '));
    onChange(previous => ({ ...previous, frequency, timeSlots }));
  }
  useEffect(() => {
    const showSubscription = Keyboard.addListener('keyboardDidShow', () =>
      setKeyboardVisible(true),
    );
    const hideSubscription = Keyboard.addListener('keyboardDidHide', () =>
      setKeyboardVisible(false),
    );
    return () => {
      showSubscription.remove();
      hideSubscription.remove();
    };
  }, []);
  const frequencies: MedicationFrequency[] = [
    'ONCE_DAILY',
    'TWICE_DAILY',
    'THREE_TIMES_DAILY',
    'AS_NEEDED',
  ];
  return (
    <View style={[styles.editor, cardSurface(colors)]}>
      <View style={styles.editorHeader}>
        <Text style={[styles.editorTitle, { color: colors.text }]}>
          {isEditing ? 'Chỉnh sửa lịch uống thuốc' : 'Tạo lịch uống thuốc'}
        </Text>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Đóng"
          onPress={onCancel}
          style={styles.closeButton}
        >
          <Text style={[styles.closeText, { color: colors.textSecondary }]}>
            ×
          </Text>
        </Pressable>
      </View>
      <EditorField
        colors={colors}
        label="Tên thuốc *"
        value={draft.medicineName}
        onChangeText={value =>
          onChange(current => ({ ...current, medicineName: value }))
        }
      />
      <View style={[styles.editorRow, stacked && styles.editorRowStacked]}>
        <View style={[styles.editorHalf, stacked && styles.editorHalfStacked]}>
          <EditorField
            colors={colors}
            label="Số lượng"
            keyboardType="decimal-pad"
            value={quantityText}
            onChangeText={value => {
              setQuantityText(value);
              onChange(current => ({
                ...current,
                doseQuantity: parseQuantity(value),
              }));
            }}
          />
        </View>
        <View style={[styles.editorHalf, stacked && styles.editorHalfStacked]}>
          <Text style={[styles.editorLabel, { color: colors.textSecondary }]}>
            Đơn vị liều
          </Text>
          <Pressable
            accessibilityLabel={`Chọn đơn vị liều, hiện tại ${medicineUnitLabel(
              draft.doseUnit || 'TABLET',
            )}`}
            accessibilityRole="button"
            onPress={() => setUnitPickerOpen(true)}
            style={({ pressed }) => [
              styles.unitButton,
              {
                backgroundColor: colors.background,
                borderColor: colors.outline,
              },
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.unitButtonText, { color: colors.text }]}>
              {medicineUnitLabel(draft.doseUnit || 'TABLET')}
            </Text>
            <Glyph name="chevronDown" color={colors.textSecondary} size={18} />
          </Pressable>
        </View>
      </View>
      <Text style={[styles.editorLabel, { color: colors.textSecondary }]}>
        Tần suất
      </Text>
      <View style={styles.frequencyRow}>
        {frequencies.map(frequency => (
          <Pressable
            key={frequency}
            accessibilityLabel={`Tần suất ${frequencyLabel(frequency)}`}
            accessibilityRole="radio"
            accessibilityState={{ selected: draft.frequency === frequency }}
            onPress={() => selectFrequency(frequency)}
            style={[
              styles.frequency,
              {
                backgroundColor:
                  draft.frequency === frequency
                    ? colors.primary
                    : colors.surfaceLow,
                borderColor:
                  draft.frequency === frequency
                    ? colors.primary
                    : colors.outline,
              },
            ]}
          >
            <Text
              style={[
                styles.frequencyText,
                {
                  color:
                    draft.frequency === frequency
                      ? colors.onPrimary
                      : colors.textSecondary,
                },
              ]}
            >
              {frequencyLabel(frequency)}
            </Text>
          </Pressable>
        ))}
      </View>
      {showDetails ? null : (
        <Text style={[styles.unitHint, { color: colors.textSecondary }]}>
          {[
            draft.timeSlots?.length
              ? `Uống lúc ${draft.timeSlots.join(', ')}`
              : 'Không đặt giờ',
            `từ ${draft.startDate}`,
          ].join(' · ')}
        </Text>
      )}
      <Pressable
        accessibilityLabel={showDetails ? 'Ẩn chi tiết' : 'Thêm chi tiết'}
        accessibilityRole="button"
        accessibilityState={{ expanded: showDetails }}
        onPress={onToggleDetails}
        style={({ pressed }) => [
          styles.detailsToggle,
          pressed && styles.pressed,
        ]}
      >
        <Text style={[styles.editText, { color: colors.primary }]}>
          {showDetails ? 'Ẩn chi tiết' : 'Thêm chi tiết'}
        </Text>
      </Pressable>
      {showDetails ? (
        <>
          <EditorField
            colors={colors}
            label="Giờ uống (cách nhau bằng dấu phẩy)"
            value={timeSlotText}
            onChangeText={value => {
              setTimeSlotText(value);
              onChange(current => ({
                ...current,
                timeSlots: parseTimeSlots(value),
              }));
            }}
          />
          <PickerShortcut
            colors={colors}
            label="Ngày bắt đầu *"
            mode="date"
            format="display-date"
            value={draft.startDate}
            onChange={startDate =>
              onChange(current => ({ ...current, startDate }))
            }
            onChangeText={startDate =>
              onChange(current => ({
                ...current,
                startDate: maskDisplayDate(startDate, current.startDate || ''),
              }))
            }
            placeholder="DD/MM/YYYY"
            keyboardType="numeric"
            maxLength={10}
          />
          <EditorField
            colors={colors}
            label="Liều ghi bằng chữ"
            value={draft.dosage || ''}
            onChangeText={value =>
              onChange(current => ({ ...current, dosage: value }))
            }
          />
          <EditorField
            colors={colors}
            label="Ghi chú"
            keyboardVisible={keyboardVisible}
            multiline
            value={draft.notes || ''}
            onChangeText={value =>
              onChange(current => ({ ...current, notes: value }))
            }
          />
        </>
      ) : null}
      <View style={styles.editorActions}>
        <Pressable
          accessibilityLabel="Hủy chỉnh sửa thuốc"
          accessibilityRole="button"
          onPress={onCancel}
          style={[styles.cancelButton, { borderColor: colors.outline }]}
        >
          <Text style={[styles.cancelText, { color: colors.textSecondary }]}>
            Hủy
          </Text>
        </Pressable>
        <Pressable
          accessibilityLabel="Lưu thuốc"
          accessibilityRole="button"
          disabled={isSaving}
          onPress={onSave}
          style={[
            styles.saveButton,
            { backgroundColor: colors.primary },
            isSaving && styles.disabled,
          ]}
        >
          {isSaving ? (
            <ActivityIndicator color={colors.onPrimary} />
          ) : (
            <Text style={[styles.saveText, { color: colors.onPrimary }]}>
              Lưu
            </Text>
          )}
        </Pressable>
      </View>
      <MedicineUnitPicker
        colors={colors}
        selectedUnit={draft.doseUnit || 'TABLET'}
        visible={isUnitPickerOpen}
        onClose={() => setUnitPickerOpen(false)}
        onSelect={doseUnit => {
          onChange(current => ({ ...current, doseUnit }));
          setUnitPickerOpen(false);
        }}
      />
    </View>
  );
}

function MedicineUnitPicker({
  colors,
  selectedUnit,
  visible,
  onClose,
  onSelect,
}: {
  colors: MediCareColors;
  selectedUnit: MedicineUnit;
  visible: boolean;
  onClose: () => void;
  onSelect: (unit: MedicineUnit) => void;
}) {
  const units: MedicineUnit[] = [
    'TABLET',
    'CAPSULE',
    'ML',
    'MG',
    'G',
    'DROP',
    'PUFF',
    'SACHET',
    'PIECE',
    'VIAL',
    'AMPOULE',
    'TUBE',
    'SPRAY',
    'PATCH',
    'BOTTLE',
    'DOSE',
    'OTHER',
  ];

  return (
    <Modal
      animationType="slide"
      onRequestClose={onClose}
      transparent
      visible={visible}
    >
      <View style={styles.unitModalBackdrop}>
        <View
          accessibilityViewIsModal
          style={[styles.unitModal, { backgroundColor: colors.surface }]}
        >
          <View style={styles.unitModalHeader}>
            <Text style={[styles.editorTitle, { color: colors.text }]}>
              Chọn đơn vị liều
            </Text>
            <Pressable
              accessibilityLabel="Đóng danh sách đơn vị liều"
              accessibilityRole="button"
              onPress={onClose}
              style={styles.closeButton}
            >
              <Text style={[styles.closeText, { color: colors.textSecondary }]}>
                ×
              </Text>
            </Pressable>
          </View>
          <ScrollView keyboardShouldPersistTaps="handled">
            {units.map(unit => (
              <Pressable
                accessibilityLabel={medicineUnitLabel(unit)}
                key={unit}
                accessibilityRole="radio"
                accessibilityState={{ selected: selectedUnit === unit }}
                onPress={() => onSelect(unit)}
                style={[
                  styles.unitOption,
                  {
                    backgroundColor:
                      selectedUnit === unit
                        ? colors.primarySoft
                        : colors.surface,
                    borderColor: colors.outline,
                  },
                ]}
              >
                <Text style={[styles.unitOptionText, { color: colors.text }]}>
                  {medicineUnitLabel(unit)}
                </Text>
                {selectedUnit === unit ? (
                  <Glyph name="check" color={colors.primary} size={20} />
                ) : null}
              </Pressable>
            ))}
          </ScrollView>
        </View>
      </View>
    </Modal>
  );
}

function EditorField({
  colors,
  label,
  value,
  onChangeText,
  keyboardType,
  multiline,
  keyboardVisible = false,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  keyboardType?: 'default' | 'decimal-pad';
  multiline?: boolean;
  keyboardVisible?: boolean;
}) {
  return (
    <View style={styles.editorField}>
      <View style={styles.editorFieldLabelRow}>
        <Text style={[styles.editorLabel, { color: colors.textSecondary }]}>
          {label}
        </Text>
        {keyboardVisible ? (
          <Pressable
            accessibilityLabel="Ẩn bàn phím"
            accessibilityRole="button"
            onPress={Keyboard.dismiss}
            style={styles.keyboardDismissButton}
          >
            <Text
              style={[styles.keyboardDismissText, { color: colors.primary }]}
            >
              Ẩn bàn phím
            </Text>
          </Pressable>
        ) : null}
      </View>
      <TextInput
        accessibilityLabel={label}
        keyboardType={keyboardType}
        multiline={multiline}
        onChangeText={onChangeText}
        placeholderTextColor={colors.textMuted}
        style={[
          styles.editorInput,
          {
            backgroundColor: colors.background,
            borderColor: colors.outline,
            color: colors.text,
          },
          multiline && styles.editorMultiline,
        ]}
        value={value}
      />
    </View>
  );
}

function emptyDraft(): MedicationCreateRequest {
  return {
    medicineName: '',
    doseUnit: 'TABLET',
    frequency: 'ONCE_DAILY',
    timesPerDay: 1,
    timeSlots: ['08:00'],
    startDate: displayIsoDate(todayLocalIsoDate()),
  };
}

/** Reads "2,5" as well as "2.5"; NaN when it is not a number. */
function parseQuantity(value: string) {
  const trimmed = value.trim();
  return trimmed ? Number(trimmed.replace(',', '.')) : undefined;
}

function parseTimeSlots(value: string) {
  return value
    .split(',')
    .map(item => item.trim())
    .filter(Boolean);
}

function fixedTimeSlotCount(frequency?: MedicationFrequency) {
  switch (frequency) {
    case 'ONCE_DAILY':
      return 1;
    case 'TWICE_DAILY':
      return 2;
    case 'THREE_TIMES_DAILY':
      return 3;
    default:
      return null;
  }
}

function defaultTimeSlots(frequency: MedicationFrequency) {
  switch (frequency) {
    case 'TWICE_DAILY':
      return ['08:00', '20:00'];
    case 'THREE_TIMES_DAILY':
      return ['08:00', '13:00', '20:00'];
    case 'AS_NEEDED':
      return [];
    default:
      return ['08:00'];
  }
}

function validateTimeSlots(
  frequency: MedicationFrequency | undefined,
  timeSlots: string[],
) {
  if (timeSlots.some(slot => !/^([01]\d|2[0-3]):[0-5]\d$/.test(slot))) {
    return 'Nhập giờ uống theo dạng HH:mm, ví dụ 08:00, 20:00.';
  }
  const expected = fixedTimeSlotCount(frequency);
  if (expected != null && timeSlots.length !== expected) {
    return `Tần suất ${frequencyLabel(
      frequency || 'ONCE_DAILY',
    )} cần đúng ${expected} giờ uống.`;
  }
  return null;
}

function frequencyLabel(frequency: MedicationFrequency) {
  switch (frequency) {
    case 'TWICE_DAILY':
      return '2 lần/ngày';
    case 'THREE_TIMES_DAILY':
      return '3 lần/ngày';
    case 'AS_NEEDED':
      return 'Khi cần';
    default:
      return '1 lần/ngày';
  }
}

function medicationFrequencyLabel(frequency?: string) {
  switch (frequency) {
    case 'ONCE_DAILY':
    case 'TWICE_DAILY':
    case 'THREE_TIMES_DAILY':
    case 'AS_NEEDED':
      return frequencyLabel(frequency);
    default:
      return frequency || 'Theo lịch';
  }
}

function Empty({
  colors,
  title,
  text,
}: {
  colors: MediCareColors;
  title: string;
  text: string;
}) {
  return (
    <View style={[styles.empty, cardSurface(colors)]}>
      <Text style={[styles.emptyTitle, { color: colors.text }]}>{title}</Text>
      <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
        {text}
      </Text>
    </View>
  );
}
function formatTime(value: string) {
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? value
    : date.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: {
    paddingHorizontal: spacing.md,
    paddingTop: spacing.sm,
    paddingBottom: spacing.xxl,
    gap: spacing.md,
  },
  error: typography.bodySmall,
  notificationTargetNotice: {
    borderWidth: 1,
    borderLeftWidth: 4,
    borderRadius: radius.sm,
    padding: spacing.md,
    gap: spacing.xs,
  },
  notificationTargetTitle: typography.label,
  notificationTargetText: typography.bodySmall,
  notificationTargetRetry: {
    minHeight: 44,
    alignSelf: 'flex-start',
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
  },
  notificationTargetRetryText: typography.label,
  notificationTargetBadge: { ...typography.label, alignSelf: 'flex-start' },
  loader: { marginVertical: spacing.xxl },
  sectionTitle: { ...typography.section, marginBottom: spacing.xs },
  emptySchedule: {
    borderRadius: radius.sm,
    borderWidth: StyleSheet.hairlineWidth,
    borderLeftWidth: 4,
    padding: spacing.md,
    alignItems: 'flex-start',
    gap: spacing.xs,
  },
  emptyScheduleTitle: typography.title,
  emptyScheduleText: { ...typography.bodySmall },
  card: {
    minHeight: 88,
    borderRadius: radius.md,
    borderWidth: StyleSheet.hairlineWidth,
    padding: spacing.md,
    gap: spacing.sm,
  },
  notificationTargetCard: { borderWidth: 2 },
  addActions: { flexDirection: 'row', gap: spacing.xs },
  addStacked: { flexDirection: 'column' },
  addAction: {
    flexGrow: 1,
    minHeight: 52,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
  },
  group: {
    borderRadius: radius.card,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xxs,
  },
  tickAll: {
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
    borderRadius: radius.md,
    marginVertical: spacing.xs,
    paddingHorizontal: spacing.sm,
  },
  medicine: {
    borderRadius: radius.card,
    paddingLeft: spacing.md,
    paddingRight: spacing.xxs,
    paddingVertical: spacing.xs,
  },
  medicineHeader: { flexDirection: 'row', alignItems: 'center' },
  medicineText: { flex: 1, minWidth: 0 },
  medicineName: { ...typography.label, fontSize: 16, lineHeight: 23 },
  medicineMeta: typography.bodySmall,
  moreButton: {
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  detailsToggle: { minHeight: 48, justifyContent: 'center' },
  cardTitle: { ...typography.section, flex: 1 },
  cardText: typography.body,
  empty: { borderRadius: radius.md, padding: spacing.lg },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, marginTop: spacing.xs },
  pressed: { opacity: 0.78 },
  editButton: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  medicationActions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.xs,
  },
  loadMoreButton: {
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  editText: typography.label,
  editor: { borderRadius: radius.lg, padding: spacing.md, gap: spacing.sm },
  editorHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  editorTitle: typography.title,
  closeButton: {
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  closeText: { fontSize: 28, lineHeight: 32 },
  editorField: { gap: spacing.xs },
  editorFieldLabelRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  keyboardDismissButton: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
  },
  keyboardDismissText: typography.bodySmall,
  unitButton: {
    minHeight: 48,
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.sm,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  unitButtonText: typography.label,
  unitHint: typography.bodySmall,
  unitModalBackdrop: {
    flex: 1,
    justifyContent: 'flex-end',
    backgroundColor: 'rgba(12, 25, 38, 0.42)',
  },
  unitModal: {
    maxHeight: '78%',
    borderTopLeftRadius: radius.lg,
    borderTopRightRadius: radius.lg,
    padding: spacing.md,
    gap: spacing.sm,
  },
  unitModalHeader: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  unitOption: {
    minHeight: 52,
    borderBottomWidth: StyleSheet.hairlineWidth,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: spacing.sm,
  },
  unitOptionText: typography.body,
  editorLabel: typography.label,
  editorInput: {
    minHeight: 48,
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.sm,
    fontSize: 16,
  },
  editorMultiline: {
    minHeight: 82,
    textAlignVertical: 'top',
    paddingTop: spacing.sm,
  },
  editorRow: { flexDirection: 'row', gap: spacing.sm },
  editorRowStacked: { flexDirection: 'column' },
  editorHalf: { flexGrow: 1, flexBasis: 0, gap: spacing.xs },
  editorHalfStacked: { flexBasis: 'auto' },
  frequencyRow: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  frequency: {
    borderRadius: radius.pill,
    borderWidth: 1,
    paddingHorizontal: spacing.sm,
    minHeight: 48,
    justifyContent: 'center',
    paddingVertical: spacing.sm,
  },
  frequencyText: typography.bodySmall,
  editorActions: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    gap: spacing.sm,
    marginTop: spacing.sm,
  },
  cancelButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    borderWidth: 1,
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  cancelText: typography.label,
  saveButton: {
    minHeight: 48,
    minWidth: 90,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  saveText: typography.label,
  disabled: { opacity: 0.65 },
});
