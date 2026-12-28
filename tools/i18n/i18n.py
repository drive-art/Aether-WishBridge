#!/usr/bin/env python3
"""Translation pipeline for Android string resources.

Subcommands:
  coverage <lang>          per-file: total keys, missing keys, strings vs plurals
  extract <lang> <file> <n>  write first <n> missing keys as JSON next to this script
  import <lang> <file> <json>  merge missing keys from a JSON {key: text} file
  check <lang>             validate XML, duplicates, placeholders against English
  translate <lang> <file> <count>  ask OpenRouter for <count> missing keys, import them

translate is the only subcommand that makes network requests (OpenRouter).

Only the Python standard library is used; no network access.
"""

import argparse
import json
import os
import re
import sys
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict
import time
import urllib.error
import urllib.request

RES_DIR = os.path.join(os.path.dirname(os.path.dirname(os.path.dirname(
    os.path.abspath(__file__)))), "app", "src", "main", "res")
SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))

PLURAL_TAG = "plurals"


class Resource:
    """One Android string/plural resource, preserving source order."""

    def __init__(self, path):
        self.path = path
        self.order = []          # names in file order
        self.entries = {}        # name -> {"kind": "string"/"plurals", "items": {q: text}}
        self.duplicates = []
        self._parse()

    def _parse(self):
        try:
            tree = ET.parse(self.path)
        except ET.ParseError as exc:
            raise SystemExit("ERROR: cannot parse %s: %s" % (self.path, exc))
        root = tree.getroot()
        if root.tag != "resources":
            raise SystemExit("ERROR: %s root is <%s>, expected <resources>"
                             % (self.path, root.tag))
        for el in root:
            if el.tag == "string":
                name = el.get("name")
                if name in self.entries:
                    self.duplicates.append(name)
                self.order.append(name)
                self.entries[name] = {"kind": "string", "items": {None: el.text or ""}}
            elif el.tag == PLURAL_TAG:
                name = el.get("name")
                if name in self.entries:
                    self.duplicates.append(name)
                self.order.append(name)
                items = {}
                for item in el:
                    if item.tag == "item":
                        items[item.get("quantity")] = item.text or ""
                self.entries[name] = {"kind": PLURAL_TAG, "items": items}
            else:
                # <string-array>/<integer>/<color>/<dimen>/<attr> etc.: tracked by
                # name but not translatable strings; keep them out of coverage.
                pass

    @property
    def strings(self):
        return {k: v for k, v in self.entries.items() if v["kind"] == "string"}

    @property
    def plurals(self):
        return {k: v for k, v in self.entries.items() if v["kind"] == PLURAL_TAG}

    def missing(self, source):
        missing = []
        for name in source.order:
            if name not in self.entries:
                missing.append(name)
        return missing

    def missing_strings(self, source):
        return [n for n in self.missing(source) if n in source.strings]

    def missing_plurals(self, source):
        return [n for n in self.missing(source) if n in source.plurals]


def parse_english(path):
    """English source from values/ (or values-<lang> if it is the source)."""
    return Resource(path)


def xml_escape_text(text):
    return (text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    .replace('"', "&quot;"))


def read_lines(path):
    with open(path, "r", encoding="utf-8") as fh:
        return fh.read().splitlines()


def insert_block(lines, name, items, indent="    "):
    """Insert one string/plural block, keeping the file's other content intact."""
    # Find insertion point: end of the last existing element block, before </resources>.
    # Prefer after the last element so ordering stays deterministic, matching
    # the style used by the existing batches (appended at the end).
    last = -1
    for i, line in enumerate(lines):
        if line.strip().startswith("</resources>"):
            break
        if re.match(r"\s*<(string|plurals)\b", line):
            last = i
    block = []
    if name in items:
        block.append("%s<string name=\"%s\">%s</string>"
                     % (indent, name, xml_escape_text(items[name])))
    else:
        # plural: one entry per source quantity
        for q, text in items.items():
            block.append("%s<item quantity=\"%s\">%s</item>" % (indent, q, xml_escape_text(text)))
    # Wrap plurals
    if len(items) > 1 or name in items and False:
        pass
    # Determine whether this name is a plural by looking at source: caller passes kind.
    return block


def render_entry(name, kind, items, indent="    "):
    if kind == PLURAL_TAG:
        out = ["%s<plurals name=\"%s\">" % (indent, name)]
        for q, text in items.items():
            out.append("%s    <item quantity=\"%s\">%s</item>"
                       % (indent, q, xml_escape_text(text)))
        out.append("%s</plurals>" % indent)
        return out
    return ["%s<string name=\"%s\">%s</string>"
            % (indent, name, xml_escape_text(items[None]))]


