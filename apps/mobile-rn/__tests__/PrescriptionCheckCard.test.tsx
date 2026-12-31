import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import type {
  CheckFinding,
  PrescriptionCheckResult,
} from '../src/api/actionDrafts';
import {
  PrescriptionCheckNotes,
  PrescriptionMedicineCard,
} from '../src/components/PrescriptionCheckCard';
import { getColors } from '../src/theme/tokens';

type Renderer = ReactTestRenderer.ReactTestRenderer;

const ACKNOWLEDGE = 'Tôi đã hỏi bác sĩ hoặc dược sĩ về thuốc này: Hapacol';
const colors = getColors('light');

async function create(element: React.ReactElement) {
  let renderer!: Renderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(element);
  });
  return renderer;
}

const card = (
  props: Partial<React.ComponentProps<typeof PrescriptionMedicineCard>>,
) =>
  create(
    <PrescriptionMedicineCard
      colors={colors}
      number={1}
      name="Hapacol"
      summary="1 gói · Khi cần"
      status="pending"
      isAcknowledged={false}
      disabled={false}
      onAcknowledge={jest.fn()}
      onEdit={jest.fn()}
      {...props}
    />,
  );

const notes = (
  check: Partial<PrescriptionCheckResult>,
  onDeclareAllergies = jest.fn(),
) =>
  create(
    <PrescriptionCheckNotes
      colors={colors}
      check={{
        items: [],
        allergyStatus: 'DECLARED',
        uncheckedActiveMedicines: [],
        checkHash: 'h1',
        ...check,
      }}
      disabled={false}
      onDeclareAllergies={onDeclareAllergies}
    />,
  );

function textOf(renderer: Renderer) {
  return renderer.root
    .findAllByType('Text' as never)
    .map(node => ([] as unknown[]).concat(node.props.children).join(''))
    .join('\n');
}

const labelled = (renderer: Renderer, accessibilityLabel: string) =>
  renderer.root.findAllByProps({ accessibilityLabel });

it.each<[CheckFinding, string]>([
  [
    {
      code: 'ALLERGY_MATCH',
      ingredient: 'amoxicillin',
      allergyLabel: 'Nhóm penicillin',
      otherMedicines: [],
    },
    'Khớp dị ứng đã khai: Nhóm penicillin. Hãy hỏi bác sĩ trước khi dùng.',
  ],
  [
    {
      code: 'DUPLICATE_ACTIVE',
      ingredient: 'paracetamol',
      otherMedicines: ['Panadol'],
    },
    'Cùng hoạt chất paracetamol với Panadol đang uống.',
  ],
  [
    {
      code: 'DUPLICATE_IN_PRESCRIPTION',
      ingredient: 'paracetamol',
      otherMedicines: ['Efferalgan'],
    },
    'Cùng hoạt chất paracetamol với Efferalgan trong đơn này.',
  ],
  [
    { code: 'UNKNOWN_MEDICINE', otherMedicines: [] },
    'Chưa kiểm tra được thuốc này.',
  ],
])('says what was found: %j', async (finding, line) => {
  const renderer = await card({ findings: [finding] });
  expect(textOf(renderer)).toContain(line);
  expect(textOf(renderer).toLowerCase()).not.toContain('an toàn');
  expect(labelled(renderer, ACKNOWLEDGE).length > 0).toBe(
    finding.code === 'ALLERGY_MATCH',
  );
});

it('shows the phone’s own warning only until the server has checked', async () => {
  const warning = 'Cùng hoạt chất paracetamol với thuốc 2.';
  expect(textOf(await card({ warning }))).toContain(warning);
  expect(textOf(await card({ warning, findings: [] }))).not.toContain(warning);
});

it('offers no edit for a saved medicine', async () => {
  const renderer = await card({ status: 'saved' });
  expect(textOf(renderer)).toContain('Hapacol · Đã lưu');
  expect(labelled(renderer, 'Sửa thuốc 1: Hapacol')).toHaveLength(0);
});

it('admits what was not checked', async () => {
  const onDeclareAllergies = jest.fn();
  const renderer = await notes(
    {
      allergyStatus: 'NOT_DECLARED',
      allergyNote: 'Nổi mẩn khi ăn hải sản',
      uncheckedActiveMedicines: ['Siro bổ phế'],
    },
    onDeclareAllergies,
  );
  for (const line of [
    'Hồ sơ chưa khai dị ứng thuốc nên app chưa kiểm tra dị ứng.',
    'Ghi chú dị ứng, app chưa đối chiếu được',
    '“Nổi mẩn khi ăn hải sản”',
    'Chưa đối chiếu được với thuốc đang uống: Siro bổ phế.',
  ]) {
    expect(textOf(renderer)).toContain(line);
  }
  await ReactTestRenderer.act(async () =>
    labelled(renderer, 'Khai dị ứng thuốc')[0].props.onPress(),
  );
  expect(onDeclareAllergies).toHaveBeenCalled();
});

it('shows no empty note when everything was checked', async () => {
  expect((await notes({})).toJSON()).toBeNull();
});
