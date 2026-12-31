import React from 'react';
import { AppState, Keyboard, Linking } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import { getActionDraft } from '../src/api/actionDrafts';
import {
  cancelAgentRun,
  getAgentRun,
  sendAgentMessage,
  type AgentRun,
} from '../src/api/agent';
import {
  createChatConsent,
  getChatCapabilities,
  getChatConsents,
  revokeChatConsent,
} from '../src/api/aiChat';
import { ApiError } from '../src/api/http';
import { CareAgentScreen } from '../src/screens/CareAgentScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/aiChat', () => ({
  getChatCapabilities: jest.fn(),
  getChatConsents: jest.fn(),
  createChatConsent: jest.fn(),
  revokeChatConsent: jest.fn(),
}));
jest.mock('../src/api/agent', () => ({
  sendAgentMessage: jest.fn(),
  getAgentRun: jest.fn(),
  cancelAgentRun: jest.fn(),
}));
jest.mock('../src/api/actionDrafts', () => ({ getActionDraft: jest.fn() }));

type Props = React.ComponentProps<typeof CareAgentScreen>;
const act = ReactTestRenderer.act;
const capabilities = jest.mocked(getChatCapabilities);
const consents = jest.mocked(getChatConsents);
const grant = jest.mocked(createChatConsent);
const revoke = jest.mocked(revokeChatConsent);
const post = jest.mocked(sendAgentMessage);
const handlers = {
  onBack: jest.fn(),
  onOpenGeneral: jest.fn(),
  onOpenBooking: jest.fn(),
  onOpenSchedule: jest.fn(),
  onMedicationSaved: jest.fn(),
  onPrescriptionDraft: jest.fn(),
};
let root: ReactTestRenderer.ReactTestRenderer;

const server = {
  featureEnabled: true,
  noticeVersion: 'v1',
  availableModes: ['GENERAL', 'PROFILE', 'AGENT'] as never,
  provider: 'OpenAI',
  region: 'Hoa Kỳ',
  retention: '30 ngày',
  privacyPolicyUrl: 'https://example.test/privacy',
};
const consent = (id: number, purpose: string, profileId: number | null) =>
  ({
    id,
    purpose,
    profileId,
    dataCategories: [],
    grantedAt: '2027-01-01T00:00:00Z',
    expiresAt: '2999-01-01T00:00:00Z',
    revokedAt: null,
    noticeVersion: 'v1',
  } as never);
const messageConsent = consent(1, 'AI_CHAT_MESSAGE_PROCESSING', null);
const agentConsent = consent(2, 'AI_AGENT_ASSIST', 7);

const run = (patch: Partial<AgentRun> = {}): AgentRun => ({
  runId: 5,
  conversationId: 9,
  status: 'COMPLETED',
  reply: 'Hôm nay có 2 lần uống.',
  followUpQuestions: [],
  needsDoctor: false,
  needsEmergency: false,
  incomplete: false,
  draftIds: [],
  ...patch,
});

const render = (props: Partial<Props> = {}) =>
  act(async () => {
    root = ReactTestRenderer.create(
      <CareAgentScreen
        colors={getColors('light')}
        accessToken="t"
        profileId={7}
        familyId={3}
        profileName="Bé Na"
        {...handlers}
        {...props}
      />,
    );
  });
const find = (label: string) =>
  root.root.findAllByProps({ accessibilityLabel: label })[0];
const press = (label: string) =>
  act(async () => {
    await find(label).props.onPress();
  });
const text = () =>
  root.root
    .findAllByType('Text' as never)
    .map(node => ([] as unknown[]).concat(node.props.children).join(''))
    .join('\n');
const ask = async (question: string) => {
  await act(async () => find('Câu hỏi của bạn').props.onChangeText(question));
  await press('Gửi câu hỏi');
};

beforeEach(() => {
  jest.resetAllMocks();
  jest
    .spyOn(AppState, 'addEventListener')
    .mockReturnValue({ remove: jest.fn() } as never);
  capabilities.mockResolvedValue(server);
  consents.mockResolvedValue([messageConsent, agentConsent]);
  grant.mockResolvedValue({} as never);
  revoke.mockResolvedValue(undefined);
  post.mockResolvedValue(run());
  jest.mocked(cancelAgentRun).mockResolvedValue(run({ status: 'CANCELLED' }));
  jest.mocked(getAgentRun).mockResolvedValue(run({ status: 'RUNNING' }));
});
afterEach(() => act(async () => root.unmount()));