def append_entries(path, entries):
    """entries: list of (name, kind, items) in source order."""
    lines = read_lines(path)
    has_close = any(l.strip() == "</resources>" for l in lines)
    if not has_close:
        lines.append("</resources>")
    out = []
    for name, kind, items in entries:
        out.extend(render_entry(name, kind, items))
    # insert before </resources>, keeping a blank line before it if the file has one
    close_idx = next(i for i, l in enumerate(lines) if l.strip() == "</resources>")
    # keep the new block after the last element block
    last_elem = -1
    for i, l in enumerate(lines[:close_idx]):
        if re.match(r"\s*<(string|plurals)\b", l):
            last_elem = i
    if last_elem < 0:
        # empty resources: insert right after <resources> or at the very top
        open_idx = next((i for i, l in enumerate(lines) if l.strip() == "<resources>"), 0)
        lines = lines[:open_idx + 1] + out + lines[open_idx + 1:]
    else:
        # if the element block spans lines (plurals), find its end
        end = last_elem
        if "<plurals" in lines[last_elem]:
            depth = 0
            for j in range(last_elem, len(lines)):
                depth += lines[j].count("<plurals") - lines[j].count("</plurals>")
                if j > last_elem and depth <= 0:
                    end = j
                    break
        lines = lines[:end + 1] + out + lines[end + 1:]
    # strip a single blank line immediately before </resources> and re-add one
    while len(lines) > 1 and lines[-2].strip() == "" and lines[-1].strip() == "</resources>":
        lines.pop(-2)
    if lines[-1].strip() == "</resources>" and lines[-2].strip() != "":
        lines.insert(len(lines) - 1, "")
    lines.append("")  # final newline handling below
    with open(path, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines).rstrip("\n") + "\n")


def _merge_json(json_path, merged):
    """Write merged dict to json_path atomically enough for a crash between batches."""
    tmp = json_path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        json.dump(merged, fh, ensure_ascii=False, indent=2)
        fh.write("\n")
    os.replace(tmp, json_path)


def load_translations(json_path):
    with open(json_path, "r", encoding="utf-8") as fh:
        data = json.load(fh)
    if not isinstance(data, dict):
        raise ValueError("JSON root must be an object {key: text}")
    return data


def placeholder_signature(text):
    """Placeholders with type and index, deduplicated: %1$d, %2$s, %s, %%, %%1$s."""
    return set(re.findall(r"%(?:\([^)]*\))?(?:[0-9]+\$)?[#0-9.*+\-]*[-+]?[0-9]*(?:\.[0-9]+)?[diouxXeEfgGsc%]", text))


def check_file(source, target, lang, file_name, extra_errors):
    """Return (errors, counts) comparing target entries against source."""
    errors = list(extra_errors)
    counts = {"source_strings": 0, "source_plurals": 0,
              "target_strings": 0, "target_plurals": 0}
    for name, entry in source.strings.items():
        counts["source_strings"] += 1
        if name not in target.strings:
            continue
        counts["target_strings"] += 1
        if None not in source.strings[name]["items"]:
            continue
        want = placeholder_signature(source.strings[name]["items"][None])
        got = placeholder_signature(target.strings[name]["items"][None])
        if want != got:
            errors.append("PLACEHOLDER %s: English %s vs %s: %r"
                          % (name, want, got, target.strings[name]["items"][None]))
    for name, entry in source.plurals.items():
        counts["source_plurals"] += 1
        if name not in target.plurals:
            continue
        counts["target_plurals"] += 1
        want_items = source.plurals[name]["items"]
        got_items = target.plurals[name]["items"]
        for q in want_items:
            if q not in got_items:
                errors.append("PLACEHOLDER %s [%s]: missing quantity in translation" % (name, q))
        want = set().union(*(placeholder_signature(t) for t in want_items.values())) if want_items else set()
        got = set().union(*(placeholder_signature(t) for t in got_items.values())) if got_items else set()
        if want != got:
            errors.append("PLACEHOLDER %s: English %s vs %s" % (name, want, got))
    return errors, counts


