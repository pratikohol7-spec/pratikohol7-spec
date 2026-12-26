#!/usr/bin/env python3
"""
Generates everything that Dicio needs to support the Indian languages described by `LANG.txt` files
in this folder: sentences, translated strings, and the words used to parse numbers and times.
Run it again after changing any of those files. Usage: python3 generate.py

LANG.txt format:
  @small, @scale, @frac_abs, @frac_add   comma-separated `VALUE word|other word`
  @hundred   words for "hundred", when separate from the number before it
  @plural    endings that can be attached to numbers and to other known words
  @dur       comma-separated `UNIT word|other word`
  @cat       semicolon-separated `CATEGORY word|other word`, see IndicExtractor.kt
  @say       day|days|hour|hours|minute|minutes|second|seconds
  @m         a macro, to be used as $name in the sentences
  @s         SKILL.SENTENCE: sentences separated by `;;`
  @t         translations of the strings in STRINGS, one per line, {1} and {d} are placeholders
"""
import json, os, re, shutil, sys
import unicodedata as ud
from xml.sax.saxutils import escape

HERE = os.path.dirname(os.path.abspath(__file__))
MAIN = os.path.join(HERE, "../../app/src/main")

STRINGS = """text_input_hint listening waiting start_listening settings here_is_what_i_can_do
grant_microphone_permission stt_say_something eval_no_match eval_no_match_repeat eval_network_error
skill_search_here_is_what_i_found skill_search_no_results skill_search_what_question
skill_weather_in_city_there_is_description skill_weather_could_not_find_city skill_open_opening
skill_open_unknown_app skill_calculator_could_not_calculate skill_telephone_unknown_contact
skill_telephone_found_contacts skill_telephone_confirm_call skill_telephone_calling
skill_telephone_not_calling skill_time_current_time skill_timer_how_much_time skill_timer_set
skill_timer_canceled skill_timer_no_active skill_timer_query skill_timer_expired
skill_navigation_navigating_to skill_navigation_specify_where skill_media_playing
skill_media_pausing skill_media_next skill_media_previous skill_flashlight_turned_on
skill_flashlight_turned_off skill_sentence_locate_phone skill_notify_no_notifications
skill_alarm_ask_time skill_alarm_set skill_alarm_showing skill_reminder_ask_time skill_reminder_set
skill_reminder_none skill_message_ask_body skill_message_confirm skill_message_sent
skill_message_not_sent skill_music_playing skill_current_date_today skill_battery_level
skill_battery_charging skill_volume_level skill_device_settings_opening skill_small_talk_greeting
skill_small_talk_how_are_you skill_small_talk_who_are_you skill_small_talk_thanks skill_random_heads
skill_random_tails skill_random_dice skill_sentence_example_telephone skill_sentence_example_timer
skill_sentence_example_current_time skill_sentence_example_weather skill_sentence_example_open
skill_sentence_example_search skill_sentence_example_calculator skill_sentence_example_flashlight
skill_sentence_example_alarm skill_sentence_example_reminder skill_sentence_example_message
skill_sentence_example_music skill_sentence_example_battery""".split()


def variants(word):
    """Speech recognizers and people are not consistent about nasalization and nukta."""
    result = {word}
    for base in list(result):
        result.add(base.replace("ज", "ज़"))
        result.add(base.replace("फ", "फ़"))
        result.add(base.replace("ড", "ড়"))
    for base in list(result):
        result.add(re.sub("[\u093c\u09bc\u0a3c\u0abc\u0b3c]", "", ud.normalize("NFD", base)))
    for base in list(result):
        for anusvara in "\u0902\u0982\u0a02\u0a82":
            chandrabindu = chr(ord(anusvara) - 1)
            result.add(base.replace(anusvara, chandrabindu))
            result.add(base.replace(chandrabindu, anusvara))
        # words are often spelled with either form of a nasal consonant
        result.add(base.replace("न्द", "ंद").replace("न्त", "ंत").replace("ञ्च", "ंच"))
    return {w for r in result for w in (ud.normalize("NFKD", r).lower(),)}


def words(spec):
    return sorted({v for w in spec.split("|") if w.strip() for v in variants(w.strip())})


