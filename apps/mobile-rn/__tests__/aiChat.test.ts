import {
  createChatConsent,
  revokeChatConsent,
  sendChatMessage,
} from '../src/api/aiChat';
import { ApiError, requestJson } from '../src/api/http';

describe('AI Chat API client', () => {
  afterEach(() => jest.restoreAllMocks());

  it('sends GENERAL requests without a profileId and forwards family/idempotency headers', async () => {
    const fetchSpy = jest.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 200,
      text: async () =>
        JSON.stringify({ success: true, data: { accepted: true } }),
    } as Response);

    await sendChatMessage(
      'user-token',
      { message: 'Câu hỏi chung', mode: 'GENERAL', conversationId: null },
      'chat-request-key',
      42,
    );

    const [url, request] = fetchSpy.mock.calls[0];
    expect(url).toContain('/chat/send');
    expect(request?.method).toBe('POST');
    expect(request?.headers).toEqual(
      expect.objectContaining({
        Authorization: 'Bearer user-token',
        'X-Family-Id': '42',
        'X-Idempotency-Key': 'chat-request-key',
      }),
    );
    expect(JSON.parse(String(request?.body))).toEqual({
      message: 'Câu hỏi chung',
      mode: 'GENERAL',
      conversationId: null,
    });
  });

  it('uses a separate profile consent body and supports explicit revoke', async () => {
    const fetchSpy = jest
      .spyOn(globalThis, 'fetch')
      .mockImplementation(async (_input, request) => {
        if (request?.method === 'DELETE') {
          return {
            ok: true,
            status: 204,
            text: async () => '',
          } as Response;
        }
        return {
          ok: true,
          status: 201,
          text: async () =>
            JSON.stringify({
              success: true,
              data: {
                id: 7,
                purpose: 'AI_CHAT_PROFILE_CONTEXT',
                profileId: 9,
                dataCategories: ['MEDICATION_SCHEDULE'],
                grantedAt: '2026-11-12T00:00:00Z',
                expiresAt: '2026-11-13T00:00:00Z',
                revokedAt: null,
                noticeVersion: 'ai-chat-notice.v1',
              },
            }),
        } as Response;
      });

    await createChatConsent(
      'user-token',
      {
        purpose: 'AI_CHAT_PROFILE_CONTEXT',
        profileId: 9,
        dataCategories: ['MEDICATION_SCHEDULE'],
        noticeVersion: 'ai-chat-notice.v1',
        acknowledged: true,
      },
      'consent-request-key',
      42,
    );
    await revokeChatConsent('user-token', 7, 42);

    const consentRequest = fetchSpy.mock.calls[0][1];
    expect(JSON.parse(String(consentRequest?.body))).toEqual({
      purpose: 'AI_CHAT_PROFILE_CONTEXT',
      profileId: 9,
      dataCategories: ['MEDICATION_SCHEDULE'],
      noticeVersion: 'ai-chat-notice.v1',
      acknowledged: true,
    });
    expect(consentRequest?.headers).toEqual(
      expect.objectContaining({ 'X-Idempotency-Key': 'consent-request-key' }),
    );
    expect(fetchSpy.mock.calls[1][0]).toContain('/chat/consents/7');
    expect(fetchSpy.mock.calls[1][1]?.method).toBe('DELETE');
  });

  it('rejects an invalid PROFILE id before making a request', async () => {
    const fetchSpy = jest.spyOn(globalThis, 'fetch');

    expect(() =>
      sendChatMessage(
        'user-token',
        {
          message: 'Câu hỏi',
          mode: 'PROFILE',
          profileId: 0,
          conversationId: null,
        },
        'key',
      ),
    ).toThrow('A valid profile is required for PROFILE chat.');
    expect(fetchSpy).not.toHaveBeenCalled();
  });

  it('preserves stable AI Chat error codes for fail-closed recovery', async () => {
    jest.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: false,
      status: 403,
      text: async () =>
        JSON.stringify({
          success: false,
          code: 'CHAT_CONSENT_REQUIRED',
          message: 'Consent required',
        }),
    } as Response);

    await expect(requestJson('/chat/send')).rejects.toEqual(
      new ApiError(
        'Consent required',
        403,
        '/chat/send',
        'CHAT_CONSENT_REQUIRED',
      ),
    );
  });
});
