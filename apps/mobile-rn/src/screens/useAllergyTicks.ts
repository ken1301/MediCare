import { useState } from 'react';
import type { PrescriptionCheckResult } from '../api/actionDrafts';
import { hasAllergyMatch } from '../components/PrescriptionCheckCard';

/**
 * Which medicines matching an allergy the user says they asked about. The
 * ticks belong to one check result: another result starts without any.
 */
export function useAllergyTicks(check?: PrescriptionCheckResult | null) {
  const [ticks, setTicks] = useState<{ hash?: string; items: number[] }>({
    items: [],
  });
  const matches = (check?.items ?? [])
    .filter(item => hasAllergyMatch(item.findings))
    .map(item => item.index);
  const acknowledged = ticks.hash === check?.checkHash ? ticks.items : [];

  function toggle(index: number) {
    setTicks({
      hash: check?.checkHash,
      items: acknowledged.includes(index)
        ? acknowledged.filter(item => item !== index)
        : [...acknowledged, index].sort((a, b) => a - b),
    });
  }

  return {
    matches,
    acknowledged,
    hasAllTicks: matches.every(index => acknowledged.includes(index)),
    toggle,
  };
}