describe('consent', () => {
  it('grants both consents with one tap', async () => {
    consents.mockResolvedValueOnce([]);
    await render();
    expect(text()).toContain('Trợ lý được xem gì của Bé Na?');
    expect(text()).toContain('OpenAI (Hoa Kỳ). Thời gian lưu: 30 ngày.');
    expect(find('Gọi cấp cứu 115')).toBeDefined();
    await press('Đồng ý và bắt đầu');
    expect(grant.mock.calls.map(call => call[1])).toEqual([
      expect.objectContaining({ purpose: 'AI_CHAT_MESSAGE_PROCESSING' }),
      {
        purpose: 'AI_AGENT_ASSIST',
        profileId: 7,
        dataCategories: [
          'MEDICATION_SCHEDULE',
          'MEDICATION_LOG',
          'BASIC_HEALTH',
          'DOCTOR_AVAILABILITY',
        ],
        noticeVersion: 'v1',
        acknowledged: true,
      },
    ]);
    expect(find('Câu hỏi của bạn')).toBeDefined();
  });

  it('does not ask for a consent that is live, or grant what was unticked', async () => {
    consents.mockResolvedValueOnce([messageConsent]);
    await render();
    await press('Lịch sử uống thuốc');
    await press('Đồng ý và bắt đầu');
    expect(grant).toHaveBeenCalledTimes(1);
    expect(grant.mock.calls[0][1].dataCategories).toEqual([
      'MEDICATION_SCHEDULE',
      'BASIC_HEALTH',
      'DOCTOR_AVAILABILITY',
    ]);
  });

  it('needs at least one category', async () => {
    consents.mockResolvedValueOnce([]);
    await render();
    for (const label of [
      'Lịch thuốc đang dùng',
      'Lịch sử uống thuốc',
      'Dị ứng thuốc và thông tin sức khỏe cơ bản',
      'Bác sĩ còn chỗ khám',
    ]) {
      await press(label);
    }
    expect(text()).toContain('Chọn ít nhất một mục.');
    expect(find('Đồng ý và bắt đầu').props.disabled).toBe(true);
  });

  it('retries only the consent that failed, with its key', async () => {
    consents.mockResolvedValueOnce([]);
    grant
      .mockResolvedValueOnce({} as never)
      .mockRejectedValueOnce(new Error('network'));
    await render();
    await press('Đồng ý và bắt đầu');
    expect(text()).toContain('Chưa lưu được lựa chọn.');
    await press('Đồng ý và bắt đầu');
    expect(grant).toHaveBeenCalledTimes(3);
    expect(grant.mock.calls[2]).toEqual(grant.mock.calls[1]);
  });

  it('stopping closes the conversation, revokes every grant and asks again', async () => {
    consents.mockResolvedValue([
      messageConsent,
      agentConsent,
      consent(3, 'AI_AGENT_ASSIST', 7),
      consent(4, 'AI_AGENT_ASSIST', 8),
    ]);
    await render();
    await ask('Hôm nay uống thuốc gì?');
    await press('Dừng dùng hồ sơ và thu hồi quyền');
    expect(revoke.mock.calls.map(call => call[1])).toEqual([2, 3]);
    expect(text()).not.toContain('Hôm nay có 2 lần uống.');
    expect(text()).toContain('Đã dừng. Trợ lý không còn xem hồ sơ này.');
    expect(find('Đồng ý và bắt đầu')).toBeDefined();
  });

  it('hides the conversation while the server has not answered yet', async () => {
    revoke.mockReturnValue(new Promise(() => {}));
    await render();
    await ask('Hôm nay uống thuốc gì?');
    act(() => {
      find('Dừng dùng hồ sơ và thu hồi quyền').props.onPress();
    });
    expect(text()).not.toContain('Hôm nay có 2 lần uống.');
    expect(find('Câu hỏi của bạn')).toBeUndefined();
  });

  it('hides the conversation even when stopping fails, and can retry', async () => {
    revoke.mockRejectedValueOnce(new Error('network'));
    await render();
    await ask('Hôm nay uống thuốc gì?');
    await press('Dừng dùng hồ sơ và thu hồi quyền');
    expect(text()).not.toContain('Hôm nay có 2 lần uống.');
    await press('Thử dừng lại');
    expect(find('Đồng ý và bắt đầu')).toBeDefined();
  });

  it('asks again when the consent ended during the conversation', async () => {
    await render();
    post.mockRejectedValueOnce(new ApiError('Không có quyền.', 403, '/x'));
    consents.mockResolvedValue([messageConsent]);
    await ask('Hỏi');
    expect(text()).toContain('Quyền xem hồ sơ đã kết thúc.');
    expect(find('Đồng ý và bắt đầu')).toBeDefined();
  });
});

