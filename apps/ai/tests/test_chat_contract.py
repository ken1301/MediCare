import asyncio
import json
import unittest
from types import SimpleNamespace
from unittest.mock import patch

from fastapi import HTTPException
from pydantic import ValidationError

from provider_client import AiProviderError
from routers import chat
from schemas.chat_schemas import ChatV2Request, KnowledgeSnippet

ENABLED = SimpleNamespace(ai_enabled=True, has_api_key=True, ai_model_chat="test-model")


def general(message="Uống nhiều nước có tốt không?"):
    return ChatV2Request(schemaVersion="chat.v2", mode="GENERAL", message=message)


def profile(message="Lịch thuốc hôm nay có gì?"):
    return ChatV2Request(
        schemaVersion="chat.v2",
        mode="PROFILE",
        message=message,
        profileContext={
            "profileRef": "subject",
            "asOf": "2026-12-07T08:00:00Z",
            "facts": [
                {
                    "ref": "profile:medication:1",
                    "category": "MEDICATION_SCHEDULE",
                    "label": "Saved medication schedule",
                    "value": "name=Amoxicillin 250mg; timesPerDay=2",
                    "updatedAt": "2026-12-07T07:00:00Z",
                },
                {
                    "ref": "profile:growth:1",
                    "category": "GROWTH_RECORD",
                    "label": "Saved growth measurement",
                    "value": "recordDate=2026-11-30; weightKg=16.2",
                    "updatedAt": 1764460800.0,
                },
            ],
        },
    )


def provider_answer(**overrides):
    answer = {
        "reply": "Theo lịch đã lưu, hôm nay uống Amoxicillin 2 lần.",
        "intent": "medication_guidance",
        "summary": "Lịch thuốc hôm nay.",
        "advice": ["Đối chiếu nhãn thuốc."],
        "riskLevel": "low",
        "followUpQuestions": [],
        "recommendedActions": [],
        "needsDoctor": False,
        "needsEmergency": False,
        "sourceRefs": ["profile:medication:1"],
        "contextUsed": "PROFILE_FACTS",
    }
    answer.update(overrides)
    return answer


def run(request, answer):
    with patch.object(chat, "settings", ENABLED), patch(
        "routers.chat.call_structured_response", return_value=answer
    ) as provider:
        reply = asyncio.run(chat.chat_with_ai(request))
    return reply, provider


class ChatV2RequestTest(unittest.TestCase):
    def test_general_mode_refuses_profile_context(self):
        with self.assertRaises(ValidationError):
            ChatV2Request(
                schemaVersion="chat.v2",
                mode="GENERAL",
                message="x",
                profileContext={"profileRef": "subject", "facts": []},
            )

    def test_profile_mode_needs_context(self):
        with self.assertRaises(ValidationError):
            ChatV2Request(schemaVersion="chat.v2", mode="PROFILE", message="x")

    def test_unknown_fields_and_categories_are_refused(self):
        with self.assertRaises(ValidationError):
            ChatV2Request(schemaVersion="chat.v2", mode="GENERAL", message="x", userId=5)
        with self.assertRaises(ValidationError):
            ChatV2Request(
                schemaVersion="chat.v2",
                mode="PROFILE",
                message="x",
                profileContext={
                    "profileRef": "subject",
                    "facts": [
                        {"ref": "profile:notes:1", "category": "FREE_TEXT_NOTES", "label": "l", "value": "v"}
                    ],
                },
            )

    def test_old_chat_v1_shape_is_refused(self):
        with self.assertRaises(ValidationError):
            ChatV2Request(message="hello", consentGiven=True)