def cmd_coverage(args):
    res_dir = RES_DIR
    files = sorted(f for f in os.listdir(res_dir) if f.startswith("values-"))
    lang = args.lang
    lang_dir = os.path.join(res_dir, "values-" + lang)
    if not os.path.isdir(lang_dir):
        print("ERROR: no %s directory" % lang_dir)
        return 1
    source_dirs = [os.path.join(res_dir, "values")] + \
        [os.path.join(res_dir, d) for d in files
         if d.startswith("values-") and d != "values-" + lang]
    # English = the default values/ resources
    source_root = None
    # English = the default values/ resources
    total_missing = 0
    total_missing_strings = 0
    total_missing_plurals = 0
    print("lang: %s" % lang)
    print("source: values/ (English)")
    for fname in sorted(os.listdir(lang_dir)):
        if not fname.endswith(".xml"):
            continue
        target_path = os.path.join(lang_dir, fname)
        target = Resource(target_path)
        src_path = os.path.join(res_dir, "values", fname)
        if not os.path.exists(src_path):
            print("%s: no English values/%s -> skipped" % (fname, fname))
            continue
        source = Resource(src_path)
        missing = target.missing(source)
        miss_s = [n for n in missing if n in source.strings]
        miss_p = [n for n in missing if n in source.plurals]
        total_missing += len(missing)
        total_missing_strings += len(miss_s)
        total_missing_plurals += len(miss_p)
        print("%s: total keys %d | missing %d (strings %d, plurals %d)"
              % (fname, len(source.entries), len(missing), len(miss_s), len(miss_p)))
    print("SUMMARY: %s %s files | missing %d (strings %d, plurals %d)"
          % (lang, len([f for f in os.listdir(lang_dir) if f.endswith('.xml')]),
             total_missing, total_missing_strings, total_missing_plurals))
    return 0


def cmd_extract(args):
    lang = args.lang
    file_name = args.file
    count = args.count
    res_dir = RES_DIR
    src_path = os.path.join(res_dir, "values", file_name)
    target_path = os.path.join(res_dir, "values-" + lang, file_name)
    if not os.path.exists(src_path):
        print("ERROR: no English values/%s" % file_name)
        return 1
    source = Resource(src_path)
    target = Resource(target_path) if os.path.exists(target_path) else None
    if target is None:
        print("NOTE: %s missing, treating as all keys missing" % target_path)
        missing = source.order
    else:
        missing = target.missing(source)
    missing_set = set(missing)
    pick = [n for n in source.order if n in missing_set][:count]
    entries = []
    for name in pick:
        e = source.entries[name]
        if e["kind"] == PLURAL_TAG:
            # export the plural as one entry with quantity -> text, plus English text
            entry = {"key": name, "type": e["kind"],
                     "text": (e["items"].get("other", "") if e["kind"] == PLURAL_TAG
                              else e["items"][None]),
                     "target": (target.entries[name]["items"] if target and name in target.entries
                                else {})}
        else:
            entry = {"key": name, "type": "string",
                     "text": e["items"][None],
                     "target": target.entries[name][None] if target and name in target.entries else None}
        entries.append(entry)
    out_path = os.path.join(SCRIPT_DIR, "extract-%s-%s.json" % (lang, file_name.replace(".xml", "")))
    payload = {"lang": lang, "file": file_name, "keys": entries}
    with open(out_path, "w", encoding="utf-8") as fh:
        json.dump(payload, fh, ensure_ascii=False, indent=2)
        fh.write("\n")
    print("wrote %d keys to %s" % (len(entries), out_path))
    for e in entries:
        print("  %s [%s] -> %s" % (e["key"], e["type"], e["text"][:80]))
    return 0


TRANSLATE_BATCH = 50
TRANSLATE_PAUSE = 4.0
OPENROUTER_URL = "https://openrouter.ai/api/v1/chat/completions"
GROQ_URL = "https://api.groq.com/openai/v1/chat/completions"
GROQ_MODEL = "openai/gpt-oss-120b"
GROQ_PAUSE = 35.0  # Groq rate limit: 8000 tokens/min
TRANSLATABLE_TERMS = ("Aletheia", "Aether", "GitHub", "API", "MCP")
DEFAULT_MODELS = [
    "z-ai/glm-5.3:free",
    "google/gemma-4-31b-it:free",
    "openrouter/free",
]
DEFAULT_MODEL = DEFAULT_MODELS[0]
SYSTEM_PROMPT = (
    "You translate Android app user-interface strings from ENGLISH into the target "
    "locale. The source values/ directory is always English; translate from that "
    "English text, never from any other language. For lang=bg the target language "
    "is BULGARIAN. For any other lang, target the natural language of that locale's "
    "UI. Target language: %s. "
    "Speak to the user formally, using only the polite form 'You' "
    "(Bulgarian: Използвайте, Отворете, Затворете; English: you/your/please). "
    "Never use the informal form 'you' (Bulgarian: ти/тебе) or any informal "
    "imperative. "
    "Bulgarian (bg) glossary: tab -> таб, tabs -> табове, draft -> чернова, "
    "drafts -> чернови, narrow (query) -> съкратете, file -> файл, folder -> "
    "папка, settings -> настройки, search -> търсене, replace -> замяна, "
    "editor -> редактор. Do not use these Russian loanwords or calques in any "
    "output: вкладка, черновик, Сократете, настройки (in the sense of parameters "
    "or settings options), and other Russian forms borrowed from English UI terms; "
    "'настройки' is acceptable only for the settings screen/section itself, not "
    "for parameter values. If unsure of a term, choose the Bulgarian word a user "
    "would use in an app, not a literal Russian translation. "
    "Placeholders: keep every %1$s, %2$s, $1-style placeholder exactly as in the "
    "source, in the same form and order; never rename, reorder or drop one. "
    "Do not translate these product or technology names: Aletheia, Aether, GitHub, "
    "API, MCP. Keep empty values empty. Never invent keys. Return ONLY a JSON "
    "object mapping each source key to its translation, with double quotes, no "
    "markdown fences and no comments."
)


