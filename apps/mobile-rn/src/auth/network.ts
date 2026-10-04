const GOOGLE_CONNECTIVITY_URL = 'https://www.googleapis.com/generate_204';

export async function assertGoogleConnectivity(
  timeoutMs = 2500,
): Promise<void> {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const response = await fetch(GOOGLE_CONNECTIVITY_URL, {
      method: 'GET',
      signal: controller.signal,
    });
    if (!response.ok) {
      throw new Error(`Google connectivity returned ${response.status}.`);
    }
  } finally {
    clearTimeout(timeout);
  }
}
