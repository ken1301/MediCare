import React, { useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import type { ActionDraft, CheckFinding } from '../api/actionDrafts';
import { displayIsoDate } from '../screens/localCalendarDate';
import {
  cardSurface,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { CareButton, CareNotice, CheckRow } from './CareCardParts';

const ACKNOWLEDGE = 'Tôi đã hỏi bác sĩ hoặc dược sĩ về thuốc này';

/**
 * What the server found when it compared a reviewed prescription with the
 * profile. Rules only: finding nothing is never worded as "safe".
 */
export function PrescriptionCheckCard({
  colors,
  draft,
  profileName,
  isSaving,
  error,
  onEdit,
  onDeclareAllergies,
  onConfirm,
}: {
  colors: MediCareColors;
  draft: ActionDraft;
  profileName: string;
  isSaving: boolean;
  error?: string | null;
  onEdit: () => void;
  onDeclareAllergies: () => void;
  /** Receives the medicines whose allergy match the user acknowledged. */
  onConfirm: (acknowledged: number[]) => void;
}) {
  const [ticks, setTicks] = useState<{ hash?: string; items: number[] }>({
    items: [],
  });
  const check = draft.check;
  if (!check) {
    return null;
  }
  // A tick only counts for the result it was given for.
  const acknowledged = ticks.hash === check.checkHash ? ticks.items : [];
  const matches = check.items.filter(hasAllergyMatch).map(item => item.index);
  const canSave = matches.every(index => acknowledged.includes(index));
  const notDeclared = check.allergyStatus === 'NOT_DECLARED';
  const startDate = (draft.medications ?? [])
    .map(medicine => medicine.startDate)
    .sort()[0];
  const secondary = { color: colors.textSecondary };

  function toggle(index: number) {
    setTicks({
      hash: check?.checkHash,
      items: acknowledged.includes(index)
        ? acknowledged.filter(item => item !== index)
        : [...acknowledged, index].sort((a, b) => a - b),
    });
  }

  return (
    <View style={styles.root}>
      <Text style={[styles.small, secondary]}>
        {`Đơn của ${profileName}${
          startDate ? ` · bắt đầu ${displayIsoDate(startDate)}` : ''
        }`}
      </Text>
      {notDeclared || check.allergyNote ? (
        <View style={[styles.card, cardSurface(colors)]}>
          {notDeclared ? (
            <>
              <CareNotice colors={colors} tone="neutral">
                Hồ sơ chưa khai dị ứng thuốc nên app chưa kiểm tra dị ứng.
              </CareNotice>
              <CareButton
                colors={colors}
                label="Khai dị ứng thuốc"
                variant="link"
                disabled={isSaving}
                onPress={onDeclareAllergies}
              />
            </>
          ) : null}
          {check.allergyNote ? (
            <>
              <Text style={[styles.name, { color: colors.text }]}>
                Ghi chú dị ứng, app chưa đối chiếu được
              </Text>
              <Text style={[styles.small, secondary]}>
                {`“${check.allergyNote}”`}
              </Text>
            </>
          ) : null}
        </View>
      ) : null}

      {check.items.map(item => (
        <View key={item.index} style={[styles.card, cardSurface(colors)]}>
          <Text style={[styles.name, { color: colors.text }]}>
            {item.medicineName}
          </Text>
          {item.findings.map((finding, position) => (
            <CareNotice
              key={position}
              colors={colors}
              tone={
                finding.code === 'ALLERGY_MATCH'
                  ? 'error'
                  : finding.code === 'UNKNOWN_MEDICINE'
                  ? 'neutral'
                  : 'warning'
              }
            >
              {findingText(finding)}
            </CareNotice>
          ))}
          {item.findings.length === 0 ? (
            <Text style={[styles.small, secondary]}>
              {notDeclared
                ? 'Không thấy trùng hoạt chất.'
                : 'Không thấy trùng hoạt chất hoặc dị ứng đã khai.'}
            </Text>
          ) : null}
          {matches.includes(item.index) ? (
            <CheckRow
              colors={colors}
              label={ACKNOWLEDGE}
              accessibilityLabel={`${ACKNOWLEDGE}: ${item.medicineName}`}
              checked={acknowledged.includes(item.index)}
              disabled={isSaving}
              onPress={() => toggle(item.index)}
            />
          ) : null}
        </View>
      ))}

      {check.uncheckedActiveMedicines.length > 0 ? (
        <View style={[styles.card, cardSurface(colors)]}>
          <Text style={[styles.small, secondary]}>
            {`Chưa đối chiếu được với thuốc đang uống: ${check.uncheckedActiveMedicines.join(
              '; ',
            )}.`}
          </Text>
        </View>
      ) : null}
      {error ? (
        <Text
          accessibilityRole="alert"
          style={[styles.small, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : null}
      {!canSave ? (
        <Text style={[styles.small, secondary]}>
          Tick xác nhận ở từng thuốc khớp dị ứng để lưu.
        </Text>
      ) : null}
      <CareButton
        colors={colors}
        label={`Lưu ${check.items.length} thuốc vào lịch`}
        disabled={!canSave}
        busy={isSaving}
        onPress={() => onConfirm(matches)}
      />
      <CareButton
        colors={colors}
        label="Sửa đơn"
        variant="outline"
        disabled={isSaving}
        onPress={onEdit}
      />
    </View>
  );
}

function hasAllergyMatch(item: { findings: CheckFinding[] }) {
  return item.findings.some(finding => finding.code === 'ALLERGY_MATCH');
}

function findingText(finding: CheckFinding) {
  const others = finding.otherMedicines.join(', ');
  switch (finding.code) {
    case 'ALLERGY_MATCH':
      return `Khớp dị ứng đã khai: ${finding.allergyLabel}. Hãy hỏi bác sĩ trước khi dùng.`;
    case 'DUPLICATE_ACTIVE':
      return `Cùng hoạt chất ${finding.ingredient} với ${others} đang uống.`;
    case 'DUPLICATE_IN_PRESCRIPTION':
      return `Cùng hoạt chất ${finding.ingredient} với ${others} trong đơn này.`;
    default:
      return 'Chưa kiểm tra được thuốc này.';
  }
}

const styles = StyleSheet.create({
  root: { gap: spacing.sm },
  card: { padding: spacing.md, gap: spacing.xs },
  name: typography.section,
  small: typography.bodySmall,
});
