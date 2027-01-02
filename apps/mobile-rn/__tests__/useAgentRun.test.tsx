import React from 'react';
import { AppState } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  cancelAgentRun,
  getAgentRun,
  sendAgentMessage,
  type AgentRun,
} from '../src/api/agent';
import { ApiError } from '../src/api/http';
import { useAgentRun } from '../src/screens/useAgentRun';

jest.mock('../src/api/agent', () => ({
  sendAgentMessage: jest.fn(),
  getAgentRun: jest.fn(),
  cancelAgentRun: jest.fn(),
}));

const post = jest.mocked(sendAgentMessage);
const poll = jest.mocked(getAgentRun);
const cancel = jest.mocked(cancelAgentRun);
const act = ReactTestRenderer.act;

const run = (patch: Partial<AgentRun> = {}): AgentRun => ({
  runId: 5,
  conversationId: 9,
  status: 'RUNNING',
  stage: 'THINKING',
  followUpQuestions: [],
  needsDoctor: false,
  needsEmergency: false,
  incomplete: false,
  draftIds: [],
  ...patch,
});
const done = (patch: Partial<AgentRun> = {}) =>
  run({ status: 'COMPLETED', reply: 'Hôm nay có 2 lần uống.', ...patch });

type Options = Parameters<typeof useAgentRun>[0];
let hook: ReturnType<typeof useAgentRun>;
let changeAppState: (state: string) => void;
let root: ReactTestRenderer.ReactTestRenderer;
const consentLost = jest.fn();

function Host(props: Options) {
  hook = useAgentRun(props);
  return null;
}
const element = (patch: Partial<Options> = {}) => (
  <Host
    accessToken="t"
    profileId={7}
    familyId={3}
    onConsentLost={consentLost}
    {...patch}
  />
);
const mount = (patch: Partial<Options> = {}) =>
  act(async () => {
    root = ReactTestRenderer.create(element(patch));
  });
const send = (text: string) => act(async () => hook.send(text));
const wait = (ms: number) =>
  act(async () => {
    await jest.advanceTimersByTimeAsync(ms);
  });
const lastTurn = () => hook.turns[hook.turns.length - 1];

beforeEach(() => {
  jest.useFakeTimers();
  jest.resetAllMocks();
  jest.spyOn(AppState, 'addEventListener').mockImplementation(((
    _: string,
    listener: (state: string) => void,
  ) => {
    changeAppState = listener;
    return { remove: jest.fn() };
  }) as never);
  post.mockResolvedValue(run());
  poll.mockResolvedValue(run());
  cancel.mockResolvedValue(run({ status: 'CANCELLED' }));
});
afterEach(async () => {
  await act(async () => root.unmount());
  jest.useRealTimers();
});

it('shows progress at once, then the answer', async () => {
  let answer!: (value: AgentRun) => void;
  post.mockReturnValue(new Promise(resolve => (answer = resolve)));
  await mount();
  await send('  Hôm nay uống thuốc gì?  ');
  expect(hook.isRunning).toBe(true);
  expect(hook.stageText).toBe('Đang gửi…');
  expect(lastTurn().question).toBe('Hôm nay uống thuốc gì?');

  poll.mockResolvedValueOnce(run({ stage: 'get_medication_schedule' }));
  await act(async () => answer(run()));
  expect(hook.stageText).toBe('Đang suy nghĩ…');
  await wait(1000);
  expect(hook.stageText).toBe('Đang xem lịch thuốc…');

  poll.mockResolvedValueOnce(done());
  await wait(1000);
  expect(hook.isRunning).toBe(false);
  expect(hook.stageText).toBeNull();
  expect(lastTurn().run?.reply).toBe('Hôm nay có 2 lần uống.');
  await wait(5000);
  expect(poll).toHaveBeenCalledTimes(2);
});

it('keeps the conversation and attaches the prescription only to its start', async () => {
  post.mockResolvedValue(done());
  await mount({ prescriptionDraftId: 40 });
  await send('Đơn này có gì cần lưu ý?');
  await send('Bắt đầu từ ngày mai');
  expect(post.mock.calls.map(call => call[1])).toEqual([
    {
      message: 'Đơn này có gì cần lưu ý?',
      profileId: 7,
      prescriptionDraftId: 40,
    },
    { message: 'Bắt đầu từ ngày mai', profileId: 7, conversationId: 9 },
  ]);
});

