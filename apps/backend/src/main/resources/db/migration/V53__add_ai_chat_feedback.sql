-- Thumbs up or down on one AI answer. One vote per user and message; a repeat vote updates it.
-- Rows disappear with their message, so chat history retention also removes feedback.
CREATE TABLE ai_chat_feedback (
    id BIGSERIAL PRIMARY KEY,
    message_id BIGINT NOT NULL REFERENCES ai_chat_messages (id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    rating VARCHAR(8) NOT NULL,
    reason VARCHAR(20),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_ai_chat_feedback_message_user UNIQUE (message_id, user_id),
    CONSTRAINT chk_ai_chat_feedback_rating CHECK (rating IN ('UP', 'DOWN')),
    CONSTRAINT chk_ai_chat_feedback_reason CHECK (
        reason IS NULL OR reason IN ('WRONG_INFO', 'NOT_RELEVANT', 'HARD_TO_UNDERSTAND', 'OTHER'))
);

CREATE INDEX idx_ai_chat_feedback_user ON ai_chat_feedback (user_id);
