import { formatRelativeTime } from '../src/ui/relativeTime';

const now = new Date(2026, 11, 7, 12, 0, 0);
const ago = (ms: number) => new Date(now.getTime() - ms).toISOString();

describe('formatRelativeTime', () => {
  it('hides missing or invalid values', () => {
    expect(formatRelativeTime(undefined, now)).toBe('');
    expect(formatRelativeTime('not a date', now)).toBe('');
  });

  it('uses short Vietnamese steps for the first week', () => {
    expect(formatRelativeTime(ago(20_000), now)).toBe('Vừa xong');
    expect(formatRelativeTime(ago(5 * 60_000), now)).toBe('5 phút trước');
    expect(formatRelativeTime(ago(2 * 3_600_000), now)).toBe('2 giờ trước');
    expect(formatRelativeTime(ago(3 * 86_400_000), now)).toBe('3 ngày trước');
  });

  it('treats future timestamps as just now and old ones as a date', () => {
    expect(formatRelativeTime(ago(-60_000), now)).toBe('Vừa xong');
    expect(
      formatRelativeTime(new Date(2026, 10, 2, 9).toISOString(), now),
    ).toBe('02/11/2026');
  });
});
