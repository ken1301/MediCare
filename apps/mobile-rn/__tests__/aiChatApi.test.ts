import { requestJson } from '../src/api/http';
import { CHAT_SEND_TIMEOUT_MS, sendChatMessage } from '../src/api/aiChat';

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
