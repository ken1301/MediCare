import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  getDrugAllergies,
  updateDrugAllergies,
} from '../src/api/drugAllergies';
import { getHealthProfileById } from '../src/api/healthProfile';
import { MedicalProfileScreen } from '../src/screens/MedicalProfileScreen';
import { getColors } from '../src/theme/tokens';

const mockRuntime = { CARE_AGENT_FEATURE_ENABLED: true };
jest.mock('../src/config/runtime', () => ({
  get CARE_AGENT_FEATURE_ENABLED() {
    return mockRuntime.CARE_AGENT_FEATURE_ENABLED;
  },
}));
jest.mock('../src/api/healthProfile', () => ({
  getHealthProfileById: jest.fn(),
}));
jest.mock('../src/api/drugAllergies', () => ({
  getDrugAllergies: jest.fn(),
  updateDrugAllergies: jest.fn(),
}));
jest.mock('../src/api/medication', () => ({
  getMedications: jest.fn().mockResolvedValue({ content: [] }),
}));
jest.mock('../src/api/vaccination', () => ({
  getVaccinations: jest.fn().mockResolvedValue({ content: [] }),
}));
jest.mock('../src/api/growth', () => ({
  getGrowthRecords: jest.fn().mockResolvedValue({ content: [] }),
}));

const load = getDrugAllergies as jest.Mock;

async function render() {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <MedicalProfileScreen
        accessToken="token"
        colors={getColors('light')}
        profileId={9}
        familyId={4}
        profileName="Bé Na"
        onSwitchProfile={jest.fn()}
      />,
    );
  });
  return renderer;
}

async function openTab(
  renderer: ReactTestRenderer.ReactTestRenderer,
  label: string,
) {
  await ReactTestRenderer.act(async () => {
    renderer.root.findByProps({ accessibilityLabel: label }).props.onPress();
  });
}

const textOf = (renderer: ReactTestRenderer.ReactTestRenderer) =>
  JSON.stringify(renderer.toJSON());

beforeEach(() => {
  mockRuntime.CARE_AGENT_FEATURE_ENABLED = true;
  (getHealthProfileById as jest.Mock).mockResolvedValue({
    id: 9,
    fullName: 'Bé Na',
    dateOfBirth: '2020-01-01',
    gender: 'FEMALE',
  });
  load.mockReset().mockResolvedValue({
    status: 'DECLARED',
    items: [{ kind: 'GROUP', key: 'penicillin', label: 'Nhóm penicillin' }],
  });
});

it('shows a declared drug allergy in the overview and emergency tabs', async () => {
  const renderer = await render();
  expect(textOf(renderer)).toContain('Dị ứng: Nhóm penicillin');
  await openTab(renderer, 'Khẩn cấp');
  expect(textOf(renderer)).toContain('Nhóm penicillin');
  expect(textOf(renderer)).not.toContain('Chưa ghi nhận dị ứng');
});

it('says so when drug allergies could not be loaded', async () => {
  load.mockRejectedValue(new Error('offline'));
  const renderer = await render();
  expect(textOf(renderer)).toContain('Chưa tải được dị ứng thuốc');
  expect(textOf(renderer)).not.toContain('Chưa ghi nhận dị ứng');
  await openTab(renderer, 'Khẩn cấp');
  expect(textOf(renderer)).toContain('Chưa tải được dị ứng thuốc');
});

it('shows a save that finishes after leaving the tab', async () => {
  load.mockResolvedValue({ status: 'NOT_DECLARED', items: [] });
  let finish!: (value: unknown) => void;
  (updateDrugAllergies as jest.Mock).mockReturnValue(
    new Promise(resolve => (finish = resolve)),
  );
  const renderer = await render();
  await openTab(renderer, 'Thông tin');
  await openTab(renderer, 'Không có dị ứng thuốc');
  await openTab(renderer, 'Lưu dị ứng thuốc');
  await openTab(renderer, 'Khẩn cấp');
  await ReactTestRenderer.act(async () => {
    finish({
      status: 'DECLARED',
      items: [{ kind: 'GROUP', key: 'penicillin', label: 'Nhóm penicillin' }],
    });
  });
  expect(textOf(renderer)).toContain('Nhóm penicillin');
});

it('never puts "no drug allergy" next to a written allergy note', async () => {
  (getHealthProfileById as jest.Mock).mockResolvedValue({
    id: 9,
    fullName: 'Bé Na',
    dateOfBirth: '2020-01-01',
    gender: 'FEMALE',
    allergies: 'Penicillin',
  });
  load.mockResolvedValue({ status: 'NONE', items: [] });
  const renderer = await render();
  expect(textOf(renderer)).toContain('Dị ứng: Penicillin');
  expect(textOf(renderer)).not.toContain('Không có dị ứng thuốc');
  await openTab(renderer, 'Khẩn cấp');
  expect(textOf(renderer)).not.toContain('Không có dị ứng thuốc');
});

it('neither shows nor requests drug allergies when the flag is off', async () => {
  mockRuntime.CARE_AGENT_FEATURE_ENABLED = false;
  const renderer = await render();
  expect(textOf(renderer)).toContain('Chưa ghi nhận dị ứng');
  await openTab(renderer, 'Thông tin');
  expect(textOf(renderer)).not.toContain('Dị ứng thuốc của');
  expect(load).not.toHaveBeenCalled();
});
