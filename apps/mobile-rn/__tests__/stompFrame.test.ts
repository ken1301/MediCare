import { encodeStompFrame } from '../src/api/stompFrame';
import { decodeStompFrame } from '../test-utils/stompTestUtils';

describe('encodeStompFrame', () => {
  it('preserves UTF-8 content and the STOMP NUL terminator in a binary frame', () => {
    const bytes = encodeStompFrame(
      'SEND',
      { destination: '/app/chat.sendMessage' },
      '{"content":"Cảm ơn bác sĩ 👩‍⚕️"}',
    );
    const data = new Uint8Array(bytes);
    expect(data[data.length - 1]).toBe(0);
    expect(decodeStompFrame(bytes)).toBe(
      'SEND\ndestination:/app/chat.sendMessage\n\n{"content":"Cảm ơn bác sĩ 👩‍⚕️"}\0',
    );
  });
});
