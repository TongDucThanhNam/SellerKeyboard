#!/usr/bin/env python3
"""Builds app/src/main/assets/english_words.txt, the English words the keyboard can suggest.

Which words exist comes from SCOWL (http://wordlist.aspell.net), how common they are from the
English fiction part of Google Books Ngram (CC BY 3.0), books since 1990. Both allow any use as long
as their notices, app/src/main/assets/licenses/english_words.txt, stay in the app. A few words of
today's chats and shops are added by hand, because books hardly use them.

    python3 scripts/build-english-words.py <folder for downloads>

Needs curl and awk, and reads 700 MB the first time. Only the counts are kept in the folder.
"""
import math
import pathlib
import re
import subprocess
import sys
import tarfile
from concurrent.futures import ThreadPoolExecutor

SCOWL = "https://downloads.sourceforge.net/wordlist/scowl-2020.12.07.tar.gz"
BOOKS = "http://storage.googleapis.com/books/ngrams/books/googlebooks-eng-fiction-all-1gram-20120701-{}.gz"
TARGET = pathlib.Path(__file__).parent.parent / "app/src/main/assets/english_words.txt"

# SCOWL sorts words into levels, from 10 for the best known ones to 95 for the oddest.
LEVELS = (10, 20, 35, 40, 50, 55, 60, 70)
SPELLINGS = ("english", "american", "british")

# Frequencies are logarithmic, from 0 to 255: 10 more means about four times as common.
FREQUENCY_STEP = 1.15
MIN_FREQUENCY = 144
MIN_FREQUENCY_OF_SHORT_WORDS = {1: 256, 2: 200, 3: 160}
# Books write contractions in two parts, so they are not counted.
CONTRACTION_FREQUENCY = 190
CONTRACTIONS = """
    aren't can't couldn't could've didn't doesn't don't hadn't hasn't haven't he'd he'll he's here's
    how's I'd I'll I'm I've isn't it'd it'll it's let's might've mustn't needn't she'd she'll she's
    shouldn't should've that'd that'll that's there's they'd they'll they're they've wasn't we'd we'll
    we're we've weren't what's where's who'd who'll who's won't wouldn't would've y'all you'd you'll
    you're you've
""".split()
UNWANTED = re.compile(
    r"fuck|shit|cunt|nigg|faggot|whore|slut|porn|penis|vagina|bitch|puss(?:y|ies)$|masturb|orgasm|"
    r"blowjob|dildo|asshole|bastard|^(?:ass|arse|cum|tits?|boobs?|cocks?|dicks?|fags?|rapist|rape[ds]?|"
    r"anal|anus|nazis?|nude|nudes|sexy?|sexes|dyke)$"
)

NAMES = """
    Monday Tuesday Wednesday Thursday Friday Saturday Sunday January February April June July
    August September October November December Christmas Halloween Valentine English Vietnamese
    Vietnam Chinese China Korean Korea Japanese Japan Thai Thailand American America Singapore Taiwan
    Europe European Asia Asian France French Germany German Italy Italian London Paris Australia
    Canada India Russia Google Gmail Facebook Instagram YouTube Microsoft Samsung Android iPhone iPad
    Apple Sony Nike Adidas Amazon PayPal Visa Telegram
""".split()