describe('lost access', () => {
  const NO_ACCESS = 'Bạn không còn quyền sửa hồ sơ này';
  const loseAccess = async () => {
    await render();
    post.mockRejectedValueOnce(new ApiError('Không có quyền.', 403, '/x'));
  };

  it('says so when the consent is still live', async () => {
    await loseAccess();
    await ask('Hỏi');
    expect(text()).toContain(NO_ACCESS);
    expect(find('Câu hỏi của bạn')).toBeUndefined();
    expect(find('Thử lại')).toBeUndefined();
    expect(find('Gọi cấp cứu 115')).toBeDefined();
    await press('Hỏi chung, không dùng hồ sơ');
    expect(handlers.onOpenGeneral).toHaveBeenCalled();
  });

  it('says so when even the consents are refused', async () => {
    await loseAccess();
    consents.mockRejectedValue(new ApiError('Không có quyền.', 403, '/y'));
    await ask('Hỏi');
    expect(text()).toContain(NO_ACCESS);
    expect(text()).not.toContain('Kiểm tra mạng');
  });
});

describe('availability', () => {
  it('opens the general chat when the server has no agent', async () => {
    capabilities.mockResolvedValue({
      ...server,
      availableModes: ['GENERAL', 'PROFILE'],
    });
    await render();
    expect(handlers.onOpenGeneral).toHaveBeenCalledTimes(1);
    expect(find('Câu hỏi của bạn')).toBeUndefined();
  });

  it('offers a retry, the general chat and 115 without a connection', async () => {
    capabilities.mockRejectedValueOnce(new Error('network'));
    await render();
    expect(find('Gọi cấp cứu 115')).toBeDefined();
    expect(find('Hỏi chung, không dùng hồ sơ')).toBeDefined();
    await press('Thử lại');
    expect(find('Câu hỏi của bạn')).toBeDefined();
  });

  it('does not start over when the token is renewed', async () => {
    await render();
    await ask('Hôm nay uống thuốc gì?');
    await act(async () =>
      root.update(
        <CareAgentScreen
          {...(root.root.findByType(CareAgentScreen).props as Props)}
          accessToken="t2"
        />,
      ),
    );
    expect(capabilities).toHaveBeenCalledTimes(1);
    expect(text()).toContain('Hôm nay có 2 lần uống.');
  });
});

