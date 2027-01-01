import {
  cancelAgentRun,
  getAgentRun,
  sendAgentMessage,
} from '../src/api/agent';
import { requestJson } from '../src/api/http';

jest.mock('../src/api/http', () => ({
  requestJson: jest.fn().mockResolvedValue({}),
}));

it('sends every agent call with the family it belongs to', async () => {
  const body = { message: 'Hôm nay uống thuốc gì?', profileId: 7 };
  await sendAgentMessage('t', body, 'key-1', 3);
  await getAgentRun('t', 5, 3);
  await cancelAgentRun('t', 5, 3);

  const auth = { accessToken: 't', familyId: 3 };
  expect(jest.mocked(requestJson).mock.calls).toEqual([
    [
      '/agent/messages',
      { ...auth, method: 'POST', body, idempotencyKey: 'key-1' },
    ],
    ['/agent/runs/5', auth],
    ['/agent/runs/5/cancel', { ...auth, method: 'POST' }],
  ]);
});