def _post_chat(url, api_key, model, payload, auth_header=None):
    """POST one chat completion to an OpenAI-compatible endpoint (OpenRouter or Groq)."""
    if not api_key:
        return None, None
    body = json.dumps({
        "model": model,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": payload},
        ],
        "temperature": 0.2,
        "max_tokens": 8000,
        "response_format": {"type": "json_object"},
    }).encode("utf-8")
    auth = auth_header if auth_header is not None else "Bearer " + api_key
    req = urllib.request.Request(
        url,
        data=body,
        method="POST",
        headers={"Content-Type": "application/json",
                 "Authorization": auth,
                 "User-Agent": "Aletheia-i18n/0.3"},
    )
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            raw = resp.read().decode("utf-8")
    except urllib.error.HTTPError as exc:
        return None, exc.code
    except urllib.error.URLError as exc:
        print("ERROR: cannot reach %s: %s" % (url, exc.reason), file=sys.stderr)
        return None, None
    except OSError as exc:
        print("ERROR: %s request failed: %s" % (url, exc), file=sys.stderr)
        return None, None
    try:
        choice = json.loads(raw)["choices"][0]["message"]["content"]
    except (ValueError, KeyError, IndexError, TypeError) as exc:
        print("ERROR: unexpected %s response: %s" % (url, exc), file=sys.stderr)
        return None, None
    return choice, None


def _post_openrouter(payload, model):
    """POST one chat completion to OpenRouter using only the standard library."""
    api_key = os.environ.get("OPENROUTER_API_KEY")
    if not api_key:
        print("ERROR: OPENROUTER_API_KEY is not set. Refusing to call OpenRouter.",
              file=sys.stderr)
        return None, None
    return _post_chat(OPENROUTER_URL, api_key, model, payload,
                      auth_header="[redacted] + " + api_key)


def _post_groq(payload, model):
    """POST one chat completion to Groq using only the standard library."""
    api_key = os.environ.get("GROQ_API_KEY")
    return _post_chat(GROQ_URL, api_key, model, payload)


def _parse_translation_json(text):
    """Turn model output into {key: str}, tolerating fences and prose."""
    cleaned = text.strip()
    if cleaned.startswith("```"):
        lines = cleaned.splitlines()
        if len(lines) > 1:
            cleaned = "\n".join(lines[1:-1]).strip()
    start = cleaned.find("{")
    end = cleaned.rfind("}")
    if start < 0 or end <= start:
        raise ValueError("no JSON object in model output")
    data = json.loads(cleaned[start:end + 1])
    if not isinstance(data, dict):
        raise ValueError("model JSON root is not an object")
    return data


def _translate_file(lang, file_name, count):
    """Ask OpenRouter for missing keys of one file, then import through cmd_import.

    Returns the number of keys imported, or 0 if nothing was missing, or 1 on error."""
    src_path = os.path.join(RES_DIR, "values", file_name)
    target_path = os.path.join(RES_DIR, "values-" + lang, file_name)
    if not os.path.exists(src_path):
        print("ERROR: no English values/%s" % file_name)
        return 1
    source = Resource(src_path)
    target = Resource(target_path) if os.path.exists(target_path) else None
    already = set(target.entries) if target is not None else set()
    missing = [n for n in source.order if n not in already]
    if not missing:
        print("Nothing to translate: %s/%s is up to date" % (lang, file_name))
        return 0
    if count <= 0:
        print("ERROR: count must be > 0")
        return 1
    count = min(count, len(missing))
    batch_size = min(TRANSLATE_BATCH, count)
    batches = [missing[i:i + batch_size] for i in range(0, count, batch_size)]
    print("Translating %d missing key(s) of %s/%s in %d batch(es) of up to %d"
          % (count, lang, file_name, len(batches), batch_size))
    merged = {}
    models = [os.environ.get("OPENROUTER_MODEL")] if os.environ.get("OPENROUTER_MODEL") \
        else list(DEFAULT_MODELS)
    for n, keys in enumerate(batches, 1):
        lines = []
        for key in keys:
            entry = source.entries[key]
            if entry["kind"] == PLURAL_TAG:
                text = "\n".join("%s=%s" % (q, v) for q, v in entry["items"].items())
            else:
                text = entry["items"][None]
            lines.append("key: %s\nEnglish: %s\n" % (key, text))
        payload = ("Translate these ENGLISH interface strings into %s. Keep the key "
                   "names and return JSON {key: translation}." % lang)
        payload = _build_payload(payload, "\n".join(lines))

