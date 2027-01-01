import React, {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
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
import { CareButton, CareNotice, CheckRow } from '../components/CareCardParts';
import { FollowUpCard } from '../components/FollowUpCard';
import { DrugAllergyEditor } from '../components/DrugAllergyEditor';
import {
  PrescriptionCheckNotes,
  PrescriptionMedicineCard,
} from '../components/PrescriptionCheckCard';
import { PrescriptionDraftEditor } from '../components/PrescriptionDraftEditor';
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
import {
  parseFollowUp,
  parsePrescriptionDate,
  type FollowUp,
} from './followUpParse';
import { displayIsoDate, todayLocalIsoDate } from './localCalendarDate';
import { sharedIngredientWarnings } from './medicineCatalog';
import {
  draftsFromAi,
  draftProblem,
  draftSummary,
  emptyDraft,
  isSplitSchedule,
  needsCheck,
  parsePrescriptionText,
  stripPersonalLines,
  toMedicationRequest,
  type OcrDraft,
} from './ocrParse';
import {
  assessScanQuality,
  replacesMostOf,
  type ScanQuality,
} from './ocrQuality';
import { useAllergyTicks } from './useAllergyTicks';
import { usePrescriptionDraft } from './usePrescriptionDraft';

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
 * The server compares the list with the profile as soon as no card is open.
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
  onAskAgent,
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
  /** Opens the care agent with the checked prescription. */
  onAskAgent?: (draftId: number) => void;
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
  // Both end together with their outcome: ending sooner would start a check
  // of medicines that were just saved or just failed.
  const [isChecking, setChecking] = useState(false);
  const [showProblems, setShowProblems] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [pendingScan, setPendingScan] = useState<PendingScan | null>(null);
  /** The photo the cards were read from; null for typed or pasted text. */
  const [imageUri, setImageUri] = useState<string | null>(null);
  const nextKey = useRef(1);
  const [batchId, setBatchId] = useState(createBatchId);
  /** The medicines whose fields are open; the others show one line. */
  const [openKeys, setOpenKeys] = useState<number[]>([]);
  /** The recognised text, splitting it again and the AI option. */
  const [isSourceOpen, setSourceOpen] = useState(false);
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
  /** The medicines that could not be checked, so it is not tried in a loop. */
  const [checkFailure, setCheckFailure] = useState<{
    content: string;
    message: string;
  }>();
  const check = usePrescriptionDraft({ accessToken, profileId, familyId });
  // A check runs while the cards can still change; it needs the latest ones.
  const latest = useRef({ batchId, items });
  latest.current = { batchId, items };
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
            setOpenKeys(keysToCheck(saved.items));
            // A draft the server no longer has cannot be replaced.
            setDraftId(earlier ? saved.draftId : undefined);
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
    check.close();
    setOpenKeys([]);
    setCheckFailure(undefined);
    setBatchId(createBatchId());
    setInitialDate(todayLocalIsoDate());
    setItems([]);
    setImageUri(null);
    setDraftId(undefined);
    setDraftContent(undefined);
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
  const pending = items.filter(item => item.status !== 'saved');
  const isOpen = (item: Item) =>
    item.status !== 'saved' && openKeys.includes(item.key);
  const openCount = items.filter(isOpen).length;
  const isReviewing = hasSplit && !pendingScan;
  const content = careAgentEnabled ? contentOf(items, initialDate) : '';
  /** Only a result for exactly the medicines on the screen counts. */
  const found =
    check.draft?.check && draftContent === content && openCount === 0
      ? check.draft.check
      : null;
  const { matches, acknowledged, hasAllTicks, toggle } = useAllergyTicks(found);
  const failure =
    checkFailure?.content === content && openCount === 0 ? checkFailure : null;
  const shouldCheck =
    careAgentEnabled &&
    Boolean(profileId) &&
    ready &&
    isReviewing &&
    !isScanning &&
    !isParsing &&
    !isDeclaringAllergies &&
    pending.length > 0 &&
    openCount === 0 &&
    pending.every(item => !draftProblem(item.draft)) &&
    !found &&
    !failure &&
    !isChecking &&
    !isSaving;
  const cardDrafts = items.map(item => item.draft);
  const splitNotes = cardDrafts.map((draft, index) =>
    isSplitSchedule(cardDrafts, index)
      ? `Đơn ghi liều khác nhau theo buổi nên app tách thành ${draft.splitInto} lịch.`
      : undefined,
  );
  // The other schedules of a split medicine are not a second medicine.
  const sharedWarnings = cardDrafts.map(
    (draft, index) =>
      sharedIngredientWarnings(
        cardDrafts.map((other, otherIndex) =>
          splitNotes[index] &&
          otherIndex !== index &&
          other.medicineName.trim() === draft.medicineName.trim()
            ? ''
            : other.medicineName,
        ),
      )[index],
  );

  function showDrafts(drafts: OcrDraft[], sourceText: string) {
    const today = todayLocalIsoDate();
    const rows: Item[] = drafts.map(draft => ({
      key: nextKey.current++,
      draft,
      status: 'pending',
    }));
    check.close();
    setCheckFailure(undefined);
    setOpenKeys(keysToCheck(rows));
    setSourceOpen(rows.length === 0);
    setBatchId(createBatchId());
    setInitialDate(today);
    setDraftId(undefined);
    setDraftContent(undefined);
    setFollowUpClosed(false);
    setFollowUp(
      careAgentEnabled ? parseFollowUp(sourceText, today) : undefined,
    );
    setPrescriptionDate(
      careAgentEnabled ? parsePrescriptionDate(sourceText, today) : undefined,
    );
    setRestored(false);
    setItems(rows);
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
        setSourceOpen(true);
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
    showDrafts(parsePrescriptionText(clipped), clipped);
  }

  function split() {
    if (!rawText.trim()) {
      setError('Vui lòng nhập nội dung toa thuốc trước khi tách.');
      return;
    }
    setError(null);
    setNotice(null);
    showDrafts(parsePrescriptionText(rawText), rawText);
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
      showDrafts(result.flatMap(draftsFromAi), rawText);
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
    const key = nextKey.current++;
    setItems(current => [
      ...current,
      { key, draft: emptyDraft(), status: 'pending' },
    ]);
    setOpenKeys(current => [...current, key]);
  }

  /** Closes checked medicines; one that still lacks something stays open. */
  function closeCards(keys: number[]) {
    const rows = items.filter(item => keys.includes(item.key));
    const closing = rows
      .filter(item => !draftProblem(item.draft))
      .map(item => item.key);
    setError(null);
    setShowProblems(closing.length < rows.length);
    setOpenKeys(current => current.filter(key => !closing.includes(key)));
    setItems(current =>
      current.map(item =>
        closing.includes(item.key)
          ? {
              ...item,
              draft: {
                ...item.draft,
                needsReview: false,
                uncertainFields: undefined,
              },
            }
          : item,
      ),
    );
  }

  /** The medicines to send, or null after saying what is still missing. */
  function reviewedItems() {
    if (!profileId) {
      setError('Chưa chọn hồ sơ để lưu lịch thuốc.');
      return null;
    }
    if (pending.length === 0) {
      setError('Chưa có thuốc để lưu vào lịch.');
      return null;
    }
    const problems = pending.filter(item => draftProblem(item.draft));
    if (problems.length > 0) {
      setShowProblems(true);
      setOpenKeys(current => [...current, ...problems.map(item => item.key)]);
      setError(
        `Còn ${problems.length} thuốc cần sửa trước khi lưu. Xem ghi chú đỏ ở từng thuốc.`,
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
      const position =
        item.status === 'saved'
          ? -1
          : names.indexOf(item.draft.medicineName.trim());
      if (position < 0) return item;
      names.splice(position, 1);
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
    setChecking(true);
    setCheckFailure(undefined);
    // Medicines scanned meanwhile are another prescription: a late answer
    // about these ones must not touch them.
    const isSamePrescription = () => latest.current.batchId === batchId;
    const answer = await check.prepare(
      pending.map(item => toMedicationRequest(item.draft, initialDate)),
      draftId,
      async id => {
        if (!isSamePrescription()) return;
        setDraftId(id);
        setDraftContent(content);
        await store?.save(serialize(latest.current.items, id, content));
      },
    );
    setChecking(false);
    if (!answer || !isSamePrescription()) return;
    if (answer.outcome === 'alreadySaved') {
      const rows = latest.current.items;
      applySaved(
        rows,
        answer.draft,
        contentOf(rows, initialDate) !== draftContent,
      );
    } else if (answer.outcome === 'failed') {
      setCheckFailure({ content, message: answer.message });
    }
  }
  const startCheck = useRef(checkPrescription);
  startCheck.current = checkPrescription;
  useEffect(() => {
    if (shouldCheck) startCheck.current();
  }, [shouldCheck]);

  async function saveChecked() {
    if (!found || !hasAllTicks || isSaving) return;
    setSaving(true);
    setError(null);
    setNotice(null);
    const answer = await check.confirm(matches);
    if (!answer) return; // Another press is already saving.
    setSaving(false);
    if (answer.outcome === 'saved') {
      const rows = applySaved(items, answer.draft);
      if (rows.every(item => item.status === 'saved')) {
        await store?.save(null).catch(() => setPersistError(true));
      }
    } else if (answer.outcome === 'expired') {
      // Without a draft the medicines are checked again by themselves.
      setDraftId(undefined);
      setError(
        'Bản đối chiếu cũ đã hết hạn nên app đối chiếu lại. Xem kết quả rồi bấm lưu.',
      );
    }
  }

  function leaveAllergies() {
    // The check was made for the old allergies: drop it to get a new one.
    check.close();
    setDeclaringAllergies(false);
  }

  async function saveAll() {
    if (isSaving || savingRef.current || !ready) return;
    const toSave = reviewedItems();
    if (!toSave || !profileId) return;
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
    for (const item of toSave) {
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
        if (saved < toSave.length) {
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
    if (saved === toSave.length) {
      await store?.save(null).catch(() => setPersistError(true));
      setNotice(`Đã thêm ${saved} thuốc vào lịch thuốc.`);
    }
  }

  const profile = profileName ?? 'hồ sơ này';
  const startDate = pending
    .map(item => item.draft.firstDate ?? initialDate)
    .sort()[0];
  const goBack = isSaving
    ? undefined
    : isDeclaringAllergies
    ? leaveAllergies
    : onBack;

  const sourceCard = (
    <View style={[styles.card, cardSurface(colors)]}>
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
      {!isSourceOpen ? (
        <CareButton
          colors={colors}
          label="Nhập chữ trên đơn"
          variant="link"
          onPress={() => setSourceOpen(true)}
        />
      ) : (
        <>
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
          <ActionButton
            colors={colors}
            label="Tách thành danh sách thuốc"
            accessibilityLabel="Tách danh sách thuốc"
            onPress={split}
          />
          {aiAvailable ? (
            <View style={[styles.aiBox, { borderColor: colors.border }]}>
              <Text style={[styles.helper, { color: colors.textSecondary }]}>
                Đơn viết tay hoặc khó đọc? Có thể nhờ AI tách. Chỉ phần chữ được
                gửi đi, đã bỏ các dòng họ tên, tuổi, địa chỉ.
              </Text>
              <CheckRow
                colors={colors}
                label="Tôi đồng ý gửi nội dung đơn cho AI để tách thuốc."
                accessibilityLabel="Đồng ý cho phép AI xử lý dữ liệu y tế"
                checked={consentGiven}
                onPress={() => setConsentGiven(current => !current)}
              />
              <ActionButton
                colors={colors}
                label={isParsing ? 'Đang phân tích…' : 'Phân tích bằng AI'}
                accessibilityLabel="Phân tích toa thuốc"
                disabled={isParsing}
                onPress={analyzeWithAi}
              />
            </View>
          ) : null}
        </>
      )}
    </View>
  );

  const footer =
    !isReviewing || items.length === 0 ? null : allSaved ? (
      onDone ? (
        <CareButton colors={colors} label="Xem lịch thuốc" onPress={onDone} />
      ) : null
    ) : careAgentEnabled && openCount > 0 ? (
      <CareButton
        colors={colors}
        label={`Đã rà xong ${openCount} thuốc đang mở`}
        onPress={() => closeCards(openKeys)}
      />
    ) : (
      <>
        {failure ? (
          <>
            <Text
              accessibilityRole="alert"
              style={[styles.helper, { color: colors.error }]}
            >
              {failure.message}
            </Text>
            <CareButton
              colors={colors}
              label="Thử lại"
              accessibilityLabel="Thử đối chiếu lại"
              variant="outline"
              onPress={() => setCheckFailure(undefined)}
            />
          </>
        ) : !profileId ? (
          <Text style={[styles.helper, { color: colors.error }]}>
            Chưa chọn hồ sơ để lưu lịch thuốc.
          </Text>
        ) : found && !hasAllTicks ? (
          <Text style={[styles.helper, { color: colors.textSecondary }]}>
            Tick xác nhận ở từng thuốc khớp dị ứng để lưu.
          </Text>
        ) : null}
        {check.error ? (
          <Text
            accessibilityRole="alert"
            style={[styles.helper, { color: colors.error }]}
          >
            {check.error}
          </Text>
        ) : null}
        <CareButton
          colors={colors}
          label={
            isSaving
              ? 'Đang lưu…'
              : careAgentEnabled && profileId && !found && !failure
              ? 'Đang đối chiếu…'
              : `Lưu ${pending.length} thuốc vào lịch`
          }
          accessibilityLabel={`Lưu ${pending.length} thuốc vào lịch`}
          disabled={
            !profileId || (careAgentEnabled && (!found || !hasAllTicks))
          }
          busy={
            isSaving ||
            (careAgentEnabled && Boolean(profileId) && !found && !failure)
          }
          onPress={careAgentEnabled ? saveChecked : saveAll}
        />
        {onAskAgent && found && check.draft && !isSaving ? (
          <CareButton
            colors={colors}
            label="Hỏi trợ lý về đơn này"
            variant="link"
            fillsRow
            onPress={() => onAskAgent(check.draft!.id)}
          />
        ) : null}
      </>
    );

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      style={[styles.root, { backgroundColor: colors.background }]}
    >
      <ScreenHeader
        colors={colors}
        title={
          isDeclaringAllergies
            ? 'Dị ứng thuốc'
            : offersFollowUp
            ? `Đã lưu ${items.length} thuốc`
            : isReviewing && items.length > 0
            ? `Đơn của ${profile}`
            : 'Quét đơn thuốc'
        }
        subtitle={
          isReviewing && startDate && !isDeclaringAllergies
            ? `${pending.length} thuốc · bắt đầu ${displayIsoDate(startDate)}`
            : profileName
            ? `Lịch thuốc của ${profileName}`
            : undefined
        }
        onBack={goBack}
      />
      {!ready ? (
        <View style={styles.content}>
          {restoreFailed ? (
            <ActionButton
              colors={colors}
              label="Thử mở lại bản nháp"
              accessibilityLabel="Thử mở lại bản nháp"
              onPress={() => {
                setRestoreFailed(false);
                setRetry(n => n + 1);
              }}
            />
          ) : (
            <ActivityIndicator />
          )}
        </View>
      ) : isDeclaringAllergies && profileId ? (
        <ScrollView
          key="allergies"
          contentContainerStyle={styles.content}
          keyboardShouldPersistTaps="handled"
        >
          <View style={[styles.card, cardSurface(colors)]}>
            <DrugAllergyEditor
              colors={colors}
              accessToken={accessToken}
              profileId={profileId}
              familyId={familyId}
              profileName={profile}
              readOnly={false}
            />
          </View>
          <CareButton
            colors={colors}
            label="Quay lại đơn thuốc"
            variant="outline"
            onPress={leaveAllergies}
          />
        </ScrollView>
      ) : offersFollowUp && profileId ? (
        <ScrollView
          key="follow-up"
          contentContainerStyle={styles.content}
          keyboardShouldPersistTaps="handled"
        >
          {notice === SAVED_BEFORE_EDIT ? (
            <CareNotice colors={colors} tone="warning">
              {notice}
            </CareNotice>
          ) : null}
          <FollowUpCard
            colors={colors}
            accessToken={accessToken}
            profileId={profileId}
            familyId={familyId}
            profileName={profile}
            followUp={followUp}
            prescriptionDate={prescriptionDate}
            onDone={onDone ?? onBack}
            onSkip={() => setFollowUpClosed(true)}
          />
        </ScrollView>
      ) : (
        <>
          <ScrollView
            // Another prescription starts at its first medicine.
            key={batchId}
            pointerEvents={isSaving ? 'none' : 'auto'}
            style={styles.root}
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
            {!restored && (!isReviewing || items.length === 0)
              ? sourceCard
              : null}
            {error ? (
              <Text
                accessibilityRole="alert"
                style={[styles.feedback, { color: colors.error }]}
              >
                {error}
              </Text>
            ) : null}
            {notice ? (
              <CareNotice
                colors={colors}
                tone={
                  allSaved && notice !== SAVED_BEFORE_EDIT
                    ? 'success'
                    : 'warning'
                }
              >
                {notice}
              </CareNotice>
            ) : null}

            {/* While a poor photo waits for a decision, the cards of the
                previous photo would look like this one's. */}
            {isReviewing ? (
              <>
                {items.length === 0 ? (
                  <Text
                    accessibilityLiveRegion="polite"
                    style={[styles.helper, { color: colors.textSecondary }]}
                  >
                    Chưa nhận ra thuốc nào. Sửa chữ ở trên rồi tách lại, hoặc
                    thêm từng thuốc.
                  </Text>
                ) : !allSaved ? (
                  <View style={styles.reviewRow}>
                    <Text
                      accessibilityLiveRegion="polite"
                      style={[styles.helper, { color: colors.textSecondary }]}
                    >
                      So với đơn giấy trước khi lưu.
                    </Text>
                    {imageUri ? (
                      <OcrSourceImage
                        key={imageUri}
                        colors={colors}
                        uri={imageUri}
                      />
                    ) : null}
                  </View>
                ) : null}
                {found ? (
                  <PrescriptionCheckNotes
                    colors={colors}
                    check={found}
                    disabled={isSaving}
                    onDeclareAllergies={() => setDeclaringAllergies(true)}
                  />
                ) : null}
                {items.map((item, index) => {
                  if (isOpen(item)) {
                    return (
                      <PrescriptionDraftEditor
                        key={item.key}
                        colors={colors}
                        number={index + 1}
                        draft={item.draft}
                        hasFailed={item.status === 'failed'}
                        defaultDate={initialDate}
                        sharedWarning={sharedWarnings[index]}
                        splitNote={splitNotes[index]}
                        showProblem={showProblems}
                        onChange={patch => update(item.key, patch)}
                        onRemove={() => remove(item.key)}
                        onClose={() => closeCards([item.key])}
                      />
                    );
                  }
                  const position = pending.indexOf(item);
                  return (
                    <PrescriptionMedicineCard
                      key={item.key}
                      colors={colors}
                      number={index + 1}
                      name={item.draft.medicineName.trim()}
                      summary={draftSummary(item.draft)}
                      status={item.status}
                      findings={
                        found?.items.find(row => row.index === position)
                          ?.findings
                      }
                      warning={sharedWarnings[index]}
                      splitNote={splitNotes[index]}
                      isAcknowledged={acknowledged.includes(position)}
                      disabled={isSaving}
                      onAcknowledge={() => toggle(position)}
                      onEdit={() =>
                        setOpenKeys(current => [...current, item.key])
                      }
                    />
                  );
                })}
                {found?.items.some(item => item.findings.length === 0) ? (
                  <Text
                    style={[styles.helper, { color: colors.textSecondary }]}
                  >
                    {found.allergyStatus === 'NOT_DECLARED'
                      ? 'Thuốc không có ghi chú: không thấy trùng hoạt chất.'
                      : 'Thuốc không có ghi chú: không thấy trùng hoạt chất hoặc dị ứng đã khai.'}
                  </Text>
                ) : null}
                {!allSaved ? (
                  <View style={styles.reviewRow}>
                    <CareButton
                      colors={colors}
                      label="Thêm thuốc"
                      accessibilityLabel="Thêm thuốc khác"
                      variant="link"
                      onPress={add}
                    />
                    {!restored && items.length > 0 ? (
                      <CareButton
                        colors={colors}
                        label={
                          isSourceOpen ? 'Ẩn chữ đọc được' : 'Đọc chưa đúng?'
                        }
                        variant="link"
                        onPress={() => setSourceOpen(current => !current)}
                      />
                    ) : null}
                  </View>
                ) : null}
                {!restored && !allSaved && items.length > 0 && isSourceOpen
                  ? sourceCard
                  : null}
              </>
            ) : null}
          </ScrollView>
          {footer ? (
            <View
              style={[
                styles.footer,
                {
                  backgroundColor: colors.surface,
                  borderTopColor: colors.border,
                },
              ]}
            >
              {footer}
            </View>
          ) : null}
        </>
      )}
    </KeyboardAvoidingView>
  );
}

function ActionButton({
  colors,
  label,
  accessibilityLabel,
  disabled,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  accessibilityLabel: string;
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
      <Text style={[styles.actionText, { color: colors.primary }]}>
        {label}
      </Text>
    </Pressable>
  );
}

function keysToCheck(rows: Item[]) {
  return rows
    .filter(item => item.status !== 'saved' && needsCheck(item.draft))
    .map(item => item.key);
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
  feedback: typography.bodySmall,
  reviewRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'space-between',
    columnGap: spacing.md,
  },
  footer: {
    borderTopWidth: 1,
    paddingHorizontal: spacing.lg,
    paddingVertical: spacing.sm,
    gap: spacing.xs,
  },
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
  pressed: { opacity: 0.78 },
  disabled: { opacity: 0.55 },
});
