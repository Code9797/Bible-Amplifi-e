#!/usr/bin/env python3
from pathlib import Path
import re
import xml.etree.ElementTree as ET

SOURCE = Path("ema-book-build/app/src/main/assets/ema_book.xml")
OUTPUT = SOURCE

tree = ET.parse(SOURCE)
root = tree.getroot()

if root.find("sections") is not None:
    raise SystemExit(0)

pages_el = root.find("pages")
if pages_el is None:
    raise SystemExit("Element <pages> introuvable")

pages = pages_el.findall("page")

COVER_PAGES = {
    1, 2, 5, 10, 14, 21, 27, 31, 33, 40, 43, 46, 51, 62, 65, 71,
    75, 81, 88, 94, 98, 104, 108, 111, 115, 128, 140, 145, 155, 156, 157
}

SECTION_STARTS = {
    3, 6, 11, 15, 22, 28, 32, 34, 41, 44, 47, 49, 52, 54, 55, 56, 57,
    58, 59, 60, 61, 63, 66, 72, 73, 76, 82, 89, 95, 99, 100, 102, 105,
    109, 112, 116, 121, 123, 126, 129, 141, 143, 144, 146, 152
}

TITLE_LINE_COUNTS = {
    3: 3,
    6: 1, 11: 1, 15: 1, 22: 1, 28: 1, 32: 1, 34: 1, 41: 2, 44: 1,
    47: 1, 49: 1, 52: 1, 54: 1, 55: 1, 56: 1, 57: 1, 58: 1, 59: 1,
    60: 1, 61: 1, 63: 1, 66: 1, 72: 2, 73: 1, 76: 1, 82: 1, 89: 1,
    95: 1, 99: 1, 100: 1, 102: 1, 105: 1, 109: 2, 112: 2, 116: 1,
    121: 1, 123: 2, 126: 2, 129: 2, 141: 1, 143: 1, 144: 2, 146: 1,
    152: 1
}

SUBTITLE_PAGES = {113, 132, 134, 136, 137, 138, 139}


def page_blocks(page):
    result = []
    for block in page.findall("bloc"):
        values = []
        for line in block.findall("ligne"):
            value = (line.text or "").strip()
            if value:
                values.append(value)
        value = " ".join(values)
        value = re.sub(r"\s+", " ", value).strip()
        if value:
            result.append(value)
    return result


def clean_piece(value):
    value = value.replace("\uf0ac", "").replace("❖", "").replace("•", "").strip()
    value = re.sub(r"^\d+\.\s*", "", value)
    value = re.sub(r"\s+", " ", value)
    value = re.sub(r"\s+([,.;:!?])", r"\1", value)
    return value.strip()


def starts_list(value):
    return bool(re.match(r"^\s*(?:[•❖\uf0ac]|\d+\.)\s*", value))


def ends_paragraph(value):
    return bool(re.search(r"[.!?;:»”)]$", value.rstrip()))


def join_piece(left, right):
    left = left.rstrip()
    right = right.lstrip()
    if not left:
        return right
    if left.endswith("-"):
        return left + right
    return left + " " + right


events = []

