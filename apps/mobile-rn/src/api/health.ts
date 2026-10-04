import { requestJson } from './http';

export type BackendHealth = {
  status: 'UP' | 'DOWN' | string;
  groups?: string[];
};

export function getBackendHealth(timeoutMs?: number) {
  return requestJson<BackendHealth>('/actuator/health', { timeoutMs });
}
