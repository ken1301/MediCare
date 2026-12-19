import { requestJson } from '../src/api/http';
import {
  CHAT_SEND_TIMEOUT_MS,
  sendChatFeedback,
  sendChatMessage,
} from '../src/api/aiChat';

jest.mock('../src/api/http', () => ({
  requestJson: jest.fn().mockResolvedValue({}),
}));

describe('sendChatMessage', () => {
  it('waits longer than the default timeout for an AI answer', async () => {
    await sendChatMessage(
      'token',
      { message: 'Uống nước thế nào?', mode: 'GENERAL', conversationId: null },
      'key-1',
      3,
    );

    expect(requestJson).toHaveBeenCalledWith(
      '/chat/send',
      expect.objectContaining({
        method: 'POST',
        idempotencyKey: 'key-1',
        familyId: 3,
        timeoutMs: CHAT_SEND_TIMEOUT_MS,
      }),
    );
    expect(CHAT_SEND_TIMEOUT_MS).toBeGreaterThan(16000);
  });
});

describe('sendChatFeedback', () => {
  it('posts the rating and reason for one assistant message', async () => {
    await sendChatFeedback('token', 42, { rating: 'DOWN', reason: 'HARD_TO_UNDERSTAND' }, 3);

    expect(requestJson).toHaveBeenCalledWith(
      '/chat/messages/42/feedback',
      expect.objectContaining({
        method: 'POST',
        accessToken: 'token',
        body: { rating: 'DOWN', reason: 'HARD_TO_UNDERSTAND' },
        familyId: 3,
      }),
    );
  });
});
