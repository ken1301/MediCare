import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import type {
  CheckFinding,
  PrescriptionCheckResult,
} from '../api/actionDrafts';
import {
  cardSurface,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { CareButton, CareNotice, CheckRow } from './CareCardParts';

const ACKNOWLEDGE = 'Tôi đã hỏi bác sĩ hoặc dược sĩ về thuốc này';

/** What the check could not cover for the whole prescription. */
export function PrescriptionCheckNotes({
  colors,
  check,
  disabled,
  onDeclareAllergies,
}: {
  colors: MediCareColors;
  check: PrescriptionCheckResult;
  disabled: boolean;
  /** Left out where the profile's allergies cannot be declared. */
  onDeclareAllergies?: () => void;
}) {
  const notDeclared = check.allergyStatus === 'NOT_DECLARED';
  const small = [styles.small, { color: colors.textSecondary }];
  if (
    !notDeclared &&
    !check.allergyNote &&
    check.uncheckedActiveMedicines.length === 0
  ) {
    return null;
  }
  return (
    <View style={[styles.card, cardSurface(colors)]}>
      {notDeclared ? (
        <>
          <CareNotice colors={colors} tone="neutral">
            Hồ sơ chưa khai dị ứng thuốc nên app chưa kiểm tra dị ứng.
          </CareNotice>
          {onDeclareAllergies ? (
            <CareButton
              colors={colors}
              label="Khai dị ứng thuốc"
              variant="link"
              disabled={disabled}
              onPress={onDeclareAllergies}
            />
          ) : null}
        </>
      ) : null}
      {check.allergyNote ? (
        <>
          <Text style={[styles.name, { color: colors.text }]}>
            Ghi chú dị ứng, app chưa đối chiếu được
          </Text>
          <Text style={small}>{`“${check.allergyNote}”`}</Text>
        </>
      ) : null}
      {check.uncheckedActiveMedicines.length > 0 ? (
        <Text style={small}>
          {`Chưa đối chiếu được với thuốc đang uống: ${check.uncheckedActiveMedicines.join(
            '; ',
          )}.`}
        </Text>
      ) : null}
    </View>
  );
}

/**
 * One reviewed medicine in short, with what the server found for it. Rules
 * only: finding nothing is never worded as "safe".
 */
export function PrescriptionMedicineCard({
  colors,
  number,
  name,
  summary,
  status,
  findings,
  warning,
  splitNote,
  isAcknowledged,
  disabled,
  onAcknowledge,
  onEdit,
}: {
  colors: MediCareColors;
  number: number;
  name: string;
  summary: string;
  status: 'pending' | 'saving' | 'saved' | 'failed';
  /** Left out until the server has checked exactly these medicines. */
  findings?: CheckFinding[];
  /** What the phone noticed by itself, shown while there are no findings. */
  warning?: string;
  /** Set on a medicine the app split into schedules, which are not duplicates of each other. */
  splitNote?: string;
  isAcknowledged: boolean;
  disabled: boolean;
  onAcknowledge: () => void;
  /** Left out where the medicines cannot be changed. */
  onEdit?: () => void;
}) {
  if (status === 'saved') {
    return (
      <CareNotice
        colors={colors}
        tone="success"
      >{`${name} · Đã lưu`}</CareNotice>
    );
  }
  const shown = splitNote
    ? findings?.flatMap(finding => withoutItself(finding, name))
    : findings;
  return (
    <View
      style={[
        styles.card,
        cardSurface(colors),
        status === 'failed' && { borderColor: colors.error },
      ]}
    >
      <View style={styles.row}>
        <View style={styles.copy}>
          <Text style={[styles.name, { color: colors.text }]}>{name}</Text>
          <Text style={[styles.small, { color: colors.textSecondary }]}>
            {summary}
          </Text>
        </View>
        {onEdit ? (
          <CareButton
            colors={colors}
            label="Sửa"
            accessibilityLabel={`Sửa thuốc ${number}: ${name}`}
            variant="link"
            disabled={disabled}
            onPress={onEdit}
          />
        ) : null}
      </View>
      {status === 'saving' || status === 'failed' ? (
        <Text
          style={[
            styles.small,
            {
              color: status === 'failed' ? colors.error : colors.textSecondary,
            },
          ]}
        >
          {status === 'failed' ? 'Chưa lưu được' : 'Đang lưu'}
        </Text>
      ) : null}
      {splitNote ? (
        <Text style={[styles.small, { color: colors.textSecondary }]}>
          {splitNote}
        </Text>
      ) : null}
      {shown ? (
        shown.map((finding, position) => (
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
        ))
      ) : warning ? (
        <CareNotice colors={colors} tone="warning">
          {warning}
        </CareNotice>
      ) : null}
      {findings && hasAllergyMatch(findings) ? (
        <CheckRow
          colors={colors}
          label={ACKNOWLEDGE}
          accessibilityLabel={`${ACKNOWLEDGE}: ${name}`}
          checked={isAcknowledged}
          disabled={disabled}
          onPress={onAcknowledge}
        />
      ) : null}
    </View>
  );
}

export function hasAllergyMatch(findings: CheckFinding[]) {
  return findings.some(finding => finding.code === 'ALLERGY_MATCH');
}

function withoutItself(finding: CheckFinding, name: string): CheckFinding[] {
  if (finding.code !== 'DUPLICATE_IN_PRESCRIPTION') {
    return [finding];
  }
  const otherMedicines = finding.otherMedicines.filter(
    other => other.trim() !== name.trim(),
  );
  return otherMedicines.length > 0 ? [{ ...finding, otherMedicines }] : [];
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
  card: {
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
    gap: spacing.xs,
  },
  row: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  copy: { flex: 1 },
  name: typography.section,
  small: typography.bodySmall,
});