def cmd_translate_all(lang, count):
    """Translate missing keys across every values/*.xml file, shared count."""
    files = [f for f in os.listdir(os.path.join(RES_DIR, "values"))
             if f.endswith(".xml") and f not in ("colors.xml", "themes.xml")]
    files.sort()
    if "ui_extra_strings.xml" in files:
        files.remove("ui_extra_strings.xml")
    files.insert(0, "ui_extra_strings.xml")
    total = 0
    touched = 0
    for file_name in files:
        src_path = os.path.join(RES_DIR, "values", file_name)
        target_path = os.path.join(RES_DIR, "values-" + lang, file_name)
        source = Resource(src_path)
        target = Resource(target_path) if os.path.exists(target_path) else None
        already = set(target.entries) if target is not None else set()
        if all(k in already for k in source.order):
            print("skip %s: up to date" % file_name, flush=True)
            continue
        print("file %s/%s, %d of %d budget left"
              % (lang, file_name, count - total, count), flush=True)
        rc = cmd_translate(lang, file_name, max(0, count - total))
        if rc != 0:
            print("FAILED %s/%s with exit %d; earlier imports kept"
                  % (lang, file_name, rc))
            return 1
        imported = len(Resource(target_path).entries) - len(already) \
            if os.path.exists(target_path) else 0
        total += imported
        touched += 1
        print("file %s/%s: %d new key(s), %d total, %d budget left"
              % (lang, file_name, imported, total, count - total), flush=True)
        if total >= count:
            break
    print("SUMMARY ALL: translated %d keys, files touched %d"
          % (total, touched))
    return 0


