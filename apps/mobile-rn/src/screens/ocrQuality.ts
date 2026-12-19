import type { ScanResult } from '../native/ocrScanner';

export type ScanQuality =
  | 'ok'
  | 'blurry'
  | 'too_little_text'
  | 'low_confidence';

/**
 * Starting thresholds from the design; tuned against real photos in the
 * emulator and phone run (see the note in __tests__/ocrQuality.test.ts).
 */
export const OCR_QUALITY_THRESHOLDS = {
  blur: 60,
  minLines: 3,
  minConfidence: 0.6,
} as const;

/** Missing measurements (null) never count against the photo. */
export function assessScanQuality(
  r: Pick<ScanResult, 'lineCount' | 'meanConfidence' | 'blurScore'>,
): ScanQuality {
  if (r.blurScore !== null && r.blurScore < OCR_QUALITY_THRESHOLDS.blur) {
    return 'blurry';
  }
  if (r.lineCount < OCR_QUALITY_THRESHOLDS.minLines) {
    return 'too_little_text';
  }
  if (
    r.meanConfidence !== null &&
    r.meanConfidence < OCR_QUALITY_THRESHOLDS.minConfidence
  ) {
    return 'low_confidence';
  }
  return 'ok';
}

/**
 * True when one edit replaced most of the text, as a paste over it or clearing it does.
 * A typo fix changes a few characters and keeps the rest, so the photo still matches.
 */
export function replacesMostOf(previous: string, next: string): boolean {
  if (!next.trim()) {
    return true;
  }
  let start = 0;
  const shorter = Math.min(previous.length, next.length);
  while (start < shorter && previous[start] === next[start]) {
    start++;
  }
  let end = 0;
  while (
    end < shorter - start &&
    previous[previous.length - 1 - end] === next[next.length - 1 - end]
  ) {
    end++;
  }
  return start + end < previous.length / 2;
}
