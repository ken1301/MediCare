import { domainColors, getColors } from '../src/theme/tokens';

function luminance(hex: string) {
  const channels = hex
    .slice(1)
    .match(/.{2}/g)!
    .map(channel => parseInt(channel, 16) / 255)
    .map(channel =>
      channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4,
    );
  return channels[0] * 0.2126 + channels[1] * 0.7152 + channels[2] * 0.0722;
}

function contrast(first: string, second: string) {
  const values = [luminance(first), luminance(second)].sort((a, b) => b - a);
  return (values[0] + 0.05) / (values[1] + 0.05);
}

describe('MediCare design tokens', () => {
  it('preserves the original blue brand without losing readable domain labels', () => {
    expect(getColors('light').primary).toBe(domainColors.brand.primary);
    expect(domainColors.brand.primary).toBe('#00629D');
    for (const [domain, palette] of Object.entries(domainColors)) {
      expect(contrast(palette.primary, palette.surface)).toBeGreaterThanOrEqual(
        4.5,
      );
      expect(contrast(palette.primary, '#FFFFFF')).toBeGreaterThanOrEqual(4.5);
      expect(domain).toBeTruthy();
    }
  });
});
