import React from 'react';
import { Keyboard } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  getDrugAllergies,
  updateDrugAllergies,
  type DrugAllergies,
} from '../src/api/drugAllergies';
import { DrugAllergyEditor } from '../src/components/DrugAllergyEditor';
import { searchDrugAllergyOptions } from '../src/screens/medicineCatalog';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/drugAllergies', () => ({
  getDrugAllergies: jest.fn(),
  updateDrugAllergies: jest.fn(),
}));

const load = getDrugAllergies as jest.Mock;
const save = updateDrugAllergies as jest.Mock;
const penicillin = {
  kind: 'GROUP' as const,
  key: 'penicillin',
  label: 'Nhóm penicillin',
};
const undeclared: DrugAllergies = { status: 'NOT_DECLARED', items: [] };

type Props = Partial<React.ComponentProps<typeof DrugAllergyEditor>>;

function element(props: Props = {}) {
  return (
    <DrugAllergyEditor
      colors={getColors('light')}
      accessToken="token"
      profileId={9}
      familyId={4}
      profileName="Bé Na"
      readOnly={false}
      {...props}
    />
  );
}

async function render(props: Props = {}) {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(element(props));
  });
  return renderer;
}

function byLabel(
  renderer: ReactTestRenderer.ReactTestRenderer,
  accessibilityLabel: string,
) {
  return renderer.root.findAllByProps({ accessibilityLabel })[0];
}

async function press(
  renderer: ReactTestRenderer.ReactTestRenderer,
  label: string,
) {
  await ReactTestRenderer.act(async () => {
    byLabel(renderer, label).props.onPress();
  });
}

const textOf = (renderer: ReactTestRenderer.ReactTestRenderer) =>
  JSON.stringify(renderer.toJSON());

beforeEach(() => {
  load.mockReset().mockResolvedValue(undeclared);
  save.mockReset();
});

it('needs at least one medicine before a declared allergy can be saved', async () => {
  const declared: DrugAllergies = { status: 'DECLARED', items: [penicillin] };
  save.mockResolvedValue(declared);
  const onSynced = jest.fn();
  const renderer = await render({ onSynced });
  expect(byLabel(renderer, 'Chưa khai').props.accessibilityState.selected).toBe(
    true,
  );
  expect(byLabel(renderer, 'Không có dị ứng thuốc')).toBeDefined();

  await press(renderer, 'Có dị ứng thuốc');
  expect(byLabel(renderer, 'Lưu dị ứng thuốc').props.disabled).toBe(true);

  await ReactTestRenderer.act(async () => {
    byLabel(renderer, 'Tìm thuốc hoặc nhóm thuốc').props.onChangeText('peni');
  });
  await press(renderer, 'Nhóm penicillin');
  expect(byLabel(renderer, 'Lưu dị ứng thuốc').props.disabled).toBe(false);
  await press(renderer, 'Lưu dị ứng thuốc');

  expect(save).toHaveBeenCalledWith(
    'token',
    9,
    { status: 'DECLARED', items: [{ kind: 'GROUP', key: 'penicillin' }] },
    4,
  );
  expect(onSynced).toHaveBeenLastCalledWith(declared, 9);
  expect(textOf(renderer)).toContain('Đã lưu dị ứng thuốc.');
});

it('sends no medicines when the profile has no drug allergy', async () => {
  load.mockResolvedValue({ status: 'DECLARED', items: [penicillin] });
  save.mockResolvedValue({ status: 'NONE', items: [] });
  const renderer = await render();
  await press(renderer, 'Không có dị ứng thuốc');
  await press(renderer, 'Lưu dị ứng thuốc');
  expect(save.mock.calls[0][2]).toEqual({ status: 'NONE', items: [] });
});

it('keeps the choice and shows the error when saving fails', async () => {
  save.mockRejectedValue(new Error('offline'));
  const renderer = await render();
  await press(renderer, 'Không có dị ứng thuốc');
  await press(renderer, 'Lưu dị ứng thuốc');
  expect(textOf(renderer)).toContain('Chưa lưu được dị ứng thuốc');
  expect(
    byLabel(renderer, 'Không có dị ứng thuốc').props.accessibilityState
      .selected,
  ).toBe(true);
  expect(byLabel(renderer, 'Lưu dị ứng thuốc').props.disabled).toBe(false);
});

