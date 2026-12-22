/**
 * Keeps the last general-mode AI chat in memory while the app runs, so leaving
 * the chat screen and coming back does not lose it. Never written to storage,
 * cleared on logout, and only ever restored after the server confirms the
 * message consent is still live. Profile-mode answers are never kept.
 */
export type SavedGeneralChat<T> = {
  conversationId: number;
  messages: T[];
};

let saved: { key: string; chat: SavedGeneralChat<unknown> } | null = null;

export function rememberGeneralChat<T>(key: string, chat: SavedGeneralChat<T>) {
  saved = { key, chat: { ...chat, messages: [...chat.messages] } };
}

export function recallGeneralChat<T>(key: string): SavedGeneralChat<T> | null {
  if (!saved || saved.key !== key) return null;
  return saved.chat as SavedGeneralChat<T>;
}

export function forgetGeneralChat() {
  saved = null;
}