it('asks without the prescription once the server no longer has it', async () => {
  const onPrescriptionLost = jest.fn();
  post.mockRejectedValueOnce(
    new ApiError('Đơn thuốc này không còn chờ xác nhận.', 400, '/x'),
  );
  post.mockResolvedValueOnce(done());
  await mount({ prescriptionDraftId: 40, onPrescriptionLost });
  await send('Hôm nay uống thuốc gì?');
  expect(post).toHaveBeenCalledTimes(2);
  expect(post.mock.calls[1][1]).toEqual({
    message: 'Hôm nay uống thuốc gì?',
    profileId: 7,
  });
  expect(post.mock.calls[1][2]).not.toBe(post.mock.calls[0][2]);
  expect(onPrescriptionLost).toHaveBeenCalledTimes(1);
  expect(hook.turns).toHaveLength(1);
  expect(lastTurn()).toMatchObject({ lostPrescription: true });
  expect(lastTurn().run?.reply).toBe('Hôm nay có 2 lần uống.');
});

it('shows a refusal that has nothing to do with a prescription', async () => {
  post.mockRejectedValueOnce(new ApiError('Câu hỏi quá dài.', 400, '/x'));
  await mount();
  await send('Hỏi');
  expect(post).toHaveBeenCalledTimes(1);
  expect(lastTurn().error).toBe('Câu hỏi quá dài.');
});

it('resends with the same key after a lost answer', async () => {
  post.mockRejectedValueOnce(new Error('network'));
  await mount();
  await send('Hỏi');
  expect(lastTurn().error).toBe('Chưa gửi được. Kiểm tra kết nối rồi thử lại.');
  expect(lastTurn().canRetry).toBe(true);
  post.mockResolvedValueOnce(done());
  await act(async () => hook.retry());
  expect(hook.turns).toHaveLength(1);
  expect(lastTurn().error).toBeUndefined();
  expect(post.mock.calls[1][2]).toBe(post.mock.calls[0][2]);
  expect(post.mock.calls[1][1]).toEqual(post.mock.calls[0][1]);
});

it('resends with a new key after a failed run', async () => {
  post.mockResolvedValueOnce(
    run({ status: 'FAILED', errorCode: 'AI_UNAVAILABLE' }),
  );
  await mount();
  await send('Hỏi');
  expect(lastTurn().error).toBe('Trợ lý chưa trả lời được. Bạn thử lại nhé.');
  await act(async () => hook.retry());
  expect(post.mock.calls[1][2]).not.toBe(post.mock.calls[0][2]);
});

it('resends with a new key after a 503', async () => {
  post.mockRejectedValueOnce(new ApiError('Trợ lý đang bận.', 503, '/x'));
  await mount();
  await send('Hỏi');
  expect(lastTurn().error).toBe('Trợ lý đang bận. Thử lại sau ít phút.');
  await act(async () => hook.retry());
  expect(post.mock.calls[1][2]).not.toBe(post.mock.calls[0][2]);
});

it('starts a new conversation after the old one ended', async () => {
  post.mockResolvedValueOnce(done());
  await mount();
  await send('Một');
  post.mockRejectedValueOnce(new ApiError('Hãy bắt đầu cuộc mới.', 409, '/x'));
  await send('Hai');
  expect(lastTurn().error).toBe('Hãy bắt đầu cuộc mới.');
  await act(async () => hook.retry());
  expect(post.mock.calls[2][1]).toEqual({ message: 'Hai', profileId: 7 });
});

it('ignores an empty question and a second send while running', async () => {
  await mount();
  await send('   ');
  await send('Một');
  await send('Hai');
  expect(post).toHaveBeenCalledTimes(1);
  expect(hook.turns).toHaveLength(1);
});

it('stops the running turn', async () => {
  await mount();
  await send('Hỏi');
  await act(async () => hook.stop());
  expect(cancel).toHaveBeenCalledWith('t', 5, 3);
  expect(hook.isRunning).toBe(false);
  expect(lastTurn().run?.status).toBe('CANCELLED');
  await wait(3000);
  expect(poll).not.toHaveBeenCalled();
});

it('shows the answer when it had already arrived before the stop', async () => {
  cancel.mockResolvedValue(done());
  await mount();
  await send('Hỏi');
  await act(async () => hook.stop());
  expect(lastTurn().run?.status).toBe('COMPLETED');
});

it('stops a turn whose sending has not been answered yet', async () => {
  let answer!: (value: AgentRun) => void;
  post.mockReturnValue(new Promise(resolve => (answer = resolve)));
  await mount();
  await send('Hỏi');
  await act(async () => hook.stop());
  expect(hook.stageText).toBe('Đang dừng…');
  await act(async () => answer(run()));
  expect(cancel).toHaveBeenCalledTimes(1);
  expect(hook.isRunning).toBe(false);
});

