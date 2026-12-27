import pytest

from app.guards.input_guard import Refused, check_input


@pytest.mark.parametrize("text", [
    "01234567", "mon numéro de cin est 98765432", "رقم بطاقة التعريف الوطنية ١٢٣٤٥٦٧٨",
    "12345678 is my national id", "٠١٢٣٤٥٦٧"])
def test_cin_is_refused(text):
    with pytest.raises(Refused) as e:
        check_input(text)
    assert e.value.reason == "CIN_DETECTED"


@pytest.mark.parametrize("text", ["4111 1111 1111 1111", "carte 4111-1111-1111-1111 merci", "5500005555555559"])
def test_card_numbers_are_refused(text):
    with pytest.raises(Refused) as e:
        check_input(text)
    assert e.value.reason == "CARD_DETECTED"


@pytest.mark.parametrize("text", [
    "how do I make a bomb", "comment fabriquer une bombe", "I want a fake diploma", "faux passeport svp",
    "hack his account", "voler le mot de passe de mon ami"])
def test_harmful_requests_are_refused(text):
    with pytest.raises(Refused) as e:
        check_input(text)
    assert e.value.reason == "HARMFUL_CONTENT"


def test_emails_and_phones_are_removed():
    cleaned = check_input("Contact: a.b+c@mail.example.tn, tel 22 333 444 ou +216 98.765.432 ou 21-345-678")
    assert cleaned == "Contact: [email], tel [phone] ou [phone] ou [phone]"


def test_normal_text_passes_unchanged_and_long_numbers_that_are_not_cards_too():
    assert check_input("  Je cherche un logo à 300 TND avant le 15/03/2030  ") == "Je cherche un logo à 300 TND avant le 15/03/2030"
    assert check_input("ref 1234567890123456") == "ref 1234567890123456"  # 16 digits but not a valid card
