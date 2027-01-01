import React, { useEffect, useRef, useState } from 'react';
import { ActivityIndicator, View } from 'react-native';
import { getActionDraft, type ActionDraft } from '../api/actionDrafts';
import { spacing, type MediCareColors } from '../theme/tokens';
import { AgentMedicationCard } from './AgentMedicationCard';
import { CareButton, CareNotice } from './CareCardParts';
import { FollowUpCard } from './FollowUpCard';

/**
 * A draft from an answer, by its number. Only a draft that still waits and
 * was not replaced further down can be confirmed.
 */
export function AgentDraftCard({
  colors,
  accessToken,
  profileId,
  familyId,
  profileName,
  draftId,
  isSuperseded,
  onLoaded,
  onEditPrescription,
  onOpenSchedule,
  onMedicationSaved,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId: number;
  familyId?: number | null;
  profileName: string;
  draftId: number;
  /** A later answer holds another draft of the same kind. */
  isSuperseded: boolean;
  /** Tells the conversation what this draft is. */
  onLoaded: (draft: ActionDraft) => void;
  onEditPrescription?: (draftId: number) => void;
  onOpenSchedule: () => void;
  onMedicationSaved: () => void;
}) {
  const [draft, setDraft] = useState<ActionDraft>();
  const [hasFailed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [isSent, setSent] = useState(false);
  const latest = useRef({ accessToken, onLoaded, onMedicationSaved, isSent });
  latest.current = { accessToken, onLoaded, onMedicationSaved, isSent };

  // Read again once replaced: the answer to a sent booking may have been lost.
  useEffect(() => {
    if (latest.current.isSent) return;
    let active = true;
    setFailed(false);
    getActionDraft(latest.current.accessToken, draftId, familyId)
      .then(value => {
        if (!active) return;
        setDraft(value);
        latest.current.onLoaded(value);
        // The answer to an earlier save may have been lost.
        if (value.type === 'MEDICATION_BATCH' && value.status === 'CONFIRMED') {
          latest.current.onMedicationSaved();
        }
      })
      .catch(() => active && setFailed(true));
    return () => {
      active = false;
    };
  }, [draftId, familyId, isSuperseded, attempt]);

  const close = () =>
    setDraft(current => current && { ...current, status: 'EXPIRED' });

  if (!draft) {
    return hasFailed ? (
      <CareButton
        colors={colors}
        label="Chưa tải được phiếu. Thử lại"
        variant="outline"
        onPress={() => setAttempt(count => count + 1)}
      />
    ) : (
      <ActivityIndicator
        accessibilityLabel="Đang tải phiếu"
        color={colors.primary}
      />
    );
  }

  if (draft.type === 'MEDICATION_BATCH' && draft.status === 'CONFIRMED') {
    const count = draft.medications?.length ?? draft.resultIds.length;
    return (
      <View style={{ gap: spacing.sm }}>
        <CareNotice
          colors={colors}
          tone="success"
        >{`Đã lưu ${count} thuốc cho ${profileName}.`}</CareNotice>
        <CareButton
          colors={colors}
          label="Xem lịch thuốc"
          variant="outline"
          onPress={onOpenSchedule}
        />
      </View>
    );
  }
  if (draft.status === 'CONFIRMED') {
    return (
      <CareNotice
        colors={colors}
        tone="success"
      >{`Đã gửi yêu cầu khám cho ${profileName}, chờ bác sĩ xác nhận.`}</CareNotice>
    );
  }
  if (isSuperseded && !isSent) {
    return (
      <CareNotice colors={colors} tone="plain">
        Phiếu này đã được thay bằng phiếu mới bên dưới.
      </CareNotice>
    );
  }
  if (draft.status !== 'PENDING') {
    return (
      <CareNotice colors={colors} tone="plain">
        Phiếu này không còn dùng được. Bạn nhờ trợ lý soạn lại nhé.
      </CareNotice>
    );
  }
  if (draft.type === 'MEDICATION_BATCH') {
    return (
      <AgentMedicationCard
        colors={colors}
        accessToken={accessToken}
        profileId={profileId}
        familyId={familyId}
        profileName={profileName}
        draft={draft}
        onSaved={saved => {
          setDraft({ ...draft, ...saved, status: 'CONFIRMED' });
          onMedicationSaved();
        }}
        onClosed={close}
        onEdit={
          onEditPrescription ? () => onEditPrescription(draftId) : undefined
        }
      />
    );
  }
  const suggestion = draft.followUp?.suggestion;
  return suggestion ? (
    <FollowUpCard
      colors={colors}
      accessToken={accessToken}
      profileId={profileId}
      familyId={familyId}
      profileName={profileName}
      prepared={{
        draftId,
        suggestion,
        onSent: () => setSent(true),
        onClosed: close,
      }}
    />
  ) : null;
}