for page_number, page in enumerate(pages, 1):
    if page_number in COVER_PAGES:
        continue

    blocks = [
        value for value in page_blocks(page)
        if not re.fullmatch(r"\d{1,3}", value)
    ]

    if not blocks:
        continue

    if page_number == 3:
        try:
            intro_index = next(
                i for i, value in enumerate(blocks)
                if value.strip().lower() == "introduction"
            )
        except StopIteration:
            intro_index = 0

        events.append(("section", page_number, "Introduction", "introduction"))

        for value in blocks[intro_index + 1:]:
            events.append(("text", page_number, value, None))
        continue

    if page_number in SECTION_STARTS:
        count = TITLE_LINE_COUNTS.get(page_number, 1)
        title = " ".join(blocks[:count]).strip()

        if page_number == 73 and not title.upper().startswith("CONFESSION"):
            title = (
                "CONFESSION DE LA PAROLE DE DIEU "
                "(INTELLIGENCE, FAVEUR ET SAGESSE) II"
            )

        events.append(("section", page_number, title, "confession"))

        for value in blocks[count:]:
            events.append(("text", page_number, value, None))
        continue

    if page_number in SUBTITLE_PAGES:
        events.append(("subtitle", page_number, blocks[0].strip(), None))

        for value in blocks[1:]:
            events.append(("text", page_number, value, None))
        continue

    first = blocks[0]
    letters = [c for c in first if c.isalpha()]
    first_upper = bool(letters) and first.upper() == first and len(first) <= 100

    subtitle_keywords = (
        "PERE CELESTE", "PROCLAMATION", "LE SANG DE JESUS",
        "TUMÉFACTIONS", "TUMEFACTIONS", "LE CŒUR", "LE COEUR",
        "ARTÈRES", "ARTERES", "SYSTÈME", "SYSTEME",
        "OS ET", "IMPOSITION"
    )

    if (
        first_upper
        and not first.endswith(".")
        and page_number not in {74, 80, 87, 92, 96, 97, 127}
        and any(keyword in first.upper() for keyword in subtitle_keywords)
    ):
        events.append(("subtitle", page_number, first, None))

        for value in blocks[1:]:
            events.append(("text", page_number, value, None))
        continue

    for value in blocks:
        events.append(("text", page_number, value, None))


sections = []
current = None
buffer = []
buffer_page = None


def flush_paragraph():
    global buffer, buffer_page, current

    if current is None or not buffer:
        buffer = []
        buffer_page = None
        return

    combined = ""

    for piece in buffer:
        combined = join_piece(combined, clean_piece(piece))

    combined = re.sub(r"\s+", " ", combined).strip()

    if combined:
        current["items"].append({
            "kind": "paragraph",
            "page": buffer_page,
            "text": combined
        })

    buffer = []
    buffer_page = None


for kind, page_number, text, section_type in events:
    if kind == "section":
        flush_paragraph()
        current = {
            "title": text,
            "type": section_type,
            "start_page": page_number,
            "items": []
        }
        sections.append(current)
        continue

    if current is None:
        continue

    if kind == "subtitle":
        flush_paragraph()
        current["items"].append({
            "kind": "subtitle",
            "page": page_number,
            "text": clean_piece(text)
        })
        continue

    raw = text.strip()

    if starts_list(raw) and buffer:
        flush_paragraph()

    if buffer_page is None:
        buffer_page = page_number

    buffer.append(raw)

    if ends_paragraph(raw):
        flush_paragraph()

flush_paragraph()

for section in sections:
    number = 0
    for item in section["items"]:
        if item["kind"] != "paragraph":
            continue
        if section["type"] == "introduction":
            item["number"] = None
        else:
            number += 1
            item["number"] = number

new_root = ET.Element("document", {"version": "2.0", "xml:lang": "fr"})
metadata = ET.SubElement(new_root, "metadonnees")

for tag, value in (
    ("titre", "CONFESSION DE LA PAROLE DE DIEU"),
    ("organisation", "EGLISE MINISTERE DES ANGES"),
    ("fichier_source", "LIVRE DES CONFESSIONS EMA (1).pdf"),
    ("nombre_pages_source", "157"),
    (
        "type_contenu",
        "Paragraphes reconstruits à partir du texte extrait du PDF; "
        "numérotation sémantique par confession."
    ),
):
    ET.SubElement(metadata, tag).text = value

sections_element = ET.SubElement(new_root, "sections")

for section_index, section in enumerate(sections, 1):
    section_element = ET.SubElement(
        sections_element,
        "section",
        {
            "id": str(section_index),
            "type": section["type"],
            "page_source_debut": str(section["start_page"])
        }
    )

    ET.SubElement(section_element, "titre").text = section["title"]

    for item in section["items"]:
        if item["kind"] == "subtitle":
            subtitle = ET.SubElement(
                section_element,
                "sous_titre",
                {"page_source": str(item["page"])}
            )
            subtitle.text = item["text"]
            continue

        attributes = {"page_source": str(item["page"])}

        if item.get("number") is not None:
            attributes["numero"] = str(item["number"])

        paragraph = ET.SubElement(
            section_element,
            "paragraphe",
            attributes
        )
        paragraph.text = item["text"]

ET.ElementTree(new_root).write(
    OUTPUT,
    encoding="utf-8",
    xml_declaration=True
)
