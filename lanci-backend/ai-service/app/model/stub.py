"""A local stand-in for a provider: development and tests only. It writes a short, clearly marked draft in
the language of the question, so the whole platform can be run and tested without a provider key."""
import asyncio
from collections.abc import AsyncIterator

from app.guards.output_guard import detect_language
from app.model.port import Turn

DRAFTS = {
    "fr": "[brouillon de test] Bonjour, je m'appelle [votre prénom]. Votre proposition m'intéresse. "
          "Voici mon idée : {topic}. Je peux vous envoyer un exemple de mon travail. Cordialement.",
    "en": "[test draft] Hello, my name is [your first name]. Your project interests me. "
          "My idea: {topic}. I can share a sample of my work. Kind regards.",
    "ar": "[مسودة تجريبية] مرحبا، اسمي [اسمك]. يهمني مشروعكم. فكرتي: {topic}. يمكنني إرسال نموذج من عملي. تحياتي.",
}
BRIEF = ("TITLE: {topic}\nDESCRIPTION: [test draft] We need {topic}. Deliverables: final files in the agreed "
         "formats. Timeline: two weeks. Please share a short portfolio.")


class StubModel:
    name = "stub"

    def __init__(self, delay: float = 0.0):
        self.calls = 0
        self._delay = delay

    async def stream(self, system: str, turns: list[Turn], max_tokens: int) -> AsyncIterator[str]:
        self.calls += 1
        topic = turns[-1].content.strip()[:80] if turns else ""
        text = BRIEF.format(topic=topic) if "TITLE:" in system else DRAFTS[detect_language(topic)].format(topic=topic)
        for word in text.split(" "):
            if self._delay:
                await asyncio.sleep(self._delay)
            yield word + " "
