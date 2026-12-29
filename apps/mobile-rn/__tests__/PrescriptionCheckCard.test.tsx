import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import type { ActionDraft, CheckFinding } from '../src/api/actionDrafts';
import { PrescriptionCheckCard } from '../src/components/PrescriptionCheckCard';
import { getColors } from '../src/theme/tokens';

type Renderer = ReactTestRenderer.ReactTestRenderer;
type Props = React.ComponentProps<typeof PrescriptionCheckCard>;

const ACKNOWLEDGE = 'Tôi đã hỏi bác sĩ hoặc dược sĩ về thuốc này';
const allergy: CheckFinding = {
  code: 'ALLERGY_MATCH',
  ingredient: 'amoxicillin',
  allergyLabel: 'Nhóm penicillin',
  otherMedicines: [],
};
const unknown: CheckFinding = { code: 'UNKNOWN_MEDICINE', otherMedicines: [] };

function draft(
  medicines: [string, CheckFinding[]][],
  check: Partial<NonNullable<ActionDraft['check']>> = {},
): ActionDraft {
  return {
    id: 5,
    type: 'MEDICATION_BATCH',
    status: 'PENDING',
    profileId: 7,
    expiresAt: '2026-12-30T00:00:00Z',
    medications: medicines.map(([medicineName]) => ({
      medicineName,
      frequency: 'ONCE_DAILY',
      startDate: '2026-12-29',
    })),
    check: {
      items: medicines.map(([medicineName, findings], index) => ({
        index,
        medicineName,
        findings,
      })),
      allergyStatus: 'DECLARED',
      uncheckedActiveMedicines: [],
      checkHash: 'h1',
      ...check,
    },
    resultIds: [],
  };
}

function element(props: Partial<Props>) {
  return (
    <PrescriptionCheckCard
      colors={getColors('light')}
      draft={draft([['Hapacol', []]])}
      profileName="Bé Na"
      isSaving={false}
      onEdit={jest.fn()}
      onDeclareAllergies={jest.fn()}
      onConfirm={jest.fn()}
      {...props}
    />
  );
}

async function render(props: Partial<Props>) {
  let renderer!: Renderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(element(props));
  });
  return renderer;
}

function textOf(renderer: Renderer) {
  return renderer.root
    .findAllByType('Text' as never)
    .map(node => ([] as unknown[]).concat(node.props.children).join(''))
    .join('\n');
}

const pressable = (renderer: Renderer, label: string) =>
  renderer.root.findByProps({ accessibilityLabel: label }).props;

async function press(renderer: Renderer, label: string) {
  await ReactTestRenderer.act(async () => pressable(renderer, label).onPress());
}

it('says what was found for each medicine and for whom', async () => {
  const renderer = await render({
    draft: draft(
      [
        ['Amoxicillin 250mg', [allergy]],
        [
          'Hapacol 250mg',
          [
            {
              code: 'DUPLICATE_ACTIVE',
              ingredient: 'paracetamol',
              otherMedicines: ['Panadol'],
            },
            {
              code: 'DUPLICATE_IN_PRESCRIPTION',
              ingredient: 'paracetamol',
              otherMedicines: ['Efferalgan'],
            },
          ],
        ],
        ['Cao ho thảo dược', [unknown]],
        ['Vitamin D3', []],
      ],
      { uncheckedActiveMedicines: ['Siro bổ phế'] },
    ),
  });
  const text = textOf(renderer);
  for (const line of [
    'Đơn của Bé Na · bắt đầu 29/12/2026',
    'Khớp dị ứng đã khai: Nhóm penicillin. Hãy hỏi bác sĩ trước khi dùng.',
    'Cùng hoạt chất paracetamol với Panadol đang uống.',
    'Cùng hoạt chất paracetamol với Efferalgan trong đơn này.',
    'Chưa kiểm tra được thuốc này.',
    'Không thấy trùng hoạt chất hoặc dị ứng đã khai.',
    'Chưa đối chiếu được với thuốc đang uống: Siro bổ phế.',
  ]) {
    expect(text).toContain(line);
  }
  expect(text.toLowerCase()).not.toContain('an toàn');
});

it('opens saving only after every allergy match is acknowledged', async () => {
  const onConfirm = jest.fn();
  const renderer = await render({
    onConfirm,
    draft: draft([
      ['Amoxicillin', [allergy]],
      ['Hapacol', []],
      ['Augmentin', [allergy]],
    ]),
  });
  const save = 'Lưu 3 thuốc vào lịch';
  expect(pressable(renderer, save).disabled).toBe(true);
  await press(renderer, `${ACKNOWLEDGE}: Amoxicillin`);
  expect(pressable(renderer, save).disabled).toBe(true);
  await press(renderer, `${ACKNOWLEDGE}: Augmentin`);
  expect(pressable(renderer, save).disabled).toBe(false);
  await press(renderer, save);
  expect(onConfirm).toHaveBeenCalledWith([0, 2]);
});

it('drops the acknowledgements when the check changes', async () => {
  const medicines: [string, CheckFinding[]][] = [['Amoxicillin', [allergy]]];
  const renderer = await render({ draft: draft(medicines) });
  await press(renderer, `${ACKNOWLEDGE}: Amoxicillin`);
  expect(pressable(renderer, 'Lưu 1 thuốc vào lịch').disabled).toBe(false);

  await ReactTestRenderer.act(async () =>
    renderer.update(element({ draft: draft(medicines, { checkHash: 'h2' }) })),
  );
  expect(pressable(renderer, 'Lưu 1 thuốc vào lịch').disabled).toBe(true);
});

it('admits that allergies were not checked when none are declared', async () => {
  const onDeclareAllergies = jest.fn();
  const renderer = await render({
    onDeclareAllergies,
    draft: draft(
      [
        ['Hapacol', []],
        ['Vitamin D3', []],
      ],
      { allergyStatus: 'NOT_DECLARED', allergyNote: 'Nổi mẩn khi ăn hải sản' },
    ),
  });
  const text = textOf(renderer);
  expect(
    text.split('Hồ sơ chưa khai dị ứng thuốc nên app chưa kiểm tra dị ứng.'),
  ).toHaveLength(2);
  expect(text).toContain('Không thấy trùng hoạt chất.');
  expect(text).not.toContain('dị ứng đã khai');
  expect(text).toContain('Ghi chú dị ứng, app chưa đối chiếu được');
  expect(text).toContain('“Nổi mẩn khi ăn hải sản”');
  await press(renderer, 'Khai dị ứng thuốc');
  expect(onDeclareAllergies).toHaveBeenCalled();
});

it('blocks every action while saving and shows an error', async () => {
  const renderer = await render({ isSaving: true, error: 'Mất kết nối.' });
  expect(textOf(renderer)).toContain('Mất kết nối.');
  expect(pressable(renderer, 'Lưu 1 thuốc vào lịch').disabled).toBe(true);
  expect(pressable(renderer, 'Sửa đơn').disabled).toBe(true);
});