def parse(path):
    data, macros, sentences = {}, {}, {}
    text = open(path, encoding="utf-8").read()
    head, strings = re.split(r"^@t ", text, flags=re.M)
    for line in head.strip().split("\n"):
        key, value = line.split(" ", 1)
        if key == "@m":
            name, value = value.split(" ", 1)
            macros[name] = value
        elif key == "@s":
            name, value = value.split(":", 1)
            skill, sentence = name.split(".")
            sentences.setdefault(skill, {})[sentence] = [s.strip() for s in value.split(";;")]
        else:
            data[key[1:]] = value
    return data, macros, sentences, strings.strip().split("\n")


def expand(sentence, macros):
    while "$" in sentence:
        sentence = re.sub(r"\$([a-z]+)", lambda m: "(" + macros[m.group(1)] + ")", sentence)
    # apostrophes and hyphens separate words
    sentence = re.sub(r"[^\s|()?.]*['ʼ-][^\s|()?.]*",
                      lambda m: "(" + " ".join(re.findall("[^'ʼ-]+", m.group())) + ")", sentence)
    return re.sub(r"\(\(([^()]*)\)\)", r"(\1)", sentence)


def pairs(spec, separator=","):
    for item in spec.split(separator):
        if item.strip():
            yield item.strip().split(" ", 1)


def tokenizer(data):
    seen, mappings, matches, durations = set(), [], [], {}

    def mapping(categories, spec):
        values = {}
        for value, names in spec:
            for word in words(names):
                if " " not in word and word not in seen:
                    seen.add(word)
                    values[word] = float(value) if "." in value else int(value)
        if values:
            mappings.append({"categories": categories, "values": values})

    mapping(["number"], pairs(data["small"]))
    mapping(["number", "hundred"], [("100", data.get("hundred", ""))])
    mapping(["number", "scale"], pairs(data["scale"]))
    mapping(["number"], pairs(data.get("frac_abs", "")))
    mapping(["number", "fraction_add"], pairs(data.get("frac_add", "")))

    categories = {}
    for category, names in pairs(data["cat"], ";"):
        for word in words(names):
            categories.setdefault(word, []).append(category)
    for unit, names in pairs(data["dur"]):
        durations["1 " + unit] = [w for w in words(names) if " " not in w]
    for word, cats in categories.items():
        if word not in seen:
            matches.append({"categories": cats, "values": [word]})

    return {
        "spaces": " \t\n\f\r;_!?<>|=[]{}~^`'\"।()",
        "characters_as_word": "%:-+.,/",
        "raw_number_categories": ["number", "raw"],
        "plural_endings": sorted(words(data["plural"])) if "plural" in data else [],
        "word_matches": matches,
        "number_mappings": mappings,
        "duration_words": durations,
        "duration_restrict_after_number": [],
    }


def write(path, content):
    path = os.path.join(MAIN, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(content)


def main():
    for file in sorted(os.listdir(HERE)):
        if not file.endswith(".txt"):
            continue
        lang = file[:-4]
        data, macros, sentences, strings = parse(os.path.join(HERE, file))

        for skill, ids in sentences.items():
            lines = []
            for sentence, alternatives in ids.items():
                lines.append(sentence + ":")
                lines += ["  - " + expand(s, macros) for s in alternatives]
                lines.append("")
            write(f"sentences/{lang}/{skill}.yml", "\n".join(lines))

        config = f"resources/config/indic-{lang}/"
        write(config + "tokenizer.json",
              json.dumps(tokenizer(data), ensure_ascii=False, indent=1) + "\n")
        names = ["day", "days", "hour", "hours", "minute", "minutes", "second", "seconds"]
        for name, word in zip(names, data["say"].split("|"), strict=True):
            write(config + name + ".word", word)
        shutil.copy(os.path.join(HERE, "date_time.json"), os.path.join(MAIN, config))

        path = os.path.join(MAIN, f"res/values-{lang}/strings.xml")
        generated = f"res/values-{lang}/strings_indic.xml"
        existing = set()
        if os.path.exists(path):
            existing = set(re.findall(r'name="([^"]+)"', open(path, encoding="utf-8").read()))
        xml = ['<?xml version="1.0" encoding="utf-8"?>',
               "<!-- generated by meta/indic/generate.py -->", "<resources>"]
        for name, value in zip(STRINGS, strings, strict=True):
            if name in existing:
                continue
            value = escape(value).replace("'", "\\'").replace('"', '\\"')
            value = re.sub(r"\{(\d)\}", r"%\1$s", value).replace("{d}", "%1$d")
            xml.append(f'    <string name="{name}">{value}</string>')
        write(generated, "\n".join(xml + ["</resources>", ""]))
        print(lang, len(sentences), "skills")


main()
