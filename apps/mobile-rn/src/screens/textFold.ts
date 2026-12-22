const FROM =
  'àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ';
const TO =
  'aaaaaaaaaaaaaaaaaeeeeeeeeeeeiiiiiooooooooooooooooouuuuuuuuuuuyyyyyd';

/**
 * Lowercase without Vietnamese marks, one character per character so that
 * positions still match the original text. OCR often drops or swaps marks.
 */
export function fold(value: string) {
  let out = '';
  for (const char of value.toLowerCase()) {
    const index = FROM.indexOf(char);
    out += index >= 0 ? TO[index] : char;
  }
  return out;
}