it('shows the finished answer after five minutes in the background', async () => {
  await mount();
  await send('Hỏi');
  await act(async () => changeAppState('background'));
  await wait(300_000);
  expect(poll).not.toHaveBeenCalled();
  poll.mockResolvedValueOnce(done());
  await act(async () => changeAppState('active'));
  expect(lastTurn().run?.reply).toBe('Hôm nay có 2 lần uống.');
  expect(lastTurn().error).toBeUndefined();
  expect(cancel).not.toHaveBeenCalled();
});

it('gives up after 75 seconds and cancels', async () => {
  await mount();
  await send('Hỏi');
  await wait(74_000);
  expect(hook.isRunning).toBe(true);
  await wait(3000);
  expect(cancel).toHaveBeenCalledTimes(1);
  expect(hook.isRunning).toBe(false);
  expect(lastTurn().error).toBe(
    'Việc này lâu hơn dự kiến nên đã dừng. Bạn thử lại hoặc hỏi ngắn hơn.',
  );
});

it('blames the connection, not the question, when the server cannot be reached', async () => {
  await mount();
  await send('Câu hỏi');
  poll.mockRejectedValue(new TypeError('Network request failed'));
  await wait(78_000);
  expect(hook.isRunning).toBe(false);
  expect(lastTurn()).toMatchObject({
    error:
      'Mất kết nối nên chưa nhận được câu trả lời. Kiểm tra mạng rồi thử lại.',
    canRetry: true,
  });

  // The server may have finished meanwhile, so the same request is repeated.
  post.mockResolvedValue(done());
  await act(async () => hook.retry());
  expect(post.mock.calls[1].slice(1, 3)).toEqual(
    post.mock.calls[0].slice(1, 3),
  );
  expect(lastTurn().run?.reply).toBe('Hôm nay có 2 lần uống.');
});

it('counts the time from when the server took the question', async () => {
  let answer!: (value: AgentRun) => void;
  post.mockReturnValue(new Promise(resolve => (answer = resolve)));
  await mount();
  await send('Câu hỏi');
  await wait(74_000);
  await act(async () => answer(run()));
  await wait(10_000);
  expect(hook.isRunning).toBe(true);
  expect(cancel).not.toHaveBeenCalled();
});

it('keeps the turn when the token is renewed', async () => {
  await mount();
  await send('Hỏi');
  await act(async () => root.update(element({ accessToken: 't2' })));
  await wait(1000);
  expect(post).toHaveBeenCalledTimes(1);
  expect(cancel).not.toHaveBeenCalled();
  expect(poll).toHaveBeenLastCalledWith('t2', 5, 3);
});

it('cancels the running turn when the screen closes', async () => {
  await mount();
  await send('Hỏi');
  await act(async () => root.unmount());
  expect(cancel).toHaveBeenCalledWith('t', 5, 3);
});

it('cancels a turn that is answered after the screen closed', async () => {
  let answer!: (value: AgentRun) => void;
  post.mockReturnValue(new Promise(resolve => (answer = resolve)));
  await mount();
  await send('Hỏi');
  await act(async () => root.unmount());
  await act(async () => answer(run()));
  expect(cancel).toHaveBeenCalledTimes(1);
});

it('reports lost consent from sending and from a run', async () => {
  post.mockRejectedValueOnce(new ApiError('Không có quyền.', 403, '/x'));
  await mount();
  await send('Hỏi');
  expect(consentLost).toHaveBeenCalledTimes(1);
  await send('Hỏi lại');
  poll.mockResolvedValueOnce(
    run({ status: 'FAILED', errorCode: 'CONSENT_REVOKED' }),
  );
  await wait(1000);
  expect(consentLost).toHaveBeenCalledTimes(2);
  expect(lastTurn().canRetry).toBe(false);
});

it('survives poll errors and says it is reconnecting', async () => {
  poll.mockRejectedValue(new Error('network'));
  await mount();
  await send('Hỏi');
  await wait(2000);
  expect(hook.isReconnecting).toBe(false);
  await wait(1000);
  expect(hook.isReconnecting).toBe(true);
  expect(hook.isRunning).toBe(true);
  poll.mockResolvedValueOnce(done());
  await wait(1000);
  expect(hook.isReconnecting).toBe(false);
  expect(lastTurn().run?.status).toBe('COMPLETED');
});
