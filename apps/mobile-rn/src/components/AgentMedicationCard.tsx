import React, { useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import type { ActionDraft } from '../api/actionDrafts';
import type { MedicationCreateRequest } from '../api/medication';
import { displayIsoDate } from '../screens/localCalendarDate';
import { doseText } from '../screens/medicationDose';
import { useAllergyTicks } from '../screens/useAllergyTicks';
import { usePrescriptionDraft } from '../screens/usePrescriptionDraft';
import {
  cardSurface,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { CareButton } from './CareCardParts';
import {
  PrescriptionCheckNotes,
  PrescriptionMedicineCard,
} from './PrescriptionCheckCard';

const DAY_MS = 86_400_000;

/**
 * The medicines the agent prepared from a scanned prescription. Nothing is
 * saved until the user presses the button here.
 */
export function AgentMedicationCard({
  colors,
  accessToken,
  profileId,
  familyId,
  profileName,
  draft: prepared,
  onSaved,
  onClosed,
  onEdit,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId: number;
  familyId?: number | null;
  profileName: string;
  /** Must still be waiting for the user. */
  draft: ActionDraft;
  onSaved: (draft: ActionDraft) => void;
  /** The draft expired or was replaced, so it cannot be saved any more. */
  onClosed: () => void;
  /** Goes back to the scanned prescription. */
  onEdit?: () => void;
}) {
  const { draft, error, confirm } = usePrescriptionDraft({
    accessToken,
    profileId,
    familyId,
    initialDraft: prepared,
  });
  const [isSaving, setSaving] = useState(false);
  const { matches, acknowledged, hasAllTicks, toggle } = useAllergyTicks(
    draft?.check,
  );
  const medicines = draft?.medications ?? prepared.medications ?? [];
  const startDate = medicines.map(item => item.startDate).sort()[0];

  async function save() {
    setSaving(true);
    const answer = await confirm(matches);
    if (!answer) return; // Another press is already saving.
    setSaving(false);
    if (answer.outcome === 'saved') onSaved(answer.draft);
    else if (answer.outcome === 'expired') onClosed();
  }

  const small = [styles.small, { color: colors.textSecondary }];
  return (
    <View style={styles.root}>
      <View style={[styles.card, cardSurface(colors)]}>
        <Text style={small}>{`Lịch thuốc cho ${profileName} · chưa lưu`}</Text>
        <Text style={[styles.heading, { color: colors.text }]}>
          {`${medicines.length} thuốc${
            startDate ? `, bắt đầu ${displayIsoDate(startDate)}` : ''
          }`}
        </Text>
      </View>
      {draft?.check ? (
        <PrescriptionCheckNotes
          colors={colors}
          check={draft.check}
          disabled={isSaving}
          onDeclareAllergies={onEdit}
        />
      ) : null}
      {medicines.map((medicine, index) => (
        <PrescriptionMedicineCard
          key={index}
          colors={colors}
          number={index + 1}
          name={medicine.medicineName}
          summary={summaryOf(medicine, startDate)}
          status="pending"
          findings={
            draft?.check?.items.find(item => item.index === index)?.findings
          }
          isAcknowledged={acknowledged.includes(index)}
          disabled={isSaving}
          onAcknowledge={() => toggle(index)}
        />
      ))}
      {error ? (
        <Text
          accessibilityRole="alert"
          style={[styles.small, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : !hasAllTicks ? (
        <Text style={small}>
          Tick xác nhận ở từng thuốc khớp dị ứng để lưu.
        </Text>
      ) : null}
      <CareButton
        colors={colors}
        label={`Lưu ${medicines.length} thuốc cho ${profileName}`}
        disabled={!draft?.check || !hasAllTicks}
        busy={isSaving}
        onPress={save}
      />
      {onEdit ? (
        <CareButton
          colors={colors}
          label="Sửa trong đơn"
          variant="outline"
          disabled={isSaving}
          onPress={onEdit}
        />
      ) : null}
    </View>
  );
}

/** Such as "1 viên · 08:00, 20:00 · 5 ngày". */
function summaryOf(medicine: MedicationCreateRequest, firstDate?: string) {
  const { startDate, endDate } = medicine;
  return [
    doseText(medicine) ?? 'Chưa ghi liều',
    medicine.frequency === 'AS_NEEDED'
      ? 'Khi cần'
      : medicine.frequency === 'WEEKLY'
      ? 'Mỗi tuần'
      : null,
    medicine.timeSlots?.map(slot => slot.slice(0, 5)).join(', '),
    startDate !== firstDate ? `từ ${displayIsoDate(startDate)}` : null,
    endDate
      ? `${
          Math.round((Date.parse(endDate) - Date.parse(startDate)) / DAY_MS) + 1
        } ngày`
      : null,
  ]
    .filter(Boolean)
    .join(' · ');
}

const styles = StyleSheet.create({
  root: { gap: spacing.sm },
  card: {
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
    gap: spacing.xs,
  },
  heading: typography.section,
  small: typography.bodySmall,
});
