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
  checkInMedication,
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
import {
  displayIsoDate,
  maskDisplayDate,
  parseDisplayDate,
  todayLocalIsoDate,
} from './localCalendarDate';
import { Glyph } from '../ui/Glyph';
import { IconTile } from '../ui/IconTile';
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
  const [isSaving, setSaving] = useState(false);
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
  }, [accessToken, profileId, familyId, notificationLogId]);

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

  async function checkIn(log: MedicationLog) {
    if (!canEdit || actionKey !== null) return;
    const requestContext = { accessToken, profileId, familyId, canEdit };
    if (!isCurrentContext(requestContext)) return;
    setActionKey(`log:${log.id}`);
    try {
      await checkInMedication(accessToken, log.id, 'TAKEN', familyId);
      if (!isCurrentContext(requestContext)) return;
      setLogs(current =>
        current.map(item =>
          item.id === log.id
            ? { ...item, status: 'TAKEN', takenTime: new Date().toISOString() }
            : item,
        ),
      );
    } catch (requestError) {
      if (!isCurrentContext(requestContext)) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể cập nhật lịch thuốc.',
      );
      scrollRef.current?.scrollTo({ y: 0, animated: true });
    } finally {
      if (isCurrentContext(requestContext)) setActionKey(null);
    }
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
      setError('Nhập ngày bắt đầu hợp lệ theo định dạng DD/MM/YYYY.');
      scrollRef.current?.scrollTo({ y: 0, animated: true });
      return;
    }
    if (draft.doseQuantity != null && draft.doseQuantity <= 0) {
      setError('Số lượng liều phải lớn hơn 0.');
      scrollRef.current?.scrollTo({ y: 0, animated: true });
      return;
    }
    const timeSlots = (draft.timeSlots || []).filter(Boolean);
    const timeSlotError = validateTimeSlots(draft.frequency, timeSlots);
    if (timeSlotError) {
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

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      style={[styles.root, { backgroundColor: colors.background }]}
    >
      <ScreenHeader
        colors={colors}
        title={compactHeader ? 'Lịch thuốc' : 'Lịch uống thuốc'}
        subtitleLines={notificationLogId ? 2 : undefined}
        subtitle={
          notificationLogId && profileName
            ? [profileName, familyName, !canEdit && 'Chỉ xem']
                .filter(Boolean)
                .join(' · ')
            : compactHeader
            ? 'Theo hồ sơ đang xem'
            : 'Liều dùng và giờ uống theo hồ sơ đang xem'
        }
        onBack={onBack}
        right={
          profileId &&
          canEdit &&
          !isLoading &&
          !isEditorOpen &&
          !isScheduleEmpty ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Tạo lịch uống thuốc"
              onPress={openCreate}
              style={({ pressed }) => [
                styles.headerAdd,
                { backgroundColor: colors.primary },
                pressed && styles.pressed,
              ]}
            >
              <Glyph name="plus" size={24} color={colors.onPrimary} />
            </Pressable>
          ) : null
        }
      />

      <ScrollView
        ref={scrollRef}
        contentContainerStyle={styles.content}
        keyboardDismissMode="on-drag"
        keyboardShouldPersistTaps="handled"
        showsVerticalScrollIndicator={false}
      >
        <CareContextBanner
          colors={colors}
          profileName={profileName}
          familyName={familyName}
          canEdit={canEdit}
        />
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
        {!profileId ? (
          <Empty
            colors={colors}
            title="Chưa có hồ sơ sức khỏe"
            text="Hoàn tất hồ sơ để bắt đầu theo dõi thuốc."
          />
        ) : isLoading ? (
          <ActivityIndicator color={colors.primary} style={styles.loader} />
        ) : isEditorOpen && canEdit ? (
          <>
            {onOpenOcr && !editingMedication ? (
              <Pressable
                accessibilityRole="button"
                accessibilityLabel="Quét đơn thuốc để thêm nhanh"
                onPress={onOpenOcr}
                style={[
                  styles.ocrButton,
                  { borderColor: domainColors.ai.primary },
                ]}
              >
                <Glyph
                  name="medicine"
                  color={domainColors.ai.primary}
                  size={20}
                />
                <Text
                  style={[
                    styles.ocrButtonText,
                    { color: domainColors.ai.primary },
                  ]}
                >
                  Quét đơn thuốc để thêm nhanh
                </Text>
              </Pressable>
            ) : null}
            <MedicationEditor
              key={editingMedication?.id ?? 'new'}
              colors={colors}
              draft={draft}
              isSaving={isSaving}
              isEditing={Boolean(editingMedication)}
              onCancel={() => setEditorOpen(false)}
              onChange={setDraft}
              onSave={saveMedication}
            />
          </>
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
                ? 'Tạo lịch để theo dõi giờ uống.'
                : 'Chưa có lịch thuốc cho hồ sơ này.'}
            </Text>
            {canEdit ? (
              <Pressable
                accessibilityLabel="Tạo lịch uống thuốc"
                accessibilityRole="button"
                onPress={openCreate}
                style={[
                  styles.createFirstButton,
                  { backgroundColor: domainColors.medication.primary },
                ]}
              >
                <Text
                  style={[styles.createFirstText, { color: colors.onPrimary }]}
                >
                  Tạo lịch uống thuốc
                </Text>
              </Pressable>
            ) : null}
          </View>
        ) : (
          <>
            {logs.length ? (
              <>
                <Text style={[styles.sectionTitle, { color: colors.text }]}>
                  Hôm nay
                </Text>
                {logs.map(log => (
                  <LogCard
                    key={log.id}
                    colors={colors}
                    log={log}
                    isNotificationTarget={log.id === notificationLogId}
                    onTargetLayout={event => {
                      if (
                        log.id !== notificationLogId ||
                        notificationTargetScroll.current === log.id
                      )
                        return;
                      notificationTargetScroll.current = log.id;
                      const targetY = event.nativeEvent.layout.y;
                      requestAnimationFrame(() =>
                        scrollRef.current?.scrollTo({
                          y: Math.max(0, targetY - spacing.md),
                          animated: true,
                        }),
                      );
                    }}
                    canEdit={canEdit}
                    isBusy={actionKey === `log:${log.id}`}
                    isActionPending={actionKey !== null}
                    onCheckIn={() => checkIn(log)}
                  />
                ))}
              </>
            ) : null}
            {medications.length ? (
              <>
                <Text style={[styles.sectionTitle, { color: colors.text }]}>
                  Đơn thuốc đang theo dõi
                </Text>
                {medications.map(medication => (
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
    </KeyboardAvoidingView>
  );
}

function LogCard({
  colors,
  log,
  isNotificationTarget,
  onTargetLayout,
  canEdit,
  isBusy,
  isActionPending,
  onCheckIn,
}: {
  colors: MediCareColors;
  log: MedicationLog;
  isNotificationTarget: boolean;
  onTargetLayout: (event: LayoutChangeEvent) => void;
  canEdit: boolean;
  isBusy: boolean;
  isActionPending: boolean;
  onCheckIn: () => void;
}) {
  const completed = log.status === 'TAKEN' || log.status === 'SKIPPED';
  return (
    <View
      style={[
        styles.card,
        isNotificationTarget && styles.notificationTargetCard,
        {
          backgroundColor: colors.surface,
          borderColor: isNotificationTarget ? colors.primary : colors.outline,
        },
      ]}
      onLayout={isNotificationTarget ? onTargetLayout : undefined}
    >
      {isNotificationTarget ? (
        <Text
          style={[styles.notificationTargetBadge, { color: colors.primary }]}
        >
          Từ thông báo
        </Text>
      ) : null}
      <View style={styles.cardHeader}>
        <IconTile domain="medication" icon="medicine" />
        <Text style={[styles.cardTitle, { color: colors.text }]}>
          {log.medicineName}
        </Text>
      </View>
      <Text style={[styles.cardText, { color: colors.textSecondary }]}>
        {log.dosage || 'Theo liều kê đơn'} · {formatTime(log.scheduledTime)}
      </Text>
      {completed ? (
        <Text
          style={[
            styles.status,
            {
              color:
                log.status === 'TAKEN' ? colors.success : colors.textSecondary,
            },
          ]}
        >
          {log.status === 'TAKEN' ? 'Đã uống' : 'Đã bỏ qua'}
        </Text>
      ) : canEdit ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Đánh dấu đã uống ${
            log.medicineName
          } lúc ${formatTime(log.scheduledTime)}`}
          disabled={isActionPending}
          onPress={onCheckIn}
          style={({ pressed }) => [
            styles.checkButton,
            { backgroundColor: colors.success },
            pressed && styles.pressed,
          ]}
        >
          {isBusy ? (
            <ActivityIndicator color={colors.onPrimary} />
          ) : (
            <Text style={[styles.checkText, { color: colors.onPrimary }]}>
              Đã uống
            </Text>
          )}
        </Pressable>
      ) : null}
    </View>
  );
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
  return (
    <View
      style={[
        styles.card,
        { backgroundColor: colors.surface, borderColor: colors.outline },
      ]}
    >
      <View style={styles.cardHeader}>
        <IconTile domain="medication" icon="medicine" />
        <Text style={[styles.cardTitle, { color: colors.text }]}>
          {medication.medicineName}
        </Text>
      </View>
      <Text style={[styles.cardText, { color: colors.textSecondary }]}>
        {medication.dosage || 'Chưa có liều dùng'}
      </Text>
      {medication.doseQuantity != null && medication.doseUnit ? (
        <Text style={[styles.cardText, { color: colors.textSecondary }]}>
          Mỗi lần: {medication.doseQuantity}{' '}
          {medicineUnitLabel(medication.doseUnit)}
        </Text>
      ) : null}
      <Text style={[styles.cardText, { color: colors.textSecondary }]}>
        {medicationFrequencyLabel(medication.frequency)} ·{' '}
        {(medication.timeSlots || []).join(', ') || 'Chưa đặt giờ'}
      </Text>
      <Text style={[styles.cardText, { color: colors.textSecondary }]}>
        Bắt đầu từ {displayIsoDate(medication.startDate || '')}
      </Text>
      {canEdit ? (
        <View style={styles.medicationActions}>
          {active ? (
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
}: {
  colors: MediCareColors;
  draft: MedicationCreateRequest;
  isSaving: boolean;
  isEditing: boolean;
  onCancel: () => void;
  onChange: React.Dispatch<React.SetStateAction<MedicationCreateRequest>>;
  onSave: () => void;
}) {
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
      <EditorField
        colors={colors}
        label="Liều dùng"
        value={draft.dosage || ''}
        onChangeText={value =>
          onChange(current => ({ ...current, dosage: value }))
        }
      />
      <View style={styles.editorRow}>
        <View style={styles.editorHalf}>
          <EditorField
            colors={colors}
            label="Số lượng"
            keyboardType="decimal-pad"
            value={draft.doseQuantity == null ? '' : String(draft.doseQuantity)}
            onChangeText={value =>
              onChange(current => ({
                ...current,
                doseQuantity: parseNumber(value),
              }))
            }
          />
        </View>
        <View style={styles.editorHalf}>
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
      <PickerShortcut
        colors={colors}
        label="Ngày bắt đầu *"
        mode="date"
        format="display-date"
        value={draft.startDate}
        onChange={startDate => onChange(current => ({ ...current, startDate }))}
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
      <Text style={[styles.unitHint, { color: colors.textMuted }]}>
        Có thể để trống số lượng nếu chỉ muốn ghi chú liều bằng chữ.
      </Text>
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

function medicineUnitLabel(unit: MedicineUnit) {
  switch (unit) {
    case 'TABLET':
      return 'Viên';
    case 'CAPSULE':
      return 'Viên nang';
    case 'ML':
      return 'ml';
    case 'MG':
      return 'mg';
    case 'G':
      return 'g';
    case 'DROP':
      return 'Giọt';
    case 'PUFF':
      return 'Nhát xịt';
    case 'SACHET':
      return 'Gói';
    case 'PIECE':
      return 'Miếng';
    case 'VIAL':
      return 'Lọ';
    case 'AMPOULE':
      return 'Ống thuốc';
    case 'TUBE':
      return 'Tuýp';
    case 'SPRAY':
      return 'Lần xịt';
    case 'PATCH':
      return 'Miếng dán';
    case 'BOTTLE':
      return 'Chai';
    case 'DOSE':
      return 'Liều';
    case 'OTHER':
      return 'Khác';
  }
}

function parseNumber(value: string) {
  const trimmed = value.trim();
  if (!trimmed) return undefined;
  const number = Number(trimmed);
  return Number.isFinite(number) ? number : undefined;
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
    paddingBottom: spacing.xxl,
    gap: spacing.md,
  },
  ocrButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    borderWidth: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
    paddingHorizontal: spacing.md,
  },
  ocrButtonText: typography.label,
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
  sectionTitle: { ...typography.section, marginTop: spacing.sm },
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
  createFirstButton: {
    minHeight: 48,
    alignSelf: 'flex-start',
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.xl,
  },
  createFirstText: typography.label,
  headerAdd: {
    width: 48,
    height: 48,
    borderRadius: radius.lg,
    alignItems: 'center',
    justifyContent: 'center',
  },
  card: {
    minHeight: 88,
    borderRadius: radius.md,
    borderWidth: StyleSheet.hairlineWidth,
    padding: spacing.md,
    gap: spacing.sm,
  },
  notificationTargetCard: { borderWidth: 2 },
  cardHeader: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  cardTitle: { ...typography.section, flex: 1 },
  cardText: typography.body,
  status: { ...typography.label, alignSelf: 'flex-start' },
  checkButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    alignSelf: 'flex-start',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  checkText: typography.label,
  empty: { borderRadius: radius.md, padding: spacing.lg },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, marginTop: spacing.xs },
  pressed: { opacity: 0.78 },
  editButton: {
    minHeight: 48,
    alignSelf: 'flex-start',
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
  editorRow: { gap: spacing.sm },
  editorHalf: { width: '100%' },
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