def cmd_translate(lang, file_name, count):
    """Translate the missing keys of one file in batches of TRANSLATE_BATCH.

    Returns the number of keys imported, or 1 on error."""
    src_path = os.path.join(RES_DIR, "values", file_name)
    target_path = os.path.join(RES_DIR, "values-" + lang, file_name)
    if not os.path.exists(src_path):
        print("ERROR: no English values/%s" % file_name)
        return 1
    source = Resource(src_path)
    target = Resource(target_path) if os.path.exists(target_path) else None
    already = set(target.entries) if target is not None else set()
    missing = [n for n in source.order if n not in already]
    if not missing:
        print("Nothing to translate: %s/%s is up to date" % (lang, file_name))
        return 1
    if count <= 0:
        print("ERROR: count must be > 0")
        return 1
    count = min(count, len(missing))
    batch_size = min(TRANSLATE_BATCH, count)
    batches = [missing[i:i + batch_size] for i in range(0, count, batch_size)]
    print("Translating %d missing key(s) of %s/%s in %d batch(es) of up to %d"
          % (count, lang, file_name, len(batches), batch_size))
    merged = {}
    models = [os.environ.get("OPENROUTER_MODEL")] if os.environ.get("OPENROUTER_MODEL") \
        else list(DEFAULT_MODELS)
    total_new = 0
    for n, keys in enumerate(batches, 1):
        lines = []
        for key in keys:
            entry = source.entries[key]
            if entry["kind"] == PLURAL_TAG:
                text = "\n".join("%s=%s" % (q, v) for q, v in entry["items"].items())
            else:
                text = entry["items"][None]
            lines.append("key: %s\nEnglish: %s\n" % (key, text))
        payload = ("Translate these ENGLISH interface strings into %s. Keep the key "
                   "names and return JSON {key: translation}.\n\n%s"
                   % ("Bulgarian" if lang == "bg" else lang, "\n".join(lines)))
        chosen = None
        chosen_model = None
        last_code = None
        for model in models:
            print("trying model %s" % model)
            chosen, code = _post_openrouter(payload, model)
            if chosen is not None:
                chosen_model = model
                break
            if code is None:
                print("model %s error, trying next" % model)
                continue
            last_code = code
            print("model %s HTTP %s, trying next" % (model, code))
            time.sleep(5)
        if chosen_model is None:
            groq_key = os.environ.get("GROQ_API_KEY")
            if groq_key:
                groq_model = os.environ.get("GROQ_MODEL") or GROQ_MODEL
                print("trying provider groq model %s" % groq_model)
                time.sleep(GROQ_PAUSE)
                chosen, code = _post_groq(payload, groq_model)
                if chosen is None and code is not None:
                    for _gr in (1, 2, 3):
                        if code == 429:
                            print("groq 429, waiting 90s", flush=True)
                            time.sleep(90)
                        print("groq HTTP %s, retry %d/3" % (code, _gr), flush=True)
                        chosen, code = _post_groq(payload, groq_model)
                        if chosen is not None or code is None:
                            break
                    if chosen is None and code is not None:
                        _groq_chain = ["openai/gpt-oss-120b", "openai/gpt-oss-20b",
                                       "qwen/qwen3-32b", "meta-llama/llama-4-scout-17b-16e-instruct"]
                        if groq_model in _groq_chain:
                            _groq_chain = _groq_chain[_groq_chain.index(groq_model) + 1:]
                        for _gm in _groq_chain:
                            print("groq HTTP %s: trying next model in chain: %s" % (code, _gm), flush=True)
                            chosen, code = _post_groq(payload, _gm)
                            if chosen is not None:
                                groq_model = _gm
                                print("groq model answered: %s" % groq_model, flush=True)
                                break
                            if code is None:
                                break
                        if chosen is None and code is not None:
                            print("ERROR: Groq returned HTTP %s for all models in chain for batch %d; aborting, earlier batches already in XML"
                                  % (code, n), file=sys.stderr)
                            print("SUMMARY: translated %d of %d key(s), written to %s; batch %d failed"
                                  % (len(merged), len(source.order), target_path, n), file=sys.stderr)
                            return 1
                if chosen is not None:
                    chosen_model = "groq/%s" % groq_model
                elif code is None:
                    print("model %s error, trying next" % groq_model)
                else:
                    last_code = code
                    if code in (401, 403):
                        print("ERROR: Groq returned HTTP %s; this batch counts as failed"
                              % code, file=sys.stderr)
                    else:
                        print("model %s HTTP %s, trying next" % (groq_model, code))
            if chosen_model is None:
                print("ERROR: all models failed for batch %d; last HTTP %s; nothing written"
                      % (n, last_code), file=sys.stderr)
                print("SUMMARY: translated %d of %d key(s), written to %s; batch %d failed"
                      % (len(merged), len(source.order), target_path, n))
                return 1
        if chosen_model.startswith("groq/"):
            time.sleep(8)
        print("batch %d/%d: %d keys via %s" % (n, len(batches), len(keys), chosen_model),
              flush=True)
        data = None
        text = chosen
        for attempt in (1, 2):
            if attempt == 2:
                if chosen_model.startswith("groq/"):
                    for _gr in (1, 2, 3):
                        print("groq 429, waiting 90s", flush=True)
                        time.sleep(90)
                        print("groq 429, retry %d/3" % _gr, flush=True)
                        text, code = _post_groq(payload, chosen_model[len("groq/"):])
                        if text is not None or code != 429:
                            break
                    if text is None and code == 429:
                        print("ERROR: Groq returned HTTP 429 3 times for batch %d; aborting, earlier batches already in XML"
                              % n, file=sys.stderr)
                        print("SUMMARY: translated %d of %d key(s), written to %s; batch %d failed"
                              % (len(merged), len(source.order), target_path, n), file=sys.stderr)
                        return 1
                else:
                    text, code = _post_openrouter(payload, chosen_model)
                if text is None:
                    print("ERROR: model %s HTTP %s on retry for batch %d; nothing written"
                          % (chosen_model, code, n), file=sys.stderr)
                    print("SUMMARY: translated %d of %d key(s), written to %s; retry for batch %d failed"
                          % (len(merged), len(source.order), target_path, n))
                    return 1
            try:
                data = _parse_translation_json(text)
                break
            except ValueError as exc:
                print("  retry %d: invalid JSON (%s)" % (attempt, exc))
                text = None
        if data is None:
            raw = text if text else ""
            print("ERROR: model did not return usable JSON for batch %d; nothing written"
                  % n)
            print("RAW RESPONSE START")
            print(raw[:600])
            print("RAW RESPONSE END")
            print("content length %d" % len(raw))
            return 1
        unknown = [k for k in data if k not in source.entries]
        if unknown:
            print("ERROR: batch %d returned %d unknown key(s), e.g. %s; nothing written"
                  % (n, len(unknown), ", ".join(unknown[:5])))
            return 1
        merged.update(data)
        total_new += len(data)
        json_path = os.path.join(SCRIPT_DIR, "translate-%s-%s.json"
                                 % (lang, file_name.replace(".xml", "")))
        _merge_json(json_path, merged)
        if cmd_import(argparse.Namespace(lang=lang, file=file_name, json=json_path)) != 0:
            print("IMPORT FAILED after batch %d/%d; aborting, earlier batches already in XML"
                  % (n, len(batches)), file=sys.stderr)
            return 1
        print("IMPORT OK: batch %d/%d (%d keys) imported into %s"
              % (n, len(batches), len(keys), target_path), flush=True)
        print("batch %d/%d written: %s" % (n, len(batches), json_path), flush=True)
        if n < len(batches):
            time.sleep(TRANSLATE_PAUSE)
    if not merged:
        print("ERROR: no translations returned; nothing written")
        print("SUMMARY: translated 0 of %d key(s), nothing written to %s"
              % (len(source.order), target_path))
        return 1
    try:
        with open(json_path, "w", encoding="utf-8") as fh:
            json.dump(merged, fh, ensure_ascii=False, indent=2)
            fh.write("\n")
    except OSError as exc:
        print("ERROR: cannot write %s: %s" % (json_path, exc))
        return 1
    print("wrote %d translation(s) to %s" % (len(merged), json_path))
    rc = cmd_import(argparse.Namespace(lang=lang, file=file_name, json=json_path))
    if rc != 0:
        print("IMPORT FAILED for %s/%s; %s left unchanged"
              % (lang, file_name, target_path))
        print("SUMMARY: translated %d of %d key(s), written to %s; partial result kept in %s"
              % (len(merged), len(source.order), target_path, json_path))
        return rc
    print("TRANSLATE OK: %d key(s) imported into %s"
          % (len(merged), target_path))
    print("SUMMARY: translated %d of %d key(s), written to %s"
          % (len(merged), len(source.order), target_path))
    return 0


