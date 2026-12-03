"""Check comments and developer docs against docs/engineering/CONVENTIONS.md.

Usage: python .github/scripts/check-conventions.py [--warn]
Exits 1 on findings unless --warn is given. Standard library only.
"""
import re
import subprocess
import sys

EXEMPT = re.compile(
    r"^(store/|docs/user/|README\.md$|LICENSE$|core/src/main/resources/|\.github/ISSUE_TEMPLATE/"
    r"|v1_\w+/src/main/java/nbt/NBTEditor_\w+\.java$"
    r"|core/src/main/java/com/jankominek/disenchantment/utils/BStatsMetrics\.java$"
    r"|core/src/(main|test)/java/org/geysermc/)"
)
CODE_EXT = (".java", ".xml", ".yml", ".yaml", ".py", ".sh", ".properties", ".toml")
DOC_EXT = (".md",)

CHARS = re.compile("[\u2026\u2014\u2013\u2018\u2019\u201c\u201d\u2190-\u21ff\u00d7"
                   "\u00a0\u2002\u2003\u2009\u200b\u202f\ufeff]")
REFS = re.compile(r"\b(issue #\d+|PR #\d+|\(#\d+\)|ADR-\d+|T-M\d+-\d+|ticket \d+|plan [A-Z]?\d+\b"
                  r"|commit [0-9a-f]{7,40}\b)", re.I)
TODO = re.compile(r"\b(TODO|FIXME)\b")
SEPARATOR = re.compile(r"^\s*(//|#|\*|<!--)\s*[-=*#_~]{5,}")

JAVA_TOKEN = re.compile(r'""".*?"""|"(?:\\.|[^"\\\n])*"|' + r"'(?:\\.|[^'\\\n])+'" + r"|//[^\n]*|/\*.*?\*/", re.S)
XML_COMMENT = re.compile(r"<!--.*?-->", re.S)


def comment_spans(path, text):
    """Yield (offset, comment text) for the comments of a source file."""
    if path.endswith(".java"):
        for m in JAVA_TOKEN.finditer(text):
            if m.group(0).startswith(("//", "/*")):
                yield m.start(), m.group(0)
    elif path.endswith(".xml"):
        for m in XML_COMMENT.finditer(text):
            yield m.start(), m.group(0)
    else:
        offset = 0
        for line in text.split("\n"):
            m = re.search(r"(^|\s)#", line)
            if m:
                yield offset + m.start(), line[m.start():]
            offset += len(line) + 1


def doc_spans(text):
    """Yield (offset, text) for Markdown outside fenced code blocks."""
    offset, fenced = 0, False
    for line in text.split("\n"):
        if line.lstrip().startswith("```"):
            fenced = not fenced
        elif not fenced:
            yield offset, line
        offset += len(line) + 1


def main():
    warn = "--warn" in sys.argv[1:]
    files = subprocess.run(["git", "ls-files"], capture_output=True, text=True, encoding="utf-8",
                           check=True).stdout.splitlines()
    findings = []
    for path in files:
        if EXEMPT.search(path) or not path.endswith(CODE_EXT + DOC_EXT):
            continue
        try:
            text = open(path, encoding="utf-8").read()
        except (OSError, UnicodeDecodeError):
            continue
        is_doc = path.endswith(DOC_EXT)
        spans = doc_spans(text) if is_doc else comment_spans(path, text)
        for start, chunk in spans:
            for rule, pattern in (("typography", CHARS), ("reference", REFS), ("todo", TODO)):
                if is_doc and rule != "typography":
                    continue
                for m in pattern.finditer(chunk):
                    if rule == "todo" and "https://" in chunk:
                        continue
                    line = text.count("\n", 0, start + m.start()) + 1
                    findings.append(f"{path}:{line}: {rule}: {m.group(0)!a}")
            if not is_doc:
                for i, sub in enumerate(chunk.split("\n")):
                    if SEPARATOR.match(sub):
                        line = text.count("\n", 0, start) + 1 + i
                        findings.append(f"{path}:{line}: separator")
    for f in findings:
        print(f)
    print(f"{len(findings)} convention finding(s). See docs/engineering/CONVENTIONS.md.")
    return 0 if warn or not findings else 1


if __name__ == "__main__":
    sys.exit(main())
