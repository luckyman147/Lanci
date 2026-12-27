"""What may leave the assistant (architecture v1.3, 9.1 step 5): sentences that ask for documents are cut,
the answer has a maximum length, and every reply carries the notice that answers can be wrong.
The guard works sentence by sentence so the answer can still be streamed."""
import re

NOTICES = {
    "fr": "Les réponses de l'IA peuvent être inexactes. Vérifiez avant d'envoyer.",
    "en": "AI answers can be wrong. Check them before you send.",
    "ar": "قد تكون إجابات الذكاء الاصطناعي خاطئة. تحقق منها قبل الإرسال.",
}
DOCUMENT_REQUEST = re.compile(
    r"(?i)(send|share|upload|provide|attach|envoy|partag|transmet|fournis|أرسل|شارك).{0,40}"
    r"(\bcin\b|passport|passeport|id card|carte d.identit|student card|carte [ée]tudiant|بطاقة|جواز)")
SENTENCE_END = re.compile(r"(?<=[.!?؟\n])")
FRENCH_HINTS = re.compile(r"(?i)\b(le|la|les|un|une|des|je|vous|bonjour|merci|pour|avec|est|dans)\b|[éèêàçù]")


def detect_language(text: str) -> str:
    letters = [c for c in text if c.isalpha()]
    if letters and sum("؀" <= c <= "ۿ" for c in letters) / len(letters) > 0.3:
        return "ar"
    return "fr" if len(FRENCH_HINTS.findall(text)) >= 2 else "en"


def notice(language: str) -> str:
    return NOTICES.get(language, NOTICES["en"])


class SentenceGuard:
    """Feed chunks in, get back text that is safe to send. Call `flush()` at the end."""

    def __init__(self, max_chars: int):
        self._buffer, self._left = "", max_chars

    def _emit(self, sentence: str) -> str:
        if DOCUMENT_REQUEST.search(sentence) or self._left <= 0:
            return ""
        out = sentence[: self._left]
        self._left -= len(out)
        return out

    def feed(self, chunk: str) -> str:
        self._buffer += chunk
        *done, self._buffer = SENTENCE_END.split(self._buffer)
        return "".join(self._emit(s) for s in done)

    def flush(self) -> str:
        rest, self._buffer = self._buffer, ""
        return self._emit(rest)