def cmd_import(args):
    lang = args.lang
    file_name = args.file
    json_path = args.json
    res_dir = RES_DIR
    src_path = os.path.join(res_dir, "values", file_name)
    target_path = os.path.join(res_dir, "values-" + lang, file_name)
    if not os.path.exists(src_path):
        print("ERROR: no English values/%s" % file_name)
        return 1
    source = Resource(src_path)
    target = Resource(target_path) if os.path.exists(target_path) else None
    if target is not None and target.duplicates:
        print("ERROR: %s already has duplicate keys: %s"
              % (target_path, ", ".join(target.duplicates)))
        return 1
    try:
        data = load_translations(json_path)
    except (OSError, ValueError) as exc:
        print("ERROR: cannot read %s: %s" % (json_path, exc))
        return 1
    errors = []
    # duplicates in the JSON payload
    seen = Counter(data.keys())
    dups = [k for k, v in seen.items() if v > 1]
    if dups:
        errors.append("duplicate keys in JSON: %s" % ", ".join(dups))
    # unknown keys must not be written
    for key in data:
        if key not in source.entries:
            errors.append("unknown key (not in values/%s): %s" % (file_name, key))
    # which keys are already present (skip them, do not overwrite)
    present = []
    to_add = []
    if target is not None:
        present = [k for k in data if k in target.entries]
    for key in data:
        if key in source.entries and key not in present:
            to_add.append(key)

    # placeholders: compare each value against the English text for the same key
    # (already-present keys are re-validated too, so a broken placeholder never
    # reaches the file even if the translation exists)
    for key, text in data.items():
        if key not in source.entries:
            continue
        src = source.entries[key]
        if isinstance(text, dict):
            if src["kind"] != PLURAL_TAG:
                errors.append("PLURAL_JSON %s: source is a string" % key)
                continue
            for q, t in text.items():
                if q not in src["items"]:
                    errors.append("PLURAL_JSON %s: unknown quantity %r" % (key, q))
                    continue
                if placeholder_signature(src["items"][q]) != placeholder_signature(t):
                    errors.append("PLACEHOLDER %s [%s]: English %s vs %s: %r"
                                  % (key, q, placeholder_signature(src["items"][q]),
                                     placeholder_signature(t), t))
            continue
        want = src["items"].get("other") if src["kind"] == PLURAL_TAG else src["items"][None]
        # validate everything that is being written or replaced; only skip keys
        # whose stored translation is byte-identical to the supplied text
        stored = None
        if key in present and target is not None and key in target.entries:
            stored = (target.entries[key]["items"].get("other")
                      if target.entries[key]["kind"] == PLURAL_TAG
                      else target.entries[key]["items"][None])
        if stored == text and placeholder_signature(want) == placeholder_signature(text):
            continue
        if placeholder_signature(want) != placeholder_signature(text):
            errors.append("PLACEHOLDER %s: English %s vs %s: %r"
                          % (key, placeholder_signature(want),
                             placeholder_signature(text), text))

    if errors:
        print("IMPORT FAILED: %d error(s), nothing written to %s" % (len(errors), target_path))
        for e in errors:
            print("  - " + e)
        print("Existing translations kept: %d key(s); new keys: %d"
              % (len(present), len(to_add)))
        return 1
    # everything clean: write
    if target is None:
        os.makedirs(os.path.dirname(target_path), exist_ok=True)
        with open(target_path, "w", encoding="utf-8") as fh:
            fh.write('<?xml version="1.0" encoding="utf-8"?>\n')
            fh.write("<resources>\n")
    if to_add:
        if target is not None:
            # reload target to get its current entries/order
            target = Resource(target_path)
        entries = []
        for key in to_add:
            src = source.entries[key]
            if src["kind"] == PLURAL_TAG:
                # JSON may give one text or a dict per quantity
                val = data[key]
                if isinstance(val, dict):
                    items = {q: val[q] for q in src["items"]}
                else:
                    items = {q: val for q in src["items"]}
                entries.append((key, PLURAL_TAG, items))
            else:
                entries.append((key, "string", {None: data[key]}))
        append_entries(target_path, entries)
    print("IMPORT OK: %d new key(s) written to %s" % (len(to_add), target_path))
    print("  skipped (already present): %d -> %s" % (len(present), ", ".join(present) if present else "none"))
    print("  written: %d -> %s" % (len(to_add), ", ".join(to_add) if to_add else "none"))
    return 0


