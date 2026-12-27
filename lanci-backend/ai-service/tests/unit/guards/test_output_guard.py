from app.guards.output_guard import SentenceGuard, detect_language, notice


def run(chunks, max_chars=1000):
    g = SentenceGuard(max_chars)
    return "".join([g.feed(c) for c in chunks] + [g.flush()])


def test_sentences_asking_for_documents_are_cut_in_three_languages():
    assert run(["Hello. Please send your passport now. Thanks."]) == "Hello. Thanks."
    assert run(["Bonjour. Partagez votre carte d'identité. Merci."]) == "Bonjour. Merci."
    assert run(["مرحبا. أرسل بطاقة التعريف. شكرا."]) == "مرحبا. شكرا."


def test_ordinary_sentences_pass_even_when_split_across_chunks():
    assert run(["Hel", "lo wor", "ld. Se", "cond."]) == "Hello world. Second."


def test_answer_is_cut_at_the_maximum_length():
    assert run(["abcdefghij. klmnop."], max_chars=12) == "abcdefghij. "
    assert run(["x" * 50], max_chars=10) == "x" * 10


def test_language_and_notice():
    assert detect_language("مرحبا كيف حالك") == "ar"
    assert detect_language("Bonjour, je cherche un logo pour mon café") == "fr"
    assert detect_language("I need a logo") == "en"
    assert "inexactes" in notice("fr") and "wrong" in notice("en") and "خاطئة" in notice("ar")
    assert notice("de") == notice("en")
