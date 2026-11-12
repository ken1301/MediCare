import { API_BASE_URL, API_TIMEOUT_MS } from '../config/runtime';

export type ApiEnvelope<T> = {
  success?: boolean;
  message?: string;
  data: T;
};

export class ApiError extends Error {
  readonly status: number;
  readonly path: string;
  readonly code?: string;

  constructor(message: string, status: number, path: string, code?: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.path = path;
    this.code = code;
  }
}

type RequestOptions = {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  accessToken?: string;
  retryOnUnauthorized?: boolean;
  idempotencyKey?: string;
  timeoutMs?: number;
  familyId?: number | null;
  signal?: AbortSignal;
};

type AuthRecoveryHandler = () => Promise<string | null>;

let authRecoveryHandler: AuthRecoveryHandler | null = null;

export function configureAuthRecovery(handler: AuthRecoveryHandler | null) {
  authRecoveryHandler = handler;
}

function correlationId() {
  return `rn-${Date.now().toString(36)}-${Math.random()
    .toString(36)
    .slice(2, 10)}`;
}

export async function requestJson<T>(
  path: string,
  options: RequestOptions = {},
): Promise<T> {
  const controller = new AbortController();
  const timeout = setTimeout(
    () => controller.abort(),
    options.timeoutMs ?? API_TIMEOUT_MS,
  );
  const abortFromCaller = () => controller.abort();
  if (options.signal?.aborted) {
    controller.abort();
  } else {
    options.signal?.addEventListener('abort', abortFromCaller, { once: true });
  }
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'X-Correlation-Id': correlationId(),
  };

  if (options.body !== undefined) {
    const isFormData =
      typeof FormData !== 'undefined' && options.body instanceof FormData;
    if (!isFormData) {
      headers['Content-Type'] = 'application/json';
    }
  }
  if (options.accessToken) {
    headers.Authorization = `Bearer ${options.accessToken}`;
  }
  if (options.idempotencyKey) {
    headers['X-Idempotency-Key'] = options.idempotencyKey;
  }
  if (options.familyId && options.familyId > 0) {
    headers['X-Family-Id'] = String(options.familyId);
  }

  try {
    const response = await fetch(`${API_BASE_URL}${path}`, {
      method: options.method ?? 'GET',
      headers,
      body:
        options.body === undefined
          ? undefined
          : typeof FormData !== 'undefined' && options.body instanceof FormData
          ? options.body
          : JSON.stringify(options.body),
      signal: controller.signal,
    });
    const raw = await response.text();
    let payload: ApiEnvelope<T> | T | undefined;

    if (raw) {
      try {
        payload = JSON.parse(raw) as ApiEnvelope<T> | T;
      } catch {
        throw new ApiError(
          'Backend returned invalid JSON.',
          response.status,
          path,
        );
      }
    }

    if (
      !response.ok &&
      response.status === 401 &&
      !options.signal?.aborted &&
      options.accessToken &&
      options.retryOnUnauthorized !== false &&
      authRecoveryHandler
    ) {
      const nextAccessToken = await authRecoveryHandler();
      if (nextAccessToken && nextAccessToken !== options.accessToken) {
        return requestJson<T>(path, {
          ...options,
          accessToken: nextAccessToken,
          retryOnUnauthorized: false,
        });
      }
    }

    if (!response.ok) {
      const message =
        typeof payload === 'object' && payload !== null && 'message' in payload
          ? String(payload.message ?? 'Backend request failed.')
          : 'Backend request failed.';
      const code =
        typeof payload === 'object' && payload !== null && 'code' in payload
          ? String(payload.code ?? '') || undefined
          : undefined;
      throw new ApiError(message, response.status, path, code);
    }

    if (payload === undefined) {
      return undefined as T;
    }
    if (
      typeof payload === 'object' &&
      payload !== null &&
      'data' in payload &&
      Object.prototype.hasOwnProperty.call(payload, 'data')
    ) {
      return (payload as ApiEnvelope<T>).data;
    }
    return payload as T;
  } finally {
    clearTimeout(timeout);
    options.signal?.removeEventListener('abort', abortFromCaller);
  }
}