describe('conversation', () => {
  it('never puts the profile name into a starter question', async () => {
    await render({ prescriptionDraftId: 40 });
    const labels = root.root
      .findAll(node =>
        String(node.props.accessibilityLabel ?? '').startsWith('Hỏi: '),
      )
      .map(node => node.props.accessibilityLabel as string);
    expect(labels).toContain('Hỏi: Đơn này có gì cần lưu ý?');
    expect(labels.join()).not.toContain('Bé Na');
    await press('Hỏi: Đơn này có gì cần lưu ý?');
    expect(post.mock.calls[0][1]).toEqual({
      message: 'Đơn này có gì cần lưu ý?',
      profileId: 7,
      prescriptionDraftId: 40,
    });
  });

  it('shows only the warning and 115 in an emergency', async () => {
    const openURL = jest.spyOn(Linking, 'openURL').mockResolvedValue(undefined);
    post.mockResolvedValue(
      run({
        reply: 'Hãy gọi 115 ngay.',
        needsEmergency: true,
        needsDoctor: true,
        draftIds: [9],
        followUpQuestions: ['Đặt khám nhé?'],
      }),
    );
    await render();
    await ask('Bé khó thở, môi tím');
    expect(text()).toContain('Cần cấp cứu ngay');
    expect(getActionDraft).not.toHaveBeenCalled();
    expect(find('Hỏi: Đặt khám nhé?')).toBeUndefined();
    expect(find('Đặt lịch khám với bác sĩ')).toBeUndefined();
    await press('Gọi cấp cứu 115');
    expect(openURL).toHaveBeenCalledWith('tel:115');
  });

  it('lets the user type and stop while the agent works', async () => {
    post.mockResolvedValue(run({ status: 'RUNNING', stage: 'THINKING' }));
    await render();
    await ask('Hôm nay uống thuốc gì?');
    expect(text()).toContain('Đang suy nghĩ…');
    await act(async () =>
      find('Câu hỏi của bạn').props.onChangeText('Còn ngày mai?'),
    );
    expect(find('Câu hỏi của bạn').props.value).toBe('Còn ngày mai?');
    await press('Dừng trợ lý');
    expect(text()).toContain('Đã dừng.');
    expect(find('Gửi câu hỏi').props.disabled).toBe(false);
  });

  it('shows a plain answer, its limits and at most three next questions', async () => {
    post.mockResolvedValue(
      run({
        incomplete: true,
        needsDoctor: true,
        followUpQuestions: ['Một?', 'Hai?', 'Ba?', 'Bốn?'],
      }),
    );
    await render();
    await ask('Hỏi');
    expect(text()).toContain('Trợ lý chưa xem được hết dữ liệu');
    expect(find('Hỏi: Ba?')).toBeDefined();
    expect(find('Hỏi: Bốn?')).toBeUndefined();
    await press('Đặt lịch khám với bác sĩ');
    expect(handlers.onOpenBooking).toHaveBeenCalled();
  });

  it('closes an earlier draft when a later answer brings a new one', async () => {
    jest.mocked(getActionDraft).mockImplementation(
      async (_, id) =>
        ({
          id,
          type: 'FOLLOW_UP_BOOKING',
          status: 'PENDING',
          followUp: {},
          resultIds: [],
        } as never),
    );
    await render();
    post.mockResolvedValueOnce(run({ draftIds: [30] }));
    await ask('Đặt khám chiều mai');
    post.mockResolvedValueOnce(run({ runId: 6, draftIds: [31] }));
    await ask('Đổi sang sáng');
    expect(
      text().split('Phiếu này đã được thay bằng phiếu mới bên dưới.'),
    ).toHaveLength(2);
  });

  it('puts the keyboard away so that the answer has room', async () => {
    const dismiss = jest.spyOn(Keyboard, 'dismiss');
    await render();
    await ask('Đặt khám chiều mai');
    expect(dismiss).toHaveBeenCalled();
  });

  it('hands on a waiting medicine draft, not a booking or a used one', async () => {
    const statuses: Record<number, [string, string]> = {
      41: ['MEDICATION_BATCH', 'PENDING'],
      42: ['FOLLOW_UP_BOOKING', 'PENDING'],
      43: ['MEDICATION_BATCH', 'CANCELLED'],
    };
    jest.mocked(getActionDraft).mockImplementation(
      async (_, id) =>
        ({
          id,
          type: statuses[id][0],
          status: statuses[id][1],
          followUp: {},
          medications: [],
          resultIds: [],
        } as never),
    );
    await render({ prescriptionDraftId: 40 });
    post.mockResolvedValueOnce(run({ draftIds: [41, 42, 43] }));
    await ask('Bắt đầu từ ngày mai');
    expect(handlers.onPrescriptionDraft.mock.calls).toEqual([[41]]);
  });

  it('tells the user when the prescription is no longer attached', async () => {
    await render({ prescriptionDraftId: 40 });
    post.mockRejectedValueOnce(new ApiError('Không còn chờ.', 400, '/x'));
    await ask('Hôm nay uống thuốc gì?');
    expect(handlers.onPrescriptionDraft).toHaveBeenCalledWith(undefined);
    expect(text()).toContain('Đơn vừa quét không còn kèm theo câu hỏi');
    expect(text()).toContain('Hôm nay có 2 lần uống.');
  });

  it('offers 115 next to a question that could not be sent', async () => {
    post.mockRejectedValueOnce(new Error('network'));
    await render();
    await ask('Bé khó thở');
    expect(find('Gọi cấp cứu 115')).toBeDefined();
  });

  it('offers to send again after an error', async () => {
    post.mockRejectedValueOnce(new Error('network'));
    await render();
    await ask('Hỏi');
    expect(text()).toContain('Chưa gửi được. Kiểm tra kết nối rồi thử lại.');
    await press('Gửi lại câu hỏi');
    expect(text()).toContain('Hôm nay có 2 lần uống.');
  });
});
