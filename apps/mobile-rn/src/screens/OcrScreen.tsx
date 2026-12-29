import React, {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { getActionDraft, type ActionDraft } from '../api/actionDrafts';
import { prescriptionStore } from '../auth/session';
import { getHealthProfileById } from '../api/healthProfile';
import { ApiError } from '../api/http';
import { createMedication } from '../api/medication';
import { parseOcrText } from '../api/ocr';
import { CareButton, CareNotice } from '../components/CareCardParts';
import { FollowUpCard } from '../components/FollowUpCard';
import { DrugAllergyEditor } from '../components/DrugAllergyEditor';
import { PrescriptionCheckCard } from '../components/PrescriptionCheckCard';
import { ScreenHeader } from '../components/ScreenHeader';
import { OcrQualityWarning } from '../components/OcrQualityWarning';
import { OcrSourceImage } from '../components/OcrSourceImage';
import { scanPrescriptionText, type ScanResult } from '../native/ocrScanner';
import { Glyph } from '../ui/Glyph';
import {
  cardSurface,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { PickerShortcut } from '../components/PickerShortcut';
import {
  parseFollowUp,
  parsePrescriptionDate,
  type FollowUp,
} from './followUpParse';
import {
  displayIsoDate,
  parseDisplayDate,
  todayLocalIsoDate,
} from './localCalendarDate';
import {
  sharedIngredientWarnings,
  suggestMedicineName,
} from './medicineCatalog';
import {
  TIMES_PER_DAY_CHOICES,
  weekdays,
  addDays,
  draftFromAi,
  draftProblem,
  emptyDraft,
  parsePrescriptionText,
  parseTimeSlots,
  slotsFor,
  stripPersonalLines,
  toMedicationRequest,
  type OcrDraft,
  type UncertainField,
} from './ocrParse';
import {
  assessScanQuality,
  replacesMostOf,
  type ScanQuality,
} from './ocrQuality';
import {
  usePrescriptionDraft,
  type ConfirmResult,
} from './usePrescriptionDraft';

const MAX_OCR_TEXT_LENGTH = 10_000;
const SAVED_BEFORE_EDIT =
  'Đơn này đã được lưu trước khi bạn sửa. Thay đổi sau đó chưa được lưu, hãy sửa trong lịch thuốc.';

type SaveStatus = 'pending' | 'saving' | 'saved' | 'failed';
type Item = { key: number; draft: OcrDraft; status: SaveStatus };
/** What the encrypted on-device copy holds; older copies lack the last four. */
type StoredPrescription = {
  batchId: string;
  items: Item[];
  date: string;
  nextKey: number;
  imageUri?: string | null;
  draftId?: number;
  /** The medicines as sent in that draft, to notice later edits. */
  draftContent?: string;
  followUp?: FollowUp;
  prescriptionDate?: string;
};
type PendingScan = {
  result: ScanResult;
  source: 'camera' | 'gallery';
  quality: Exclude<ScanQuality, 'ok'>;
};

/**
 * Prescription scan: read the text on the device, split it into medicines,
 * let the user check every one against the paper, then create the schedule.
 * The photo never leaves the phone; the AI option only sends text, and only
 * after consent.
 */
export function OcrScreen({
  colors,
  accessToken,
  userId,
  profileId,
  familyId,
  profileName,
  aiAvailable = false,
  careAgentEnabled = false,
  onBack,
  onDone,
}: {
  colors: MediCareColors;
  accessToken: string;
  userId?: number;
  profileId?: number | null;
  familyId?: number | null;
  profileName?: string;
  /** Show the optional AI parse; only when the AI service is configured. */
  aiAvailable?: boolean;
  /** Check the prescription on the server and save it as one draft. */
  careAgentEnabled?: boolean;
  onBack: () => void;
  /** Opens the medication schedule after saving. */
  onDone?: () => void;
}) {
  const [rawText, setRawText] = useState('');
  const [items, setItems] = useState<Item[]>([]);
  const [hasSplit, setHasSplit] = useState(false);
  const [consentGiven, setConsentGiven] = useState(false);
  const [isScanning, setScanning] = useState(false);
  const [isParsing, setParsing] = useState(false);
  const [isSaving, setSaving] = useState(false);
  const [showProblems, setShowProblems] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [pendingScan, setPendingScan] = useState<PendingScan | null>(null);
  /** The photo the cards were read from; null for typed or pasted text. */
  const [imageUri, setImageUri] = useState<string | null>(null);
  const nextKey = useRef(1);
  const [batchId, setBatchId] = useState(createBatchId);
  const store = useMemo(
    () =>
      userId && profileId
        ? prescriptionStore(userId, profileId, familyId)
        : null,
    [userId, profileId, familyId],
  );
  const [ready, setReady] = useState(!store);
  const [restoreFailed, setRestoreFailed] = useState(false);
  const [retry, setRetry] = useState(0);
  const [restored, setRestored] = useState(false);
  const [persistError, setPersistError] = useState(false);
  const [initialDate, setInitialDate] = useState(todayLocalIsoDate);
  const savingRef = useRef(false);
  const [draftId, setDraftId] = useState<number>();
  const [draftContent, setDraftContent] = useState<string>();
  const [followUp, setFollowUp] = useState<FollowUp>();
  const [prescriptionDate, setPrescriptionDate] = useState<string>();
  const [isFollowUpClosed, setFollowUpClosed] = useState(false);
  const [isDeclaringAllergies, setDeclaringAllergies] = useState(false);
  const check = usePrescriptionDraft({ accessToken, profileId, familyId });
  useEffect(() => {
    if (!store || !profileId || ready) return;
    let active = true;
    async function restore() {
      try {
        const value = await store!.load();
        if (value) {
          const profile = await getHealthProfileById(
            accessToken,
            profileId!,
            familyId,
          );
          if (profile.id !== profileId) throw new Error('Unavailable');
          if (!active) return;
          const saved: StoredPrescription = JSON.parse(value);
          // The answer to an earlier save may have been lost: ask before
          // offering these medicines again.
          const earlier =
            careAgentEnabled && saved.draftId
              ? await getActionDraft(
                  accessToken,
                  saved.draftId,
                  familyId,
                ).catch(cause => {
                  if (cause instanceof ApiError && cause.status === 404) {
                    return null;
                  }
                  throw cause;
                })
              : null;
          if (!active) return;
          nextKey.current = saved.nextKey;
          setBatchId(saved.batchId);
          setInitialDate(saved.date);
          setImageUri(saved.imageUri ?? null);
          setFollowUp(saved.followUp);
          setPrescriptionDate(saved.prescriptionDate);
          if (earlier?.status === 'CONFIRMED') {
            applySaved(
              saved.items,
              earlier,
              contentOf(saved.items, saved.date) !== saved.draftContent,
            );
          } else {
            setItems(saved.items);
            setDraftId(saved.draftId);
            setDraftContent(saved.draftContent);
          }
          setHasSplit(true);
          setRestored(true);
        }
        if (active) setReady(true);
      } catch {
        if (active) setRestoreFailed(true);
      }
    }
    restore();
    return () => {
      active = false;
    };
  }, [store, accessToken, profileId, familyId, retry, ready, careAgentEnabled]);
  const serialize = useCallback(
    (rows: Item[], draft = draftId, content = draftContent) => {
      const stored: StoredPrescription = {
        batchId,
        items: rows,
        date: initialDate,
        nextKey: nextKey.current,
        imageUri,
        draftId: draft,
        draftContent: content,
        followUp,
        prescriptionDate,
      };
      return JSON.stringify(stored);
    },
    [
      batchId,
      initialDate,
      imageUri,
      draftId,
      draftContent,
      followUp,
      prescriptionDate,
    ],
  );
  useEffect(() => {
    if (!store || !ready || !hasSplit || isSaving) return;
    const value = items.some(item => item.status !== 'saved')
      ? serialize(items)
      : null;
    const timer = setTimeout(
      () => {
        store
          .save(value)
          .then(() => setPersistError(false))
          .catch(() => setPersistError(true));
      },
      value ? 250 : 0,
    );
    return () => clearTimeout(timer);
  }, [store, ready, items, hasSplit, isSaving, serialize]);
  function discardDraft() {
    setBatchId(createBatchId());
    setInitialDate(todayLocalIsoDate());
    setItems([]);
    setImageUri(null);
    setDraftId(undefined);
    setFollowUp(undefined);
    setPrescriptionDate(undefined);
    setRestored(false);
    setHasSplit(false);
    setNotice(null);
    setError(null);
    store?.save(null).catch(() => setPersistError(true));
  }

  const allSaved =
    items.length > 0 && items.every(item => item.status === 'saved');
  const offersFollowUp =
    careAgentEnabled && allSaved && followUp !== undefined && !isFollowUpClosed;
  const unsaved = items.filter(item => item.status !== 'saved').length;
  const sharedWarnings = sharedIngredientWarnings(
    items.map(item => item.draft.medicineName),
  );

  function showDrafts(drafts: OcrDraft[], sourceText: string) {
    const today = todayLocalIsoDate();
    setBatchId(createBatchId());
    setInitialDate(today);
    setDraftId(undefined);
    setFollowUpClosed(false);
    setFollowUp(
      careAgentEnabled ? parseFollowUp(sourceText, today) : undefined,
    );
    setPrescriptionDate(
      careAgentEnabled ? parsePrescriptionDate(sourceText, today) : undefined,
    );
    setRestored(false);
    setItems(
      drafts.map(draft => ({
        key: nextKey.current++,
        draft,
        status: 'pending',
      })),
    );
    setHasSplit(true);
    setShowProblems(false);
    // New cards replace whatever photo was waiting behind a quality warning.
    setPendingScan(null);
  }

  async function scan(source: 'camera' | 'gallery') {
    setScanning(true);
    setError(null);
    setNotice(null);
    setPendingScan(null);
    try {
      const result = await scanPrescriptionText(source);
      if (result === null) {
        return;
      }
      if (!result.text) {
        setError(
          'Không nhận diện được chữ trong ảnh. Bạn có thể nhập hoặc dán văn bản thủ công.',
        );
        return;
      }
      const quality = assessScanQuality(result);
      if (quality !== 'ok') {
        setPendingScan({ result, source, quality });
        return;
      }
      applyScan(result);
    } catch (scanError) {
      setError(
        scanError instanceof Error
          ? scanError.message
          : 'Không thể quét toa thuốc.',
      );
    } finally {
      setScanning(false);
    }
  }

  function applyScan(result: ScanResult) {
    setPendingScan(null);
    setImageUri(result.imageUri);
    const clipped = result.text.slice(0, MAX_OCR_TEXT_LENGTH);
    setRawText(clipped);
    const drafts = parsePrescriptionText(clipped);
    showDrafts(drafts, clipped);
    setNotice(
      drafts.length > 0
        ? `Đã đọc đơn trên máy và tìm thấy ${drafts.length} thuốc. Hãy rà lại từng thuốc.`
        : 'Đã đọc chữ trên máy nhưng chưa nhận ra thuốc nào. Hãy sửa nội dung hoặc thêm tay.',
    );
  }

  function split() {
    if (!rawText.trim()) {
      setError('Vui lòng nhập nội dung toa thuốc trước khi tách.');
      return;
    }
    setError(null);
    const drafts = parsePrescriptionText(rawText);
    showDrafts(drafts, rawText);
    setNotice(
      drafts.length > 0
        ? `Tìm thấy ${drafts.length} thuốc. Hãy rà lại từng thuốc.`
        : null,
    );
  }

  async function analyzeWithAi() {
    if (!rawText.trim()) {
      setError('Vui lòng nhập nội dung toa thuốc trước khi phân tích.');
      return;
    }
    if (!consentGiven) {
      setError('Bạn cần đồng ý cho phép AI xử lý dữ liệu y tế.');
      return;
    }
    setParsing(true);
    setError(null);
    setNotice(null);
    try {
      const result = await parseOcrText(
        accessToken,
        { rawText: stripPersonalLines(rawText), consentGiven: true },
        createBatchId(),
      );
      showDrafts(result.map(draftFromAi), rawText);
      if (result.length === 0) {
        setError('AI không nhận ra thuốc nào từ nội dung đã nhập.');
      }
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể phân tích bằng AI. Bạn vẫn có thể tách trên máy.',
      );
    } finally {
      setParsing(false);
    }
  }

  function update(key: number, patch: Partial<OcrDraft>) {
    setItems(current =>
      current.map(item =>
        item.key === key
          ? {
              ...item,
              draft: { ...item.draft, ...patch },
              status: item.status === 'failed' ? 'pending' : item.status,
            }
          : item,
      ),
    );
  }

  function remove(key: number) {
    setItems(current => current.filter(item => item.key !== key));
  }

  function add() {
    setItems(current => [
      ...current,
      { key: nextKey.current++, draft: emptyDraft(), status: 'pending' },
    ]);
    setHasSplit(true);
  }

  /** The medicines to send, or null after saying what is still missing. */
  function reviewedItems(action: string) {
    if (!profileId) {
      setError('Chưa chọn hồ sơ để lưu lịch thuốc.');
      return null;
    }
    const pending = items.filter(item => item.status !== 'saved');
    if (pending.length === 0) {
      setError('Chưa có thuốc để lưu vào lịch.');
      return null;
    }
    const problems = pending.filter(item => draftProblem(item.draft));
    if (problems.length > 0) {
      setShowProblems(true);
      setError(
        `Còn ${problems.length} thuốc cần sửa trước khi ${action}. Xem ghi chú đỏ ở từng thuốc.`,
      );
      return null;
    }
    return pending;
  }

  /** Marks the medicines a confirmed draft really contains. */
  function applySaved(rows: Item[], saved: ActionDraft, wasEdited = false) {
    const names = (saved.medications ?? []).map(medicine =>
      medicine.medicineName.trim(),
    );
    const next = rows.map(item => {
      const found =
        item.status === 'saved'
          ? -1
          : names.indexOf(item.draft.medicineName.trim());
      if (found < 0) return item;
      names.splice(found, 1);
      return { ...item, status: 'saved' as const };
    });
    setItems(next);
    setDraftId(undefined);
    setNotice(
      wasEdited && next.every(item => item.status === 'saved')
        ? SAVED_BEFORE_EDIT
        : next.every(item => item.status === 'saved')
        ? `Đã thêm ${
            saved.medications?.length ?? next.length
          } thuốc vào lịch thuốc.`
        : 'Một số thuốc đã được lưu từ lần trước. Muốn đổi thuốc đã lưu, hãy sửa trong lịch thuốc.',
    );
    return next;
  }

  async function checkPrescription() {
    if (savingRef.current || !ready) return;
    const pending = reviewedItems('đối chiếu');
    if (!pending) return;
    savingRef.current = true;
    setSaving(true);
    setError(null);
    setNotice(null);
    const result = await check.prepare(
      pending.map(item => toMedicationRequest(item.draft, initialDate)),
      draftId,
      async id => {
        const content = contentOf(items, initialDate);
        setDraftId(id);
        setDraftContent(content);
        await store?.save(serialize(items, id, content));
      },
    );
    if (result?.outcome === 'alreadySaved') {
      applySaved(
        items,
        result.draft,
        contentOf(items, initialDate) !== draftContent,
      );
    } else if (result?.outcome === 'failed') {
      setError(result.message);
    }
    savingRef.current = false;
    setSaving(false);
  }

  async function finishCheck(result: ConfirmResult | null) {
    if (result?.outcome === 'saved') {
      setDeclaringAllergies(false);
      const rows = applySaved(items, result.draft);
      if (rows.every(item => item.status === 'saved')) {
        await store?.save(null).catch(() => setPersistError(true));
      }
    } else if (result?.outcome === 'expired') {
      setDeclaringAllergies(false);
      setDraftId(undefined);
      setError(
        'Bản đối chiếu đã hết hạn. Danh sách thuốc vẫn còn, hãy đối chiếu lại.',
      );
    } else if (result) {
      setDeclaringAllergies(false);
    }
  }

  async function returnToCheck() {
    await finishCheck(await check.reload());
  }

  async function saveAll() {
    if (isSaving || savingRef.current || !ready) return;
    const pending = reviewedItems('lưu');
    if (!pending || !profileId) return;
    savingRef.current = true;
    setSaving(true);
    setError(null);
    setNotice(null);
    const startDate = initialDate;
    // Persist the exact payload date, line keys and batch before any network write.
    try {
      await store?.save(serialize(items));
    } catch {
      setError(
        'Không lưu được bản nháp an toàn. Chưa gửi thuốc, vui lòng thử lại.',
      );
      setSaving(false);
      savingRef.current = false;
      return;
    }
    const setStatus = (key: number, status: SaveStatus) =>
      setItems(current =>
        current.map(item => (item.key === key ? { ...item, status } : item)),
      );
    let snapshot = items;
    let saved = 0;
    for (const item of pending) {
      setStatus(item.key, 'saving');
      try {
        await createMedication(
          accessToken,
          profileId,
          toMedicationRequest(item.draft, startDate),
          familyId,
          `${batchId}-${item.key}`,
        );
        setStatus(item.key, 'saved');
        saved += 1;
        snapshot = snapshot.map(row =>
          row.key === item.key ? { ...row, status: 'saved' as const } : row,
        );
        if (saved < pending.length) {
          await store
            ?.save(serialize(snapshot))
            .catch(() => setPersistError(true));
        }
      } catch (requestError) {
        setStatus(item.key, 'failed');
        setError(
          `Không lưu được "${item.draft.medicineName.trim()}": ${
            requestError instanceof ApiError
              ? requestError.message
              : 'lỗi kết nối'
          }. Sửa lại rồi bấm lưu tiếp.`,
        );
        break;
      }
    }
    savingRef.current = false;
    setSaving(false);
    if (saved === pending.length) {
      await store?.save(null).catch(() => setPersistError(true));
      setNotice(`Đã thêm ${saved} thuốc vào lịch thuốc.`);
    }
  }

  return (
    <View style={[styles.root, { backgroundColor: colors.background }]}>
      <ScreenHeader
        colors={colors}
        title={
          check.draft
            ? 'Đối chiếu đơn'
            : offersFollowUp
            ? 'Tái khám'
            : 'Quét đơn thuốc'
        }
        subtitle={profileName ? `Lịch thuốc của ${profileName}` : undefined}
        onBack={
          check.isBusy && check.draft
            ? undefined
            : isDeclaringAllergies
            ? returnToCheck
            : check.draft
            ? check.close
            : onBack
        }
      />
      {!ready ? (
        <View style={styles.content}>
          {restoreFailed ? (
            <ActionButton
              colors={colors}
              label="Thử mở lại bản nháp"
              accessibilityLabel="Thử mở lại bản nháp"
              icon="plus"
              onPress={() => {
                setRestoreFailed(false);
                setRetry(n => n + 1);
              }}
            />
          ) : (
            <ActivityIndicator />
          )}
        </View>
      ) : check.draft && profileId ? (
        <ScrollView
          key={isDeclaringAllergies ? 'allergies' : 'check'}
          contentContainerStyle={styles.content}
          keyboardShouldPersistTaps="handled"
        >
          {isDeclaringAllergies ? (
            <>
              <View style={[styles.card, cardSurface(colors)]}>
                <DrugAllergyEditor
                  colors={colors}
                  accessToken={accessToken}
                  profileId={profileId}
                  familyId={familyId}
                  profileName={profileName ?? 'hồ sơ này'}
                  readOnly={false}
                />
              </View>
              {check.error ? (
                <Text
                  accessibilityRole="alert"
                  style={[styles.feedback, { color: colors.error }]}
                >
                  {check.error}
                </Text>
              ) : null}
              <CareButton
                colors={colors}
                label="Quay lại đối chiếu"
                variant="outline"
                busy={check.isBusy}
                onPress={returnToCheck}
              />
            </>
          ) : (
            <PrescriptionCheckCard
              colors={colors}
              draft={check.draft}
              profileName={profileName ?? 'hồ sơ này'}
              isSaving={check.isBusy}
              error={check.error}
              onEdit={check.close}
              onDeclareAllergies={() => setDeclaringAllergies(true)}
              onConfirm={async acknowledged =>
                finishCheck(await check.confirm(acknowledged))
              }
            />
          )}
        </ScrollView>
      ) : offersFollowUp && profileId ? (
        <ScrollView
          key="follow-up"
          contentContainerStyle={styles.content}
          keyboardShouldPersistTaps="handled"
        >
          {notice ? (
            <CareNotice
              colors={colors}
              tone={notice === SAVED_BEFORE_EDIT ? 'warning' : 'success'}
            >
              {notice}
            </CareNotice>
          ) : null}
          <FollowUpCard
            colors={colors}
            accessToken={accessToken}
            profileId={profileId}
            familyId={familyId}
            profileName={profileName ?? 'hồ sơ này'}
            followUp={followUp}
            prescriptionDate={prescriptionDate}
            onDone={onDone ?? onBack}
            onSkip={() => setFollowUpClosed(true)}
          />
        </ScrollView>
      ) : (
        <ScrollView
          pointerEvents={isSaving ? 'none' : 'auto'}
          contentContainerStyle={styles.content}
          keyboardShouldPersistTaps="handled"
        >
          {persistError ? (
            <Text
              accessibilityRole="alert"
              style={[styles.helper, { color: colors.error }]}
            >
              Chưa đồng bộ được bản nháp trên máy.
            </Text>
          ) : null}
          {restored && !allSaved ? (
            <View style={[styles.card, cardSurface(colors)]}>
              <Text style={[styles.sectionTitle, { color: colors.text }]}>
                Đã khôi phục đơn đang nhập
              </Text>
              <Text style={[styles.helper, { color: colors.textSecondary }]}>
                Rà lại lịch trước khi lưu. Bản nháp được mã hóa trên máy trong
                24 giờ.
              </Text>
              <Pressable
                accessibilityRole="button"
                onPress={discardDraft}
                style={styles.actionButton}
              >
                <Text style={[styles.label, { color: colors.error }]}>
                  Bỏ bản nháp
                </Text>
              </Pressable>
            </View>
          ) : null}
          {!restored ? (
            <View style={[styles.card, cardSurface(colors)]}>
              <Text
                accessibilityRole="header"
                style={[styles.sectionTitle, { color: colors.text }]}
              >
                1. Đọc chữ trên đơn
              </Text>
              <View style={styles.privacyRow}>
                <Glyph name="lock" color={colors.textSecondary} size={16} />
                <Text style={[styles.helper, { color: colors.textSecondary }]}>
                  Ảnh chỉ được đọc trên điện thoại, không tải lên máy chủ.
                </Text>
              </View>
              <View style={styles.scanActions}>
                <ActionButton
                  colors={colors}
                  label="Chụp ảnh"
                  accessibilityLabel="Chụp ảnh toa thuốc"
                  disabled={isScanning}
                  onPress={() => scan('camera')}
                />
                <ActionButton
                  colors={colors}
                  label="Chọn ảnh"
                  accessibilityLabel="Chọn ảnh toa thuốc từ thư viện"
                  disabled={isScanning}
                  onPress={() => scan('gallery')}
                />
              </View>
              {isScanning ? (
                <ActivityIndicator
                  accessibilityLabel="Đang đọc chữ trên ảnh"
                  color={colors.primary}
                />
              ) : null}
              {pendingScan && !isScanning ? (
                <OcrQualityWarning
                  colors={colors}
                  quality={pendingScan.quality}
                  onRetake={() => scan(pendingScan.source)}
                  onContinue={() => applyScan(pendingScan.result)}
                />
              ) : null}
              <Text style={[styles.label, { color: colors.textSecondary }]}>
                Chữ đọc được (sửa nếu sai)
              </Text>
              <TextInput
                accessibilityLabel="Nội dung toa thuốc"
                autoCorrect={false}
                multiline
                spellCheck={false}
                onChangeText={value => {
                  // A paste over the scanned text is another prescription: its cards
                  // must not show the old photo as "the paper".
                  if (imageUri && replacesMostOf(rawText, value)) {
                    setImageUri(null);
                  }
                  setRawText(value.slice(0, MAX_OCR_TEXT_LENGTH));
                }}
                placeholder={
                  '1. Paracetamol 500mg  10 viên\nNgày uống 2 lần, mỗi lần 1 viên'
                }
                placeholderTextColor={colors.textMuted}
                style={[
                  styles.textArea,
                  {
                    backgroundColor: colors.background,
                    borderColor: colors.outline,
                    color: colors.text,
                  },
                ]}
                textAlignVertical="top"
                value={rawText}
              />
              <Text style={[styles.counter, { color: colors.textMuted }]}>
                {rawText.length}/{MAX_OCR_TEXT_LENGTH}
              </Text>
              <PrimaryButton
                colors={colors}
                label="Tách thành danh sách thuốc"
                accessibilityLabel="Tách danh sách thuốc"
                onPress={split}
              />
              {aiAvailable ? (
                <View style={[styles.aiBox, { borderColor: colors.border }]}>
                  <Text
                    style={[styles.helper, { color: colors.textSecondary }]}
                  >
                    Đơn viết tay hoặc khó đọc? Có thể nhờ AI tách. Chỉ phần chữ
                    được gửi đi, đã bỏ các dòng họ tên, tuổi, địa chỉ.
                  </Text>
                  <Pressable
                    accessibilityLabel="Đồng ý cho phép AI xử lý dữ liệu y tế"
                    accessibilityRole="checkbox"
                    accessibilityState={{ checked: consentGiven }}
                    onPress={() => setConsentGiven(current => !current)}
                    style={({ pressed }) => [
                      styles.consentRow,
                      pressed && styles.pressed,
                    ]}
                  >
                    <View
                      style={[
                        styles.checkbox,
                        {
                          borderColor: consentGiven
                            ? colors.primary
                            : colors.outline,
                          backgroundColor: consentGiven
                            ? colors.primary
                            : colors.surface,
                        },
                      ]}
                    >
                      {consentGiven ? (
                        <Glyph
                          name="check"
                          color={colors.onPrimary}
                          size={16}
                        />
                      ) : null}
                    </View>
                    <Text style={[styles.consentText, { color: colors.text }]}>
                      Tôi đồng ý gửi nội dung đơn cho AI để tách thuốc.
                    </Text>
                  </Pressable>
                  <ActionButton
                    colors={colors}
                    label={isParsing ? 'Đang phân tích…' : 'Phân tích bằng AI'}
                    accessibilityLabel="Phân tích toa thuốc"
                    disabled={isParsing}
                    onPress={analyzeWithAi}
                  />
                </View>
              ) : null}
            </View>
          ) : null}

          {error ? (
            <Text
              accessibilityRole="alert"
              style={[styles.feedback, { color: colors.error }]}
            >
              {error}
            </Text>
          ) : null}
          {notice ? (
            <Text
              accessibilityLiveRegion="polite"
              style={[styles.feedback, { color: colors.success }]}
            >
              {notice}
            </Text>
          ) : null}

          {/* While a poor photo waits for a decision, the cards of the
              previous photo would look like this one's. */}
          {hasSplit && !pendingScan ? (
            <View style={[styles.card, cardSurface(colors)]}>
              <Text
                accessibilityRole="header"
                style={[styles.sectionTitle, { color: colors.text }]}
              >
                2. Rà lại từng thuốc
              </Text>
              <View
                style={[
                  styles.caution,
                  { backgroundColor: colors.warningSoft },
                ]}
              >
                <Glyph name="warning" color={colors.warning} size={18} />
                <Text style={[styles.cautionText, { color: colors.warning }]}>
                  Đối chiếu với đơn giấy trước khi lưu. MediCare chỉ chép lại
                  đơn, không tự kê liều.
                </Text>
              </View>
              {imageUri ? (
                <OcrSourceImage key={imageUri} colors={colors} uri={imageUri} />
              ) : null}
              {items.length === 0 ? (
                <Text style={[styles.helper, { color: colors.textSecondary }]}>
                  Chưa nhận ra thuốc nào. Sửa nội dung ở trên rồi tách lại, hoặc
                  thêm từng thuốc.
                </Text>
              ) : null}
              {items.map((item, index) => (
                <DraftCard
                  key={item.key}
                  colors={colors}
                  number={index + 1}
                  defaultDate={initialDate}
                  item={item}
                  sharedWarning={sharedWarnings[index]}
                  showProblem={showProblems}
                  onChange={patch => update(item.key, patch)}
                  onRemove={() => remove(item.key)}
                />
              ))}
              {!allSaved ? (
                <ActionButton
                  colors={colors}
                  label="Thêm thuốc"
                  accessibilityLabel="Thêm thuốc khác"
                  icon="plus"
                  disabled={isSaving}
                  onPress={add}
                />
              ) : null}
              {allSaved ? (
                onDone ? (
                  <PrimaryButton
                    colors={colors}
                    label="Xem lịch thuốc"
                    accessibilityLabel="Xem lịch thuốc"
                    onPress={onDone}
                  />
                ) : null
              ) : items.length > 0 && careAgentEnabled ? (
                <PrimaryButton
                  colors={colors}
                  label={isSaving ? 'Đang đối chiếu…' : 'Đối chiếu đơn'}
                  accessibilityLabel="Đối chiếu đơn"
                  disabled={isSaving || !profileId}
                  busy={isSaving}
                  onPress={checkPrescription}
                />
              ) : items.length > 0 ? (
                <PrimaryButton
                  colors={colors}
                  label={
                    isSaving ? 'Đang lưu…' : `Lưu ${unsaved} thuốc vào lịch`
                  }
                  accessibilityLabel="Lưu các thuốc đã xác nhận"
                  disabled={isSaving || !profileId}
                  busy={isSaving}
                  onPress={saveAll}
                />
              ) : null}
            </View>
          ) : null}
        </ScrollView>
      )}
    </View>
  );
}

function DraftCard({
  colors,
  number,
  item,
  defaultDate,
  sharedWarning,
  showProblem,
  onChange,
  onRemove,
}: {
  colors: MediCareColors;
  number: number;
  item: Item;
  defaultDate: string;
  sharedWarning?: string;
  showProblem: boolean;
  onChange: (patch: Partial<OcrDraft>) => void;
  onRemove: () => void;
}) {
  const { draft, status } = item;
  const suffix = ` (thuốc ${number})`;
  const problem = showProblem ? draftProblem(draft) : null;
  const suggestion = suggestMedicineName(draft.medicineName);
  const unsure = (field: UncertainField) =>
    Boolean(draft.uncertainFields?.includes(field));
  const frequencyUnsure = draft.needsReview || unsure('timesPerDay');
  // Editing a field is the user checking it, so its mark goes away.
  const edit = (field: UncertainField, patch: Partial<OcrDraft>) =>
    onChange({
      ...patch,
      ...(draft.uncertainFields
        ? { uncertainFields: draft.uncertainFields.filter(f => f !== field) }
        : null),
    });

  if (status === 'saved') {
    return (
      <View
        style={[
          styles.draft,
          styles.savedDraft,
          { borderColor: colors.border, backgroundColor: colors.successSoft },
        ]}
      >
        <Glyph name="check" color={colors.success} size={18} />
        <Text style={[styles.savedText, { color: colors.success }]}>
          {draft.medicineName.trim()} · Đã lưu
        </Text>
      </View>
    );
  }

  return (
    <View
      style={[
        styles.draft,
        {
          borderColor:
            status === 'failed' || problem ? colors.error : colors.outline,
        },
      ]}
    >
      <View style={styles.draftHeader}>
        <Text style={[styles.draftTitle, { color: colors.text }]}>
          Thuốc {number}
          {status === 'saving' ? ' · Đang lưu' : ''}
          {status === 'failed' ? ' · Chưa lưu được' : ''}
        </Text>
        <Pressable
          accessibilityLabel={`Bỏ thuốc ${number}`}
          accessibilityRole="button"
          hitSlop={8}
          onPress={onRemove}
          style={({ pressed }) => [
            styles.removeButton,
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.removeText, { color: colors.error }]}>Bỏ</Text>
        </Pressable>
      </View>
      <Field
        colors={colors}
        label="Tên thuốc *"
        accessibilityLabel={`Tên thuốc${suffix}`}
        uncertain={unsure('name')}
        maxLength={200}
        value={draft.medicineName}
        onChangeText={medicineName => edit('name', { medicineName })}
      />
      {suggestion ? (
        <View style={styles.suggestion}>
          <Text style={[styles.helper, { color: colors.textSecondary }]}>
            {`Có phải ${suggestion}?`}
          </Text>
          <Pressable
            accessibilityLabel={`Đổi tên thuốc ${number} thành ${suggestion}`}
            accessibilityRole="button"
            onPress={() => edit('name', { medicineName: suggestion })}
            style={({ pressed }) => [
              styles.suggestionButton,
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.removeText, { color: colors.primary }]}>
              Dùng tên này
            </Text>
          </Pressable>
        </View>
      ) : null}
      {sharedWarning ? (
        <View style={[styles.caution, { backgroundColor: colors.warningSoft }]}>
          <Glyph name="warning" color={colors.warning} size={18} />
          <Text style={[styles.cautionText, { color: colors.warning }]}>
            {`${sharedWarning} Hỏi bác sĩ hoặc dược sĩ trước khi dùng cùng lúc.`}
          </Text>
        </View>
      ) : null}
      <Field
        colors={colors}
        label="Liều mỗi lần"
        accessibilityLabel={`Liều mỗi lần${suffix}`}
        uncertain={unsure('dose')}
        maxLength={100}
        placeholder="Ví dụ: 1 viên, 5ml"
        value={draft.dosage}
        // A typed dose replaces the parsed number and unit.
        onChangeText={dosage =>
          edit('dose', { dosage, doseQuantity: undefined, doseUnit: undefined })
        }
      />
      <View
        accessible
        accessibilityLabel={`Tần suất dùng${suffix}${
          frequencyUnsure ? ', cần kiểm tra lại' : ''
        }`}
        style={styles.fieldLabelRow}
      >
        <Text style={[styles.label, { color: colors.textSecondary }]}>
          Tần suất dùng
        </Text>
        {frequencyUnsure ? <UnsureTag colors={colors} /> : null}
      </View>
      {draft.needsReview ? (
        <Text style={[styles.helper, { color: colors.warning }]}>
          Chưa đọc được số lần dùng. Hãy chọn theo đơn.
        </Text>
      ) : null}
      <View style={styles.chips}>
        {TIMES_PER_DAY_CHOICES.map(times => (
          <Chip
            key={times}
            colors={colors}
            label={`${times} lần`}
            accessibilityLabel={`Thuốc ${number}: ${times} lần mỗi ngày`}
            selected={
              !draft.asNeeded && !draft.weekly && draft.timesPerDay === times
            }
            onPress={() =>
              edit('timesPerDay', {
                timesPerDay: times,
                asNeeded: false,
                weekly: false,
                timeSlots: slotsFor(times),
                needsReview: false,
              })
            }
          />
        ))}
        <Chip
          colors={colors}
          label="Mỗi tuần"
          accessibilityLabel={`Thuốc ${number}: mỗi tuần một lần`}
          selected={!draft.asNeeded && Boolean(draft.weekly)}
          onPress={() =>
            edit('timesPerDay', {
              weekly: true,
              firstDate: undefined,
              asNeeded: false,
              timesPerDay: 1,
              timeSlots: slotsFor(1),
              needsReview: false,
            })
          }
        />
        <Chip
          colors={colors}
          label="Khi cần"
          accessibilityLabel={`Thuốc ${number}: dùng khi cần`}
          selected={draft.asNeeded}
          onPress={() =>
            edit('timesPerDay', {
              asNeeded: true,
              weekly: false,
              timesPerDay: undefined,
              timeSlots: [],
              needsReview: false,
            })
          }
        />
      </View>
      {!draft.asNeeded ? (
        <>
          <PickerShortcut
            colors={colors}
            mode="date"
            format="display-date"
            label={draft.weekly ? 'Ngày uống đầu tiên *' : 'Ngày bắt đầu'}
            value={displayIsoDate(
              draft.firstDate ?? (draft.weekly ? '' : defaultDate),
            )}
            onChange={value =>
              onChange({ firstDate: parseDisplayDate(value) ?? undefined })
            }
          />
          {draft.weekly ? (
            <Text
              accessibilityLiveRegion="polite"
              style={[styles.helper, { color: colors.textSecondary }]}
            >
              {draft.firstDate
                ? [
                    weekdays[new Date(draft.firstDate).getUTCDay()],
                    ...[0, 7, 14]
                      .filter(
                        offset =>
                          !draft.durationDays || offset < draft.durationDays,
                      )
                      .map(offset =>
                        displayIsoDate(addDays(draft.firstDate!, offset)),
                      ),
                  ].join(' · ')
                : draft.weekday != null
                ? 'Theo đơn: ' +
                  weekdays[draft.weekday] +
                  '. Chọn ngày để xác nhận.'
                : 'Chọn ngày đầu để xác nhận thứ trong tuần.'}
            </Text>
          ) : null}
        </>
      ) : null}
      {!draft.asNeeded && draft.timesPerDay ? (
        <Field
          // Remount when the count changes so the default times show again.
          key={`slots-${draft.weekly ? 'weekly' : draft.timesPerDay}`}
          colors={colors}
          label="Giờ nhắc uống"
          accessibilityLabel={`Giờ nhắc uống${suffix}`}
          defaultValue={draft.timeSlots.join(', ')}
          placeholder="08:00, 20:00"
          onChangeText={value => onChange({ timeSlots: parseTimeSlots(value) })}
        />
      ) : null}
      <Field
        colors={colors}
        label="Số ngày dùng"
        accessibilityLabel={`Số ngày dùng${suffix}`}
        uncertain={unsure('duration')}
        keyboardType="number-pad"
        maxLength={3}
        placeholder="Để trống nếu chưa rõ"
        value={draft.durationDays ? String(draft.durationDays) : ''}
        onChangeText={value => {
          const days = Number(value.replace(/\D/g, ''));
          edit('duration', { durationDays: days > 0 ? days : undefined });
        }}
      />
      <Field
        colors={colors}
        label="Ghi chú theo đơn"
        accessibilityLabel={`Ghi chú${suffix}`}
        maxLength={2000}
        multiline
        value={draft.notes}
        onChangeText={notes => onChange({ notes })}
      />
      {problem ? (
        <Text
          accessibilityRole="alert"
          style={[styles.helper, { color: colors.error }]}
        >
          {problem}
        </Text>
      ) : null}
    </View>
  );
}

/** The "Kiểm tra lại" mark beside a value the parser only guessed. */
function UnsureTag({ colors }: { colors: MediCareColors }) {
  return (
    <View style={[styles.unsureTag, { backgroundColor: colors.warningSoft }]}>
      <Glyph name="warning" color={colors.warning} size={14} />
      <Text style={[styles.unsureText, { color: colors.warning }]}>
        Kiểm tra lại
      </Text>
    </View>
  );
}

function Field({
  colors,
  label,
  accessibilityLabel,
  multiline,
  uncertain,
  ...input
}: {
  colors: MediCareColors;
  label: string;
  accessibilityLabel: string;
  multiline?: boolean;
  /** The parser guessed this value; ask the user to check it. */
  uncertain?: boolean;
  value?: string;
  defaultValue?: string;
  placeholder?: string;
  maxLength?: number;
  keyboardType?: 'number-pad';
  onChangeText: (value: string) => void;
}) {
  return (
    <View style={styles.field}>
      <View style={styles.fieldLabelRow}>
        <Text style={[styles.label, { color: colors.textSecondary }]}>
          {label}
        </Text>
        {uncertain ? <UnsureTag colors={colors} /> : null}
      </View>
      <TextInput
        {...input}
        accessibilityLabel={
          uncertain
            ? `${accessibilityLabel}, cần kiểm tra lại`
            : accessibilityLabel
        }
        multiline={multiline}
        placeholderTextColor={colors.textMuted}
        style={[
          styles.input,
          {
            backgroundColor: colors.background,
            borderColor: uncertain ? colors.warning : colors.outline,
            color: colors.text,
          },
          uncertain && styles.unsureInput,
          multiline && styles.multiline,
        ]}
        textAlignVertical={multiline ? 'top' : 'center'}
      />
    </View>
  );
}

function Chip({
  colors,
  label,
  accessibilityLabel,
  selected,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  accessibilityLabel: string;
  selected: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityLabel={accessibilityLabel}
      accessibilityRole="radio"
      accessibilityState={{ selected, checked: selected }}
      onPress={onPress}
      style={({ pressed }) => [
        styles.chip,
        {
          borderColor: selected ? colors.primary : colors.outline,
          backgroundColor: selected ? colors.primarySoft : colors.surface,
        },
        pressed && styles.pressed,
      ]}
    >
      <Text
        style={[
          styles.chipText,
          { color: selected ? colors.primary : colors.text },
        ]}
      >
        {label}
      </Text>
    </Pressable>
  );
}

function ActionButton({
  colors,
  label,
  accessibilityLabel,
  icon,
  disabled,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  accessibilityLabel: string;
  icon?: 'plus';
  disabled?: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityLabel={accessibilityLabel}
      accessibilityRole="button"
      accessibilityState={{ disabled: Boolean(disabled) }}
      disabled={disabled}
      onPress={onPress}
      style={({ pressed }) => [
        styles.actionButton,
        { borderColor: colors.primary },
        disabled && styles.disabled,
        pressed && styles.pressed,
      ]}
    >
      {icon ? <Glyph name={icon} color={colors.primary} size={18} /> : null}
      <Text style={[styles.actionText, { color: colors.primary }]}>
        {label}
      </Text>
    </Pressable>
  );
}

function PrimaryButton({
  colors,
  label,
  accessibilityLabel,
  disabled,
  busy,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  accessibilityLabel: string;
  disabled?: boolean;
  busy?: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityLabel={accessibilityLabel}
      accessibilityRole="button"
      accessibilityState={{ disabled: Boolean(disabled), busy: Boolean(busy) }}
      disabled={disabled}
      onPress={onPress}
      style={({ pressed }) => [
        styles.primaryButton,
        { backgroundColor: colors.primary },
        disabled && styles.disabled,
        pressed && styles.pressed,
      ]}
    >
      {busy ? <ActivityIndicator color={colors.onPrimary} /> : null}
      <Text style={[styles.primaryText, { color: colors.onPrimary }]}>
        {label}
      </Text>
    </Pressable>
  );
}

/** Compares what a draft was sent with to what the cards say now. */
function contentOf(rows: Item[], date: string) {
  try {
    return JSON.stringify(
      rows
        .filter(item => item.status !== 'saved')
        .map(item => toMedicationRequest(item.draft, date)),
    );
  } catch {
    // An unfinished date cannot be what was sent.
    return '';
  }
}

function createBatchId() {
  return `rn-ocr-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.md },
  card: { borderRadius: radius.lg, padding: spacing.md, gap: spacing.sm },
  sectionTitle: typography.title,
  helper: { ...typography.bodySmall, flexShrink: 1 },
  privacyRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.xs },
  scanActions: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  label: typography.label,
  textArea: {
    ...typography.body,
    minHeight: 140,
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.sm,
  },
  counter: { ...typography.bodySmall, textAlign: 'right' },
  aiBox: {
    borderTopWidth: 1,
    marginTop: spacing.xs,
    paddingTop: spacing.sm,
    gap: spacing.sm,
  },
  consentRow: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  checkbox: {
    width: 24,
    height: 24,
    borderRadius: 6,
    borderWidth: 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  consentText: { ...typography.bodySmall, flex: 1 },
  feedback: typography.bodySmall,
  caution: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: spacing.sm,
    borderRadius: radius.md,
    padding: spacing.sm,
  },
  cautionText: { ...typography.bodySmall, flex: 1 },
  draft: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.sm,
    gap: spacing.sm,
  },
  savedDraft: { flexDirection: 'row', alignItems: 'center', minHeight: 48 },
  savedText: { ...typography.label, flex: 1 },
  draftHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
  draftTitle: { ...typography.label, flex: 1 },
  removeButton: {
    minHeight: 48,
    minWidth: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  removeText: typography.label,
  suggestion: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.xs,
  },
  suggestionButton: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  field: { gap: spacing.xs },
  fieldLabelRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.xs,
  },
  unsureTag: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xxs,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.xs,
  },
  unsureText: typography.bodySmall,
  unsureInput: { borderWidth: 2 },
  input: {
    ...typography.body,
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.sm,
  },
  multiline: { minHeight: 76, paddingTop: spacing.sm },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  chip: {
    minHeight: 48,
    minWidth: 64,
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  chipText: typography.label,
  actionButton: {
    paddingVertical: spacing.xs,
    minHeight: 48,
    flexGrow: 1,
    flexDirection: 'row',
    borderWidth: 1,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
    paddingHorizontal: spacing.md,
  },
  actionText: typography.label,
  primaryButton: {
    paddingVertical: spacing.xs,
    minHeight: 52,
    flexDirection: 'row',
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.sm,
    paddingHorizontal: spacing.lg,
  },
  primaryText: typography.label,
  pressed: { opacity: 0.78 },
  disabled: { opacity: 0.55 },
});