it('treats a timed-out save as done when the server kept it', async () => {
  save.mockRejectedValue(new Error('timeout'));
  const onSynced = jest.fn();
  const renderer = await render({ onSynced });
  load.mockResolvedValue({ status: 'NONE', items: [] });
  await press(renderer, 'Không có dị ứng thuốc');
  await press(renderer, 'Lưu dị ứng thuốc');
  expect(textOf(renderer)).toContain('Đã lưu dị ứng thuốc.');
  expect(onSynced).toHaveBeenLastCalledWith({ status: 'NONE', items: [] }, 9);
});

it('reports an unknown state when a failed save cannot be verified', async () => {
  save.mockRejectedValue(new Error('offline'));
  const onSynced = jest.fn();
  const renderer = await render({ onSynced });
  load.mockRejectedValue(new Error('offline'));
  await press(renderer, 'Không có dị ứng thuốc');
  await press(renderer, 'Lưu dị ứng thuốc');
  expect(textOf(renderer)).toContain('Chưa lưu được dị ứng thuốc');
  expect(onSynced).toHaveBeenLastCalledWith(null, 9);
});

it('offers a retry and claims nothing when loading fails', async () => {
  load.mockRejectedValueOnce(new Error('offline'));
  const renderer = await render();
  expect(textOf(renderer)).not.toContain('Không có dị ứng');
  expect(byLabel(renderer, 'Lưu dị ứng thuốc')).toBeUndefined();
  await press(renderer, 'Tải lại dị ứng thuốc');
  expect(byLabel(renderer, 'Chưa khai')).toBeDefined();
});

it('only shows the declared medicines on a view-only profile', async () => {
  load.mockResolvedValue({ status: 'DECLARED', items: [penicillin] });
  const renderer = await render({ readOnly: true });
  expect(textOf(renderer)).toContain('Nhóm penicillin');
  expect(byLabel(renderer, 'Lưu dị ứng thuốc')).toBeUndefined();
  expect(byLabel(renderer, 'Có dị ứng thuốc')).toBeUndefined();
});

it('keeps a late save away from the next person and says whose it is', async () => {
  let finish!: (value: DrugAllergies) => void;
  save.mockReturnValue(new Promise(resolve => (finish = resolve)));
  const onSynced = jest.fn();
  const renderer = await render({ onSynced });
  await press(renderer, 'Không có dị ứng thuốc');
  await press(renderer, 'Lưu dị ứng thuốc');
  await ReactTestRenderer.act(async () => {
    renderer.update(
      element({ onSynced, profileId: 10, profileName: 'Ông Ba' }),
    );
  });
  await ReactTestRenderer.act(async () => {
    finish({ status: 'NONE', items: [] });
  });
  expect(onSynced).toHaveBeenLastCalledWith({ status: 'NONE', items: [] }, 9);
  expect(byLabel(renderer, 'Chưa khai').props.accessibilityState.selected).toBe(
    true,
  );
});

it('asks to be scrolled into view when the keyboard opens over the search', async () => {
  let keyboardShown!: () => void;
  const spy = jest
    .spyOn(Keyboard, 'addListener')
    .mockImplementation((_event, listener) => {
      keyboardShown = listener as () => void;
      return { remove: jest.fn() } as never;
    });
  const onSearchCovered = jest.fn();
  const renderer = await render({ onSearchCovered });
  await press(renderer, 'Có dị ứng thuốc');
  keyboardShown();
  expect(onSearchCovered).not.toHaveBeenCalled();
  byLabel(renderer, 'Tìm thuốc hoặc nhóm thuốc').props.onFocus();
  keyboardShown();
  expect(onSearchCovered).toHaveBeenCalledTimes(1);
  spy.mockRestore();
});

it('finds ingredients and their group from a brand name', () => {
  const labels = searchDrugAllergyOptions('augmentin').map(o => o.label);
  expect(labels).toEqual(['Nhóm penicillin', 'acid clavulanic', 'amoxicillin']);
  expect(searchDrugAllergyOptions('không có thuốc này')).toEqual([]);
});