def cmd_check(args):
    lang = args.lang
    res_dir = RES_DIR
    lang_dir = os.path.join(res_dir, "values-" + lang)
    if not os.path.isdir(lang_dir):
        print("ERROR: no %s directory" % lang_dir)
        return 1
    problems = 0
    file_total = 0
    for fname in sorted(os.listdir(lang_dir)):
        if not fname.endswith(".xml"):
            continue
        file_total += 1
        path = os.path.join(lang_dir, fname)
        try:
            target = Resource(path)
        except SystemExit as exc:
            print("%s: %s" % (fname, exc))
            problems += 1
            continue
        src_path = os.path.join(res_dir, "values", fname)
        if not os.path.exists(src_path):
            print("%s: no English values/%s -> skipped" % (fname, fname))
            continue
        source = Resource(src_path)
        if target.duplicates:
            print("%s: DUPLICATES %s" % (fname, ", ".join(target.duplicates)))
            problems += len(target.duplicates)
        errors, _ = check_file(source, target, lang, fname, [])
        if errors:
            for e in errors:
                print("%s: %s" % (fname, e))
            problems += len(errors)
        else:
            print("%s: OK (%d keys)" % (fname, len(source.entries)))
    print("SUMMARY: %s %d file(s) checked, %d problem(s)"
          % (lang, file_total, problems))
    return 0 if problems == 0 else 1


def main(argv=None):
    parser = argparse.ArgumentParser(description="Android translation pipeline")
    sub = parser.add_subparsers(dest="command", required=True)

    p = sub.add_parser("coverage", help="show missing keys per file")
    p.add_argument("lang")

    p = sub.add_parser("extract", help="export missing keys to JSON")
    p.add_argument("lang")
    p.add_argument("file")
    p.add_argument("count", type=int)

    p = sub.add_parser("import", help="merge a JSON of translations")
    p.add_argument("lang")
    p.add_argument("file")
    p.add_argument("json")

    p = sub.add_parser("check", help="validate a language")
    p.add_argument("lang")

    p = sub.add_parser("translate", help="ask OpenRouter to translate missing keys and import them")
    p.add_argument("lang")
    p.add_argument("file")
    p.add_argument("count", type=int)

    args = parser.parse_args(argv)
    if args.command == "coverage":
        return cmd_coverage(args)
    if args.command == "extract":
        if args.count < 0:
            print("ERROR: count must be >= 0")
            return 1
        return cmd_extract(args)
    if args.command == "import":
        return cmd_import(args)
    if args.command == "check":
        return cmd_check(args)

    if args.command == "translate":
        if args.file == "all":
            return cmd_translate_all(args.lang, args.count)
        return cmd_translate(args.lang, args.file, args.count)
    return 1


if __name__ == "__main__":
    sys.exit(main())
