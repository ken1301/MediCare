import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { getActionDraft, type ActionDraft } from '../src/api/actionDrafts';
import { AgentDraftCard } from '../src/components/AgentDraftCard';
import { AgentMedicationCard } from '../src/components/AgentMedicationCard';
import { FollowUpCard } from '../src/components/FollowUpCard';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/actionDrafts', () => ({ getActionDraft: jest.fn() }));
jest.mock('../src/components/AgentMedicationCard', () => ({
  AgentMedicationCard: () => null,
}));
jest.mock('../src/components/FollowUpCard', () => ({
  FollowUpCard: () => null,
}));

type Props = React.ComponentProps<typeof AgentDraftCard>;
const load = jest.mocked(getActionDraft);
const act = ReactTestRenderer.act;
const onLoaded = jest.fn();
const onMedicationSaved = jest.fn();
const onOpenSchedule = jest.fn();
let root: ReactTestRenderer.ReactTestRenderer;

const booking = (status: ActionDraft['status'] = 'PENDING'): ActionDraft => ({
  id: 30,
  type: 'FOLLOW_UP_BOOKING',
  status,
  profileId: 7,
  expiresAt: '2027-01-02T00:00:00Z',
  followUp: {
    suggestion: {
      doctorId: 2,
      requestType: 'OFFLINE_CLINIC',
      date: '2027-01-02',
      shift: 'AFTERNOON',
    },
  },
  resultIds: [],
});
const medicines = (status: ActionDraft['status'] = 'PENDING'): ActionDraft => ({
  id: 30,
  type: 'MEDICATION_BATCH',
  status,
  profileId: 7,
  expiresAt: '2027-01-02T00:00:00Z',
  medications: [
    {
      medicineName: 'Hapacol',
      frequency: 'AS_NEEDED',
      startDate: '2027-01-02',
    },
  ],
  resultIds: [],
});

const element = (props: Partial<Props> = {}) => (
  <AgentDraftCard
    colors={getColors('light')}
    accessToken="t"
    profileId={7}
    familyId={3}
    profileName="Bé Na"
    draftId={30}
    isSuperseded={false}
    onLoaded={onLoaded}
    onOpenSchedule={onOpenSchedule}
    onMedicationSaved={onMedicationSaved}
    {...props}
  />
);
const render = (props: Partial<Props> = {}) =>
  act(async () => {
    root = ReactTestRenderer.create(element(props));
  });
const update = (props: Partial<Props>) =>
  act(async () => root.update(element(props)));
const text = () =>
  root.root
    .findAllByType('Text' as never)
    .map(node => ([] as unknown[]).concat(node.props.children).join(''))
    .join('\n');
const REPLACED = 'Phiếu này đã được thay bằng phiếu mới bên dưới.';

beforeEach(() => jest.resetAllMocks());

it('loads the draft and offers a retry', async () => {
  load.mockRejectedValueOnce(new Error('network'));
  await render();
  load.mockResolvedValue(booking());
  await act(async () =>
    root.root
      .findAllByProps({ accessibilityLabel: 'Chưa tải được phiếu. Thử lại' })[0]
      .props.onPress(),
  );
  expect(load).toHaveBeenLastCalledWith('t', 30, 3);
  expect(root.root.findByType(FollowUpCard).props.prepared).toMatchObject({
    draftId: 30,
    suggestion: { doctorId: 2, shift: 'AFTERNOON' },
  });
  expect(onLoaded).toHaveBeenCalledWith(booking());
});

it('saves medicines once and then says so', async () => {
  load.mockResolvedValue(medicines());
  await render();
  await act(async () =>
    root.root
      .findByType(AgentMedicationCard)
      .props.onSaved(medicines('CONFIRMED')),
  );
  expect(text()).toContain('Đã lưu 1 thuốc cho Bé Na.');
  expect(onMedicationSaved).toHaveBeenCalledTimes(1);
  await act(async () =>
    root.root
      .findAllByProps({ accessibilityLabel: 'Xem lịch thuốc' })[0]
      .props.onPress(),
  );
  expect(onOpenSchedule).toHaveBeenCalled();
});

it('reports medicines that turn out to be saved already', async () => {
  load.mockResolvedValue(medicines('CONFIRMED'));
  await render();
  expect(text()).toContain('Đã lưu 1 thuốc cho Bé Na.');
  expect(onMedicationSaved).toHaveBeenCalledTimes(1);
});

it('does not let a replaced draft be confirmed', async () => {
  load.mockResolvedValue(booking());
  await render();
  await update({ isSuperseded: true });
  expect(root.root.findAllByType(FollowUpCard)).toHaveLength(0);
  expect(text()).toContain(REPLACED);
});

it('keeps a sent booking on screen when another one follows', async () => {
  load.mockResolvedValue(booking());
  await render();
  await act(async () =>
    root.root.findByType(FollowUpCard).props.prepared.onSent(),
  );
  await update({ isSuperseded: true });
  expect(root.root.findAllByType(FollowUpCard)).toHaveLength(1);
  expect(text()).not.toContain(REPLACED);
  expect(load).toHaveBeenCalledTimes(1);
});

it('finds out that a booking without an answer was sent after all', async () => {
  load.mockResolvedValue(booking());
  await render();
  load.mockResolvedValue(booking('CONFIRMED'));
  await update({ isSuperseded: true });
  expect(text()).toContain(
    'Đã gửi yêu cầu khám cho Bé Na, chờ bác sĩ xác nhận.',
  );
});

it('says to ask again when the draft can no longer be used', async () => {
  load.mockResolvedValue(booking('EXPIRED'));
  await render();
  expect(text()).toContain(
    'Phiếu này không còn dùng được. Bạn nhờ trợ lý soạn lại nhé.',
  );
});

it('does not load again when the token is renewed', async () => {
  load.mockResolvedValue(booking());
  await render();
  await update({ accessToken: 't2' });
  expect(load).toHaveBeenCalledTimes(1);
});
