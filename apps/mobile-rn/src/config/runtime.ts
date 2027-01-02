import { Platform } from 'react-native';

declare const process: {
  env: {
    RN_API_BASE_URL?: string;
    RN_API_TIMEOUT_MS?: string;
    RN_GOOGLE_WEB_CLIENT_ID?: string;
    RN_WS_URL?: string;
    RN_FEATURE_OCR_ENABLED?: string;
    RN_FEATURE_OCR_GROUP_MODEL_ENABLED?: string;
    RN_FEATURE_AI_CHAT_ENABLED?: string;
    RN_FEATURE_AI_AGENT_ENABLED?: string;
  };
};

/**
 * Local-first runtime configuration.
 *
 * The physical Android device uses `adb reverse tcp:8080 tcp:8080`, so
 * localhost is intentional here. An Android emulator should use 10.0.2.2;
 * keep that override in the next environment-config slice instead of
 * committing a machine-specific address or a secret.
 */
export const API_BASE_URL =
  process.env.RN_API_BASE_URL?.trim() || 'http://127.0.0.1:8080/api/v1';
export const API_TIMEOUT_MS = Number(process.env.RN_API_TIMEOUT_MS || 8000);
export const WS_URL =
  process.env.RN_WS_URL?.trim() || 'ws://127.0.0.1:8080/api/v1/ws';
// Public OAuth web client ID; never place a client secret in the mobile app.
export const GOOGLE_WEB_CLIENT_ID =
  process.env.RN_GOOGLE_WEB_CLIENT_ID?.trim() ||
  '848627235778-ksttuv5prb2pvf4gq0dl67igl3lng7rc.apps.googleusercontent.com';
export const OCR_FEATURE_ENABLED =
  process.env.RN_FEATURE_OCR_ENABLED?.trim().toLowerCase() === 'true';
// Off: ML Kit reads prescriptions. On: the project's own model reads first and
// ML Kit takes over when that model cannot run.
export const OCR_GROUP_MODEL_ENABLED =
  process.env.RN_FEATURE_OCR_GROUP_MODEL_ENABLED?.trim().toLowerCase() ===
  'true';
export const AI_CHAT_FEATURE_ENABLED =
  process.env.RN_FEATURE_AI_CHAT_ENABLED?.trim().toLowerCase() === 'true';
export const CARE_AGENT_FEATURE_ENABLED =
  process.env.RN_FEATURE_AI_AGENT_ENABLED?.trim().toLowerCase() === 'true';
export const IS_ANDROID = Platform.OS === 'android';
