export function decodeStompFrame(bytes: ArrayBuffer): string {
  return decodeURIComponent(
    Array.from(
      new Uint8Array(bytes),
      byte => `%${byte.toString(16).padStart(2, '0')}`,
    ).join(''),
  );
}

export function sentStompFrames(send: jest.Mock): string[] {
  return send.mock.calls.map(([bytes]) =>
    decodeStompFrame(bytes as ArrayBuffer),
  );
}
