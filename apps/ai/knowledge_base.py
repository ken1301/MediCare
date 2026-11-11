"""Small, reviewed knowledge allowlist for the GENERAL chat pilot."""

from dataclasses import dataclass
import unicodedata


@dataclass(frozen=True)
class KnowledgeSource:
    ref: str
    title: str
    url: str
    reviewed_at: str
    content: str
    keywords: tuple[str, ...]


SOURCES = (
    KnowledgeSource(
        ref="medlineplus-medicine-safety",
        title="Medicine safety: Filling your prescription",
        url="https://medlineplus.gov/ency/patientinstructions/000766.htm",
        reviewed_at="2026-04-10",
        content=(
            "For an existing prescription, follow the label and the instructions from the "
            "prescriber. Do not take another person's medicine or use expired medicine. "
            "Do not crush or open a pill unless a health professional says it is safe. "
            "Tell health professionals about medicine allergies and all medicines, "
            "supplements, and herbs; contact them about unusual or bothersome side effects."
        ),
        keywords=("thuoc", "lieu", "don thuoc", "toa", "tac dung phu", "di ung", "medicine", "dose", "prescription"),
    ),
    KnowledgeSource(
        ref="who-medication-without-harm",
        title="Medication without harm: Policy brief",
        url="https://www.who.int/publications/i/item/9789240062764",
        reviewed_at="2024-03-07",
        content=(
            "The World Health Organization identifies medication-related harm as an "
            "important patient-safety issue and emphasizes coordinated medication-safety "
            "practices, including attention to high-risk situations, polypharmacy, and "
            "transitions of care."
        ),
        keywords=("thuoc", "lieu", "don thuoc", "toa", "medicine", "dose", "medication"),
    ),
)


def _normalize(value: str) -> str:
    decomposed = unicodedata.normalize("NFD", value.lower())
    return "".join(char for char in decomposed if unicodedata.category(char) != "Mn")


def retrieve_knowledge(message: str) -> list[KnowledgeSource]:
    normalized = _normalize(message)
    matching = [
        source
        for source in SOURCES
        if any(keyword in normalized for keyword in source.keywords)
    ]
    return matching[:2]


def source_by_ref(ref: str) -> KnowledgeSource | None:
    return next((source for source in SOURCES if source.ref == ref), None)
