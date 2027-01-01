import React, { useRef, useState } from 'react';
import {
  ActivityIndicator,
  Keyboard,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import type { ActionDraft } from '../api/actionDrafts';
import type { AgentRun } from '../api/agent';
import { AgentDraftCard } from '../components/AgentDraftCard';
import { CareButton } from '../components/CareCardParts';
import { SafetyActions } from '../components/SafetyActions';
import {
  cardSurface,
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { useAgentRun } from './useAgentRun';

const MAX_FOLLOW_UPS = 3;
const FIND_DOCTOR = 'Tìm bác sĩ còn chỗ ngày mai';
/** These are sent as they are, so they never name the person. */
const STARTERS = [
  'Hôm nay uống thuốc gì?',
  'Tuần này có liều nào chưa ghi nhận?',
  FIND_DOCTOR,
];
const PRESCRIPTION_STARTERS = [
  'Đơn này có gì cần lưu ý?',
  'Bắt đầu đơn này từ ngày mai',
  FIND_DOCTOR,
];

/** The conversation itself. Removing it stops the agent and forgets everything. */
export function AgentConversation({
  colors,
  accessToken,
  profileId,
  familyId,
  profileName,
  prescriptionDraftId,
  onPrescriptionDraft,
  onConsentLost,
  onOpenBooking,
  onOpenSchedule,
  onEditPrescription,
  onMedicationSaved,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId: number;
  familyId?: number | null;
  profileName: string;
  prescriptionDraftId?: number;
  onPrescriptionDraft: (draftId: number | undefined) => void;
  onConsentLost: () => void;
  onOpenBooking: () => void;
  onOpenSchedule: () => void;
  onEditPrescription?: (draftId: number) => void;
  onMedicationSaved: () => void;
}) {
  const [text, setText] = useState('');
  const [draftTypes, setDraftTypes] = useState<
    Record<number, ActionDraft['type']>
  >({});
  const agent = useAgentRun({
    accessToken,
    profileId,
    familyId,
    prescriptionDraftId,
    onPrescriptionLost: () => onPrescriptionDraft(undefined),
    onConsentLost,
  });
  const { turns, isRunning } = agent;
  const list = useRef<React.ComponentRef<typeof ScrollView>>(null);
  const lastTurnTop = useRef(0);
  const scrollsToTurn = useRef(false);

  const draftIds = turns.flatMap(turn => turn.run?.draftIds ?? []);
  const isSuperseded = (id: number) =>
    draftIds
      .slice(draftIds.indexOf(id) + 1)
      .some(later => draftTypes[later] === draftTypes[id]);
  function remember({ id, type, status }: ActionDraft) {
    setDraftTypes(current => ({ ...current, [id]: type }));
    // It replaced the scan's own draft, also for the next conversation.
    if (type === 'MEDICATION_BATCH' && status === 'PENDING') {
      onPrescriptionDraft(id);
    }
  }

  function ask(question: string) {
    if (!question.trim() || isRunning) return;
    scrollsToTurn.current = true;
    Keyboard.dismiss(); // A draft and its button need the whole screen.
    agent.send(question);
    setText('');
  }

  const small = [styles.small, { color: colors.textSecondary }];

  const chips = (questions: string[]) => (
    <View style={styles.chips}>
      {questions.map(question => (
        <Pressable
          key={question}
          accessibilityRole="button"
          accessibilityLabel={`Hỏi: ${question}`}
          onPress={() => ask(question)}
          style={({ pressed }) => [
            styles.chip,
            { backgroundColor: colors.surface, borderColor: colors.outline },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.chipText, { color: colors.primary }]}>
            {question}
          </Text>
        </Pressable>
      ))}
    </View>
  );

  function answer(run: AgentRun, isLast: boolean) {
    if (run.status === 'CANCELLED') return <Text style={small}>Đã dừng.</Text>;
    if (run.needsEmergency) {
      return (
        <View
          accessibilityRole="alert"
          accessibilityLiveRegion="assertive"
          style={[
            styles.card,
            styles.emergency,
            {
              backgroundColor: domainColors.danger.surface,
              borderColor: domainColors.danger.primary,
            },
          ]}
        >
          <Text
            style={[styles.warning, { color: domainColors.danger.primary }]}
          >
            Cần cấp cứu ngay
          </Text>
          <Text
            selectable
            style={[styles.body, { color: domainColors.danger.primary }]}
          >
            {run.reply}
          </Text>
          <SafetyActions actions={['go_emergency']} colors={colors} />
        </View>
      );
    }
    return (
      <>
        <View
          accessibilityLiveRegion="polite"
          style={[styles.card, cardSurface(colors)]}
        >
          <Text selectable style={[styles.body, { color: colors.text }]}>
            {run.reply}
          </Text>
          {run.incomplete ? (
            <Text style={small}>
              Trợ lý chưa xem được hết dữ liệu nên câu trả lời có thể thiếu.
            </Text>
          ) : null}
        </View>
        {run.draftIds.map(id => (
          <AgentDraftCard
            key={id}
            colors={colors}
            accessToken={accessToken}
            profileId={profileId}
            familyId={familyId}
            profileName={profileName}
            draftId={id}
            isSuperseded={isSuperseded(id)}
            onLoaded={remember}
            onEditPrescription={onEditPrescription}
            onOpenSchedule={onOpenSchedule}
            onMedicationSaved={onMedicationSaved}
          />
        ))}
        {run.needsDoctor && run.draftIds.length === 0 ? (
          <SafetyActions
            actions={['book_doctor']}
            colors={colors}
            onOpenBooking={onOpenBooking}
          />
        ) : null}
        {isLast && !isRunning && run.followUpQuestions.length > 0
          ? chips(run.followUpQuestions.slice(0, MAX_FOLLOW_UPS))
          : null}
      </>
    );
  }

  return (
    <>
      <ScrollView
        ref={list}
        style={styles.list}
        contentContainerStyle={styles.content}
        keyboardShouldPersistTaps="handled"
        onContentSizeChange={() => {
          // The question stays on top, so the answer reads from its start.
          if (!scrollsToTurn.current) return;
          list.current?.scrollTo({
            y: Math.max(0, lastTurnTop.current - spacing.sm),
            animated: true,
          });
        }}
        onScrollBeginDrag={() => {
          scrollsToTurn.current = false;
        }}
      >
        {turns.length === 0 ? (
          <>
            <Text style={[styles.heading, { color: colors.text }]}>
              {`Bạn cần giúp gì cho ${profileName}?`}
            </Text>
            <Text style={small}>
              Trợ lý xem lịch, tìm bác sĩ và soạn sẵn phiếu. Bạn xác nhận thì
              app mới lưu hoặc gửi. Trợ lý không chẩn đoán và không thay bác sĩ.
            </Text>
            {chips(prescriptionDraftId ? PRESCRIPTION_STARTERS : STARTERS)}
          </>
        ) : null}
        {turns.map((turn, index) => {
          const isLast = index === turns.length - 1;
          return (
            <View
              key={turn.key}
              style={styles.turn}
              onLayout={event => {
                if (isLast) lastTurnTop.current = event.nativeEvent.layout.y;
              }}
            >
              <View
                style={[styles.question, { backgroundColor: colors.primary }]}
              >
                <Text
                  selectable
                  accessibilityLabel={`Bạn hỏi: ${turn.question}`}
                  style={[styles.body, { color: colors.onPrimary }]}
                >
                  {turn.question}
                </Text>
              </View>
              {turn.lostPrescription ? (
                <Text style={small}>
                  Đơn vừa quét không còn kèm theo câu hỏi vì đã được lưu, thay
                  hoặc hết hạn.
                </Text>
              ) : null}
              {turn.run ? answer(turn.run, isLast) : null}
              {isLast && isRunning ? (
                <View
                  accessibilityLiveRegion="polite"
                  style={[styles.card, styles.working, cardSurface(colors)]}
                >
                  <ActivityIndicator color={colors.primary} />
                  <Text
                    style={[
                      styles.body,
                      styles.grow,
                      { color: colors.textSecondary },
                    ]}
                  >
                    {agent.isReconnecting
                      ? 'Mất kết nối, đang thử lại…'
                      : agent.stageText}
                  </Text>
                </View>
              ) : null}
              {turn.error ? (
                <>
                  <Text
                    accessibilityRole="alert"
                    style={[styles.body, { color: colors.error }]}
                  >
                    {turn.error}
                  </Text>
                  {isLast && turn.canRetry ? (
                    <CareButton
                      colors={colors}
                      label="Gửi lại"
                      accessibilityLabel="Gửi lại câu hỏi"
                      variant="outline"
                      onPress={agent.retry}
                    />
                  ) : null}
                  {/* The server never saw a warning sign in this question. */}
                  {isLast ? (
                    <SafetyActions actions={['go_emergency']} colors={colors} />
                  ) : null}
                </>
              ) : null}
            </View>
          );
        })}
      </ScrollView>
      <View
        style={[
          styles.composer,
          { backgroundColor: colors.surface, borderTopColor: colors.border },
        ]}
      >
        <TextInput
          accessibilityLabel="Câu hỏi của bạn"
          maxLength={4000}
          multiline
          onChangeText={setText}
          placeholder="Nhập câu hỏi…"
          placeholderTextColor={colors.textMuted}
          style={[
            styles.input,
            {
              color: colors.text,
              backgroundColor: colors.background,
              borderColor: colors.outline,
            },
          ]}
          value={text}
        />
        {isRunning ? (
          <CareButton
            colors={colors}
            label="Dừng"
            accessibilityLabel="Dừng trợ lý"
            variant="outline"
            onPress={agent.stop}
          />
        ) : (
          <CareButton
            colors={colors}
            label="Gửi"
            accessibilityLabel="Gửi câu hỏi"
            disabled={!text.trim()}
            onPress={() => ask(text)}
          />
        )}
      </View>
    </>
  );
}

const styles = StyleSheet.create({
  list: { flex: 1 },
  content: { padding: spacing.md, gap: spacing.md },
  turn: { gap: spacing.sm },
  question: {
    alignSelf: 'flex-end',
    maxWidth: '86%',
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
  },
  card: { padding: spacing.md, gap: spacing.xs },
  emergency: { borderWidth: 1, borderRadius: radius.md },
  warning: typography.title,
  working: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  grow: { flex: 1 },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  chip: {
    minHeight: 48,
    maxWidth: '100%',
    justifyContent: 'center',
    borderRadius: radius.pill,
    borderWidth: 1,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  chipText: { ...typography.label, flexShrink: 1 },
  composer: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    gap: spacing.xs,
    borderTopWidth: StyleSheet.hairlineWidth,
    padding: spacing.sm,
  },
  input: {
    ...typography.body,
    flex: 1,
    minHeight: 48,
    maxHeight: 148,
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
  },
  heading: typography.section,
  body: typography.body,
  small: typography.bodySmall,
  pressed: { opacity: 0.76 },
});