# Too young for the books, or much more common in a chat than in them.
MODERN = {
    200: "ok online",
    185: """
        app website marketing feedback download voucher checkout laptop
    """,
    175: """
        apps inbox livestream upload login refund sneakers screenshot offline
    """,
    170: """
        TikTok Shopee Lazada Zalo WiFi Bluetooth USB influencer skincare smartphone username hoodie
        startup podcast workflow barcode template
    """,
    165: """
        freeship unboxing chatbot hashtag preorder restock oversize oversized selfie emoji smartwatch
        earbuds vouchers freelancer hotline sneaker blogger blog combo refunds trending signup logout
        sunscreen toner optimize analytics
    """,
    160: """
        unbox influencers dropshipping vlog powerbank smartphones livestreams livestreaming hashtags
        dropship vlogger touchscreen screenshots downloads refunded shipper concealer eyeliner
        eyeshadow moisturizer cleanser webinar stakeholder stakeholders roadmap optimization scalable
        dataset metrics metric frontend backend fullstack debug debugging unsubscribe subscriber
        homestay gluten cardio laptops adapter websites browser viral advert affiliate prepaid promo
        retailer joggers reschedule brainstorm brainstorming teamwork recruiter algorithm automation
        gamer spam cancellation smoothie milkshake cupcake vegan detox
    """,
}
# Words of shops and offices come before the ones of novels.
WORK_FREQUENCY = 190
WORK = """
    order shipping price available size stock color thanks thank hello please product customer
    payment delivery discount return refund cancel checkout tracking warranty seller cash sale store
    status address phone number email photo image quality shop shopping online website account
    password voucher coupon promotion feedback review support service brand model material cotton
    leather silk package invoice minimum quantity wholesale retail deposit balance transfer confirm
    confirmed receive received exchange appointment business calendar colleague company contract
    deadline document environment experience information interview management manager marketing meeting
    necessary office presentation professional project recommend recommended report request schedule
    solution technology training update urgent
""".split()


def download(url, target):
    if not target.exists():
        subprocess.run(["curl", "-sSfL", "--retry", "3", "-o", target, url], check=True)
    return target


def vocabulary(folder):
    words = set()
    with tarfile.open(download(SCOWL, folder / "scowl.tar.gz")) as files:
        for member in files:
            match = re.search(r"/final/([a-z]+)-words\.(\d+)$", member.name)
            if match and match[1] in SPELLINGS and int(match[2]) in LEVELS:
                words.update(files.extractfile(member).read().decode("latin-1").split())
    return words


def count_books(folder, letter):
    """Adds up how often each word that starts with [letter] occurs, whatever its capitals."""
    target = folder / f"{letter}.cnt"
    if not target.exists():
        script = (
            "set -o pipefail; curl -sSf --retry 3 \"$0\" | gzip -dc | LC_ALL=C awk -F'\\t' "
            "'$2 >= 1990 && $1 ~ /^[A-Za-z]+$/ { n[tolower($1)] += $3 } "
            "END { for (w in n) if (n[w] >= 40) print w, n[w] }'"
        )
        result = subprocess.run(
            ["bash", "-c", script, BOOKS.format(letter)], check=True, stdout=subprocess.PIPE
        )
        target.write_bytes(result.stdout)
    return [line.split()[:2] for line in target.read_text().splitlines()]


def is_wanted(word, frequency):
    if not re.fullmatch("[a-z]+", word) or UNWANTED.search(word):
        return False
    return frequency >= MIN_FREQUENCY_OF_SHORT_WORDS.get(len(word), MIN_FREQUENCY)


def letters_of(word):
    return re.sub("[^a-z]", "", word.lower())


def main():
    folder = pathlib.Path(sys.argv[1])
    folder.mkdir(parents=True, exist_ok=True)
    known = vocabulary(folder)
    counts = {}
    with ThreadPoolExecutor(4) as pool:
        for part in pool.map(lambda letter: count_books(folder, letter), "abcdefghijklmnopqrstuvwxyz"):
            counts.update((word, int(count)) for word, count in part)
    total = sum(counts.values())

    def frequency_of(word):
        return round(255 + math.log(counts.get(word, 1) / total, FREQUENCY_STEP))

    words = {word: frequency_of(word) for word in known if is_wanted(word, frequency_of(word))}
    for word in CONTRACTIONS:
        words[word] = CONTRACTION_FREQUENCY
    for name in NAMES:
        words.pop(name.lower(), None)
        words[name] = max(165, frequency_of(name.lower()))
    for frequency, modern in MODERN.items():
        for word in modern.split():
            words.pop(word.lower(), None)
            words[word] = max(frequency, frequency_of(word.lower()))
    for word in WORK:
        words[word] = max(WORK_FREQUENCY, frequency_of(word))

    ordered = sorted(words, key=lambda word: (letters_of(word), word))
    TARGET.write_text("".join(f"{word} {words[word]}\n" for word in ordered), encoding="ascii")
    print(f"{len(ordered)} words, {TARGET.stat().st_size} bytes")


if __name__ == "__main__":
    main()
