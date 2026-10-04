/* eslint-disable no-bitwise -- UTF-8 byte encoding requires bit masks and shifts. */
/**
 * Encode a STOMP frame as bytes. RN Android's text WebSocket transport drops
 * the trailing NUL terminator, so Spring never dispatches CONNECT/SEND.
 * Sending an ArrayBuffer preserves the terminator on the native bridge.
 */
export function encodeStompFrame(
  command: string,
  headers: Record<string, string>,
  body = '',
): ArrayBuffer {
  const headerText = Object.entries(headers)
    .map(([key, value]) => `${key}:${value}`)
    .join('\n');
  const text = `${command}\n${headerText}\n\n${body}\0`;
  const bytes: number[] = [];
  for (const character of text) {
    const codePoint = character.codePointAt(0)!;
    if (codePoint < 0x80) {
      bytes.push(codePoint);
    } else if (codePoint < 0x800) {
      bytes.push(0xc0 | (codePoint >> 6), 0x80 | (codePoint & 0x3f));
    } else if (codePoint < 0x10000) {
      bytes.push(
        0xe0 | (codePoint >> 12),
        0x80 | ((codePoint >> 6) & 0x3f),
        0x80 | (codePoint & 0x3f),
      );
    } else {
      bytes.push(
        0xf0 | (codePoint >> 18),
        0x80 | ((codePoint >> 12) & 0x3f),
        0x80 | ((codePoint >> 6) & 0x3f),
        0x80 | (codePoint & 0x3f),
      );
    }
  }
  return Uint8Array.from(bytes).buffer;
}
