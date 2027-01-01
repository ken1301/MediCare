import type { ChatCapabilities, ChatConsent, ChatMode } from '../api/aiChat';

export function isSecurePolicyUrl(value?: string) {
  return typeof value === 'string' && /^https:\/\//i.test(value.trim());
}

export function isChatCapabilitiesReady(
  capabilities: ChatCapabilities | null,
  mode: ChatMode | 'AGENT' = 'GENERAL',
) {
  return (
    capabilities?.featureEnabled === true &&
    Boolean(capabilities.noticeVersion?.trim()) &&
    Boolean(capabilities.provider?.trim()) &&
    Boolean(capabilities.region?.trim()) &&
    Boolean(capabilities.retention?.trim()) &&
    isSecurePolicyUrl(capabilities.privacyPolicyUrl) &&
    capabilities.availableModes?.includes('GENERAL') === true &&
    capabilities.availableModes.includes(mode)
  );
}

export function isLiveConsent(
  consent: ChatConsent,
  purpose: ChatConsent['purpose'],
  noticeVersion: string,
  profileId: number | null,
) {
  return (
    isUnrevokedConsent(consent, purpose, profileId) &&
    consent.noticeVersion === noticeVersion
  );
}

export function isUnrevokedConsent(
  consent: ChatConsent,
  purpose: ChatConsent['purpose'],
  profileId: number | null,
) {
  return (
    consent.purpose === purpose &&
    consent.profileId === profileId &&
    !consent.revokedAt &&
    Number.isFinite(Date.parse(consent.expiresAt)) &&
    Date.parse(consent.expiresAt) > Date.now()
  );
}
