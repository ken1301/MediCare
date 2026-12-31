/** Common reasons the patient can tap instead of typing. */
export const bookingReasons = [
  'Tái khám',
  'Ho, sốt',
  'Hỏi về thuốc',
  'Khám định kỳ',
];

/** Finds the suggestion where it stands as a sentence of its own. */
function reasonPattern(reason: string) {
  return new RegExp(`(^|[.!?\\n]\\s*)${reason}(?:\\.\\s*|(?=\\s*$|\\n))`);
}

export function hasReason(note: string, reason: string) {
  return reasonPattern(reason).test(note);
}

/** Adds or removes a suggestion and leaves the patient's own words alone. */
export function toggleReason(note: string, reason: string) {
  if (hasReason(note, reason)) {
    return note
      .replace(reasonPattern(reason), '$1')
      .trim()
      .replace(/([^.])\.$/, '$1');
  }
  const written = note.trim();
  if (!written) return reason;
  return `${written}${/[.!?]$/.test(written) ? ' ' : '. '}${reason}`;
}
