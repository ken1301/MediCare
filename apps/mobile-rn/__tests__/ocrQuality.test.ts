import {
  assessScanQuality,
  OCR_QUALITY_THRESHOLDS,
} from '../src/screens/ocrQuality';

describe('assessScanQuality', () => {
  it('flags a blurry photo first', () =>
    expect(
      assessScanQuality({ blurScore: 40, lineCount: 1, meanConfidence: 0.3 }),
    ).toBe('blurry'));

  it('flags too little text', () =>
    expect(
      assessScanQuality({ blurScore: 200, lineCount: 2, meanConfidence: 0.9 }),
    ).toBe('too_little_text'));

  it('flags low confidence', () =>
    expect(
      assessScanQuality({ blurScore: 200, lineCount: 8, meanConfidence: 0.5 }),
    ).toBe('low_confidence'));

  it('ignores missing measurements', () =>
    expect(
      assessScanQuality({
        blurScore: null,
        lineCount: 8,
        meanConfidence: null,
      }),
    ).toBe('ok'));

  it('accepts values exactly at the thresholds', () =>
    expect(
      assessScanQuality({
        blurScore: OCR_QUALITY_THRESHOLDS.blur,
        lineCount: OCR_QUALITY_THRESHOLDS.minLines,
        meanConfidence: OCR_QUALITY_THRESHOLDS.minConfidence,
      }),
    ).toBe('ok'));
});
