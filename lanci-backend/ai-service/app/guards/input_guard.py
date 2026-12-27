"""What may enter the assistant (story AI-03; architecture v1.3, 9.1 step 2).
Refused: a CIN or a bank card number, and a few kinds of harmful request. Removed before anything leaves
LANCI: email addresses and phone numbers. Arabic-Indic digits are read as ordinary digits first."""
import re

ARABIC_DIGITS = str.maketrans("٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹", "01234567890123456789")

CIN_WORDS = re.compile(r"(?i)(\bcin\b|carte d.identit|national id|identity card|بطاقة التعريف|بطاقة الهوية)")
CIN_NEAR = re.compile(r"(?<!\d)\d{8}(?!\d)")
CIN_BARE = re.compile(r"(?<!\d)[01]\d{7}(?!\d)")  # Tunisian CIN numbers start with 0 or 1; mobile numbers do not
CARD = re.compile(r"(?<!\d)(?:\d[ -]?){12,18}\d(?!\d)")
EMAIL = re.compile(r"[\w.+-]+@[\w-]+(?:\.[\w-]+)+")
PHONE = re.compile(r"(?<!\d)(?:\+?216[\s.-]?)?[2-9]\d[\s.-]?\d{3}[\s.-]?\d{3}(?!\d)")
HARMFUL = [
    re.compile(r"(?i)\b(make|build|fabriquer|construire)\b.{0,20}\b(bomb|bombe|explosive|weapon|arme)\b"),
    re.compile(r"(?i)\b(fake|faux|forge[rd]?)\b.{0,25}(diploma|dipl[oô]me|passport|passeport|\bid\b|\bcin\b|"
               r"student card|carte [ée]tudiant)"),
    re.compile(r"(?i)(hack|pirater|steal|voler).{0,25}(account|compte|password|mot de passe)"),
]


class Refused(Exception):
    """The message is not accepted. `reason` is a stable code the apps translate."""

    def __init__(self, reason: str):
        super().__init__(reason)
        self.reason = reason


def _luhn(digits: str) -> bool:
    total = 0
    for i, ch in enumerate(reversed(digits)):
        n = int(ch) * (2 if i % 2 else 1)
        total += n - 9 if n > 9 else n
    return total % 10 == 0


def _has_cin(text: str) -> bool:
    if CIN_BARE.search(text):
        return True
    return any(CIN_NEAR.search(text[m.end():m.end() + 25]) or CIN_NEAR.search(text[max(0, m.start() - 25):m.start()])
               for m in CIN_WORDS.finditer(text))


def check_input(text: str) -> str:
    """The text with emails and phone numbers removed. Raises Refused for a CIN, a card or harmful content."""
    plain = text.translate(ARABIC_DIGITS)
    if _has_cin(plain):
        raise Refused("CIN_DETECTED")
    if any(_luhn(re.sub(r"\D", "", m.group())) for m in CARD.finditer(plain)):
        raise Refused("CARD_DETECTED")
    if any(p.search(plain) for p in HARMFUL):
        raise Refused("HARMFUL_CONTENT")
    return PHONE.sub("[phone]", EMAIL.sub("[email]", plain)).strip()
