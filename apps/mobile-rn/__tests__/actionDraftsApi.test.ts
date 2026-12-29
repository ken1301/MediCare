import {
  cancelActionDraft,
  confirmActionDraft,
  createActionDraft,
  getActionDraft,
} from '../src/api/actionDrafts';
import { requestJson } from '../src/api/http';

jest.mock('../src/api/http', () => ({
  requestJson: jest.fn().mockResolvedValue({}),
}));

it('sends every draft call with the family it belongs to', async () => {
  const body = {
    type: 'FOLLOW_UP_BOOKING' as const,
    followUp: { suggestedDate: '2027-01-03' },
  };
  await createActionDraft('t', 7, body, 3);
  await getActionDraft('t', 5, 3);
  await cancelActionDraft('t', 5, 3);
  await confirmActionDraft('t', 5, { acceptedCheckHash: 'h' }, 3);

  const auth = { accessToken: 't', familyId: 3 };
  expect(jest.mocked(requestJson).mock.calls).toEqual([
    [
      '/health-profiles/7/action-drafts',
      expect.objectContaining({ ...auth, method: 'POST', body }),
    ],
    ['/action-drafts/5', expect.objectContaining(auth)],
    [
      '/action-drafts/5/cancel',
      expect.objectContaining({ ...auth, method: 'POST' }),
    ],
    [
      '/action-drafts/5/confirm',
      expect.objectContaining({
        ...auth,
        method: 'POST',
        body: { acceptedCheckHash: 'h' },
      }),
    ],
  ]);
});