class ChatV2ReplyTest(unittest.TestCase):
    def test_profile_answer_keeps_only_refs_that_were_sent(self):
        reply, provider = run(
            profile(), provider_answer(sourceRefs=["profile:medication:1", "profile:medication:99"])
        )
        structured = reply.structured
        self.assertEqual(structured.schemaVersion, "chat.v2")
        self.assertEqual(structured.sourceRefs, ["profile:medication:1"])
        self.assertEqual(structured.contextUsed, "PROFILE_FACTS")
        self.assertEqual(structured.safety.disclaimer, chat.DISCLAIMER)
        # The facts reach the model as data, without any name.
        sent = json.loads(provider.call_args.kwargs["user_input"])
        self.assertEqual(sent["question"], "Lịch thuốc hôm nay có gì?")
        self.assertEqual([fact["ref"] for fact in sent["profileFacts"]], ["profile:medication:1", "profile:growth:1"])

    def test_general_answer_never_claims_profile_facts(self):
        reply, provider = run(general(), provider_answer(sourceRefs=["profile:medication:1"]))
        self.assertEqual(reply.structured.sourceRefs, [])
        self.assertEqual(reply.structured.contextUsed, "NONE")
        self.assertNotIn("profileFacts", json.loads(provider.call_args.kwargs["user_input"]))

    def test_emergency_flags_always_agree_and_offer_emergency_and_booking(self):
        reply, _ = run(
            general("Bé co giật"),
            provider_answer(riskLevel="high", needsEmergency=True, recommendedActions=["track_symptom"], sourceRefs=[]),
        )
        self.assertEqual(reply.structured.riskLevel, "emergency")
        self.assertTrue(reply.structured.safety.needsEmergency)
        self.assertTrue(reply.structured.safety.needsDoctor)
        self.assertEqual(reply.structured.recommendedActions, ["go_emergency", "book_doctor", "track_symptom"])

    def test_doctor_advice_offers_booking(self):
        reply, _ = run(general(), provider_answer(needsDoctor=True, sourceRefs=[]))
        self.assertEqual(reply.structured.recommendedActions, ["book_doctor"])

    def test_output_is_trimmed_to_backend_limits(self):
        reply, _ = run(
            general(),
            provider_answer(
                reply="a" * 5000,
                advice=[" ", "x"] + ["b"] * 20,
                followUpQuestions=["?"] * 20,
                sourceRefs=[],
            ),
        )
        self.assertLessEqual(len(reply.reply), chat.MAX_REPLY)
        self.assertEqual(reply.structured.advice[0], "x")
        self.assertEqual(len(reply.structured.advice), chat.MAX_ADVICE)
        self.assertEqual(len(reply.structured.followUpQuestions), chat.MAX_FOLLOW_UPS)

    def test_empty_reply_is_an_upstream_error(self):
        with patch.object(chat, "settings", ENABLED), patch(
            "routers.chat.call_structured_response", return_value=provider_answer(reply="  ")
        ):
            with self.assertRaises(HTTPException) as raised:
                asyncio.run(chat.chat_with_ai(general()))
        self.assertEqual(raised.exception.status_code, 502)

    def test_provider_failure_is_502_without_details(self):
        with patch.object(chat, "settings", ENABLED), patch(
            "routers.chat.call_structured_response", side_effect=AiProviderError("secret detail")
        ):
            with self.assertRaises(HTTPException) as raised:
                asyncio.run(chat.chat_with_ai(general()))
        self.assertEqual(raised.exception.status_code, 502)
        self.assertNotIn("secret", raised.exception.detail)

    def test_no_canned_answer_when_ai_is_off(self):
        off = SimpleNamespace(ai_enabled=False, has_api_key=False, ai_model_chat="m")
        with patch.object(chat, "settings", off), patch("routers.chat.call_structured_response") as provider:
            with self.assertRaises(HTTPException) as raised:
                asyncio.run(chat.chat_with_ai(general()))
        self.assertEqual(raised.exception.status_code, 503)
        provider.assert_not_called()

    def test_reply_serialises_with_the_backend_field_names(self):
        reply, _ = run(profile(), provider_answer())
        body = reply.model_dump()
        self.assertEqual(set(body), {"reply", "structured"})
        self.assertEqual(
            set(body["structured"]),
            {
                "schemaVersion",
                "intent",
                "summary",
                "advice",
                "riskLevel",
                "followUpQuestions",
                "recommendedActions",
                "safety",
                "sourceRefs",
                "contextUsed",
            },
        )
        self.assertEqual(set(body["structured"]["safety"]), {"needsDoctor", "needsEmergency", "disclaimer"})


if __name__ == "__main__":
    unittest.main()


class ChatV2HistoryAndKnowledgeTest(unittest.TestCase):
    def test_history_is_accepted_and_bounded(self):
        turns = [{"role": "user", "content": "a"}] * 12
        ChatV2Request(schemaVersion="chat.v2", mode="GENERAL", message="b", history=turns)
        with self.assertRaises(ValidationError):
            ChatV2Request(schemaVersion="chat.v2", mode="GENERAL", message="b", history=turns + turns[:1])
        with self.assertRaises(ValidationError):
            ChatV2Request(
                schemaVersion="chat.v2", mode="GENERAL", message="b", history=[{"role": "system", "content": "x"}]
            )
        with self.assertRaises(ValidationError):
            ChatV2Request(
                schemaVersion="chat.v2", mode="GENERAL", message="b", history=[{"role": "user", "content": "x" * 1001}]
            )

    def test_history_goes_under_previous_turns_as_data(self):
        request = ChatV2Request(
            schemaVersion="chat.v2",
            mode="GENERAL",
            message="Còn bé thì sao?",
            history=[
                {"role": "user", "content": "Sốt nên làm gì?"},
                {"role": "assistant", "content": "Uống đủ nước."},
            ],
        )
        document = json.loads(chat.build_user_input(request))
        self.assertEqual(document["previousTurns"][0], {"role": "user", "content": "Sốt nên làm gì?"})
        self.assertEqual(document["question"], "Còn bé thì sao?")
        self.assertIn("previousTurns", chat.CHAT_INSTRUCTIONS)

    def test_no_history_means_no_previous_turns(self):
        self.assertNotIn("previousTurns", json.loads(chat.build_user_input(general())))

    def test_knowledge_refs_that_were_sent_are_kept(self):
        request = ChatV2Request(
            schemaVersion="chat.v2",
            mode="GENERAL",
            message="Bé sốt",
            knowledgeSnippets=[{"ref": "kb:fever-child", "title": "Sốt ở trẻ", "text": "Theo dõi nhiệt độ."}],
        )
        reply, _ = run(request, provider_answer(sourceRefs=["kb:fever-child", "kb:made-up"], contextUsed="KNOWLEDGE"))
        self.assertEqual(reply.structured.sourceRefs, ["kb:fever-child"])
        self.assertEqual(reply.structured.contextUsed, "KNOWLEDGE")
        self.assertIn("kb:", chat.CHAT_INSTRUCTIONS)

    def test_profile_ref_wins_context_used_when_mixed(self):
        request = profile()
        request.knowledgeSnippets.append(
            KnowledgeSnippet(ref="kb:medication-safety", title="Dùng thuốc an toàn", text="Đọc nhãn thuốc.")
        )
        reply, _ = run(request, provider_answer(sourceRefs=["kb:medication-safety", "profile:medication:1"]))
        self.assertEqual(reply.structured.sourceRefs, ["kb:medication-safety", "profile:medication:1"])
        self.assertEqual(reply.structured.contextUsed, "PROFILE_FACTS")
