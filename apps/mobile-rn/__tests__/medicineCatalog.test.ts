import {
  findMedicine,
  sharedIngredientWarnings,
  suggestMedicineName,
} from '../src/screens/medicineCatalog';

describe('medicine catalog on the review screen', () => {
  it('finds a medicine by its generic or brand name, with or without marks', () => {
    expect(findMedicine('Paracetamol 500mg')?.ingredients).toEqual([
      'paracetamol',
    ]);
    expect(findMedicine('Hapacol 250')?.ingredients).toEqual(['paracetamol']);
    expect(findMedicine('AUGMENTIN 625mg')?.ingredients).toEqual([
      'amoxicillin',
      'acid clavulanic',
    ]);
    expect(findMedicine('Thuốc ho thảo dược ABC')).toBeUndefined();
  });

  it('suggests the right spelling when OCR misreads a letter', () => {
    expect(suggestMedicineName('Amoxicllin 250mg')).toBe('Amoxicillin 250mg');
    expect(suggestMedicineName('Paracetamo1 500mg')).toBe('Paracetamol 500mg');
    expect(suggestMedicineName('Viên Cetirizlne 10mg')).toBe(
      'Viên Cetirizine 10mg',
    );
  });

  it('suggests nothing when the name is already right or unknown', () => {
    expect(suggestMedicineName('Amoxicillin 250mg')).toBeUndefined();
    expect(suggestMedicineName('Hapacol 250')).toBeUndefined();
    // Vietnamese spellings are correct, not OCR mistakes.
    expect(suggestMedicineName('Amoxicilin 250mg')).toBeUndefined();
    expect(suggestMedicineName('Cetirizin 10mg')).toBeUndefined();
    // One letter apart is a different vitamin, not a typo.
    expect(suggestMedicineName('Vitamin D3 400IU')).toBeUndefined();
    expect(suggestMedicineName('Thuốc ho thảo dược ABC')).toBeUndefined();
    // Short names are too easy to "correct" into another medicine.
    expect(suggestMedicineName('Zinc 10mg')).toBeUndefined();
  });

  it('warns when two medicines share an active ingredient', () => {
    const warnings = sharedIngredientWarnings([
      'Panadol 500mg',
      'Amoxicillin 250mg',
      'Hapacol 250',
      'Augmentin 625mg',
      'Vitamin C 500mg',
    ]);
    expect(warnings[0]).toBe('Cùng hoạt chất paracetamol với thuốc 3.');
    expect(warnings[2]).toBe('Cùng hoạt chất paracetamol với thuốc 1.');
    expect(warnings[1]).toBe('Cùng hoạt chất amoxicillin với thuốc 4.');
    expect(warnings[3]).toBe('Cùng hoạt chất amoxicillin với thuốc 2.');
    expect(warnings[4]).toBeUndefined();
  });

  it('does not warn about the same card twice or about blank names', () => {
    expect(sharedIngredientWarnings(['', '', 'Paracetamol'])).toEqual([
      undefined,
      undefined,
      undefined,
    ]);
  });
});
