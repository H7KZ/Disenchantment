"""Find public and protected declarations in core/src/main without Javadoc (docs/engineering/CONVENTIONS.md, section 2).

Usage: python .github/scripts/check-javadoc.py [--list] [--strict] [path ...]
Default output is the count per package; --list prints `path:line kind name`. Paths narrow the scan to files or
folders below them. --strict exits 1 on findings. A declaration is skipped when it is annotated @Override, when
an enclosing type is not public or protected, or when `conventions: allow` appears in a comment on its first line or
the line above. Enum constants are not checked. Standard library only.
"""
import os
import re
import subprocess
import sys

ROOT = "core/src/main/java/"
EXEMPT = re.compile(r"(utils/BStatsMetrics\.java$|/org/geysermc/)")
ALLOW = "conventions: allow"

TOKEN = re.compile(r'"""(?:\\.|[^\\])*?"""|"(?:\\.|[^"\\\n])*"|' + r"'(?:\\.|[^'\\\n])+'" + r"|//[^\n]*|/\*.*?\*/", re.S)
ANNOTATION = re.compile(r"@(?!interface\b)[\w.]+(\s*\((?:[^()]|\([^()]*\))*\))?")
TYPE_DECL = re.compile(r"(?<![\w.])(class|interface|enum|record|@interface)\s+(\w+)")
MODIFIERS = {"public", "protected", "private", "static", "final", "abstract", "default", "synchronized", "native",
             "transient", "volatile", "strictfp", "sealed", "non-sealed"}


def mask(text):
    """Return text with comments and literals blanked (newlines kept) and the end offsets of Javadoc comments."""
    out, javadoc_ends, last = [], [], 0
    for m in TOKEN.finditer(text):
        out.append(text[last:m.start()])
        tok = m.group(0)
        if tok.startswith("/**") and tok != "/**/":
            javadoc_ends.append(m.end())
        keep = tok[0] if tok[0] in "\"'" else ""
        out.append(keep + re.sub(r"[^\n]", " ", tok[len(keep):len(tok) - len(keep)]) + (keep and tok[-1]))
        last = m.end()
    out.append(text[last:])
    return "".join(out), javadoc_ends


def has_javadoc(text, javadoc_ends, start):
    """True when the code before start, ignoring whitespace and line comments, ends with a Javadoc comment."""
    before = text[:start]
    stripped = re.sub(r"(//[^\n]*|\s)+$", "", before)
    return len(stripped) in javadoc_ends


def split_top(header, ch):
    """Offset of the first ch in header outside (), <> and [], or -1."""
    depth = 0
    for i, c in enumerate(header):
        if c == ch and depth == 0:
            return i
        if c in "(<[":
            depth += 1
        elif c in ")>]":
            depth -= 1
    return -1


def classify(header):
    """Return (kind, name, modifiers, is_override) for a member header, or None for a block or statement."""
    is_override = bool(re.search(r"@Override\b", header))
    bare = ANNOTATION.sub(" ", header).strip()
    if not bare or bare == "static":
        return None
    t = TYPE_DECL.search(bare)
    words = re.findall(r"[\w-]+", bare.split("(")[0])
    mods = {w for w in words if w in MODIFIERS}
    if t:
        return "type:" + t.group(1).lstrip("@"), t.group(2), mods, is_override, t.group(1)
    paren, eq = split_top(bare, "("), split_top(bare, "=")
    if paren != -1 and (eq == -1 or paren < eq):
        name = re.findall(r"(\w+)\s*$", bare[:paren])
        return "method", name[0] if name else "?", mods, is_override, None
    head = bare[:eq] if eq != -1 else bare
    names = re.findall(r"(\w+)\s*(?:\[\s*\])*\s*(?:,|$)", head.strip())
    if not names or len(head.split()) < 2:
        return None
    return "field", names[0], mods, is_override, None


def scan(path):
    """Yield (line, kind, name) for undocumented exposed declarations in one Java file."""
    text = open(path, encoding="utf-8").read()
    masked, javadoc_ends = mask(text)
    lines = text.split("\n")
    # Stack entries: ["block"] or ["type", exposed, type keyword, still in the enum constant list].
    stack = [["type", True, "class", False]]
    header_start, i, n = 0, 0, len(masked)

    def skip_braces(j):
        depth = 0
        while j < n:
            depth += {"{": 1, "}": -1}.get(masked[j], 0)
            j += 1
            if depth == 0:
                return j
        return j

    parens = 0
    while i < n:
        c = masked[i]
        top = stack[-1]
        if top[0] == "type" and not top[3] and c in "()":
            parens += 1 if c == "(" else -1
        if c not in "{};" or (parens > 0 and top[0] == "type" and not top[3]):
            # Braces and semicolons inside annotation arguments or initializer calls do not end a header.
            i += 1
            continue
        if top[0] == "block" or (top[0] == "type" and top[3]):
            if c == "{":
                stack.append(["block"])
            elif c == "}":
                stack.pop()
            elif top[0] == "type":
                top[3] = False
            header_start = i = i + 1
            continue
        if c == "}":
            stack.pop()
            header_start = i = i + 1
            continue
        raw = masked[header_start:i]
        start = header_start + len(raw) - len(raw.lstrip())
        info = classify(raw.strip())
        if info:
            kind, name, mods, is_override, type_kw = info
            if kind == "field" and c == "{" and split_top(raw, "=") == -1:
                kind = "method"
            if "private" in mods:
                visible = False
            elif mods & {"public", "protected"}:
                visible = True
            else:
                visible = top[2] in ("interface", "@interface")
            exposed = top[1] and visible
            if exposed and not is_override and not has_javadoc(text, javadoc_ends, start):
                first = text.count("\n", 0, start) + 1
                name_at = re.compile(r"\b" + re.escape(name) + r"\b").search(masked, start, i)
                line = text.count("\n", 0, name_at.start()) + 1 if name_at else first
                if not any(ALLOW in w for w in lines[max(first - 2, 0):line]):
                    yield line, kind, name
            if kind == "field" and c == "{":
                # Braces inside a field initializer: skip to the declaration's ';'.
                j = i
                while j < n and masked[j] != ";":
                    j = skip_braces(j) if masked[j] == "{" else j + 1
                header_start = i = j + 1
                continue
            if c == "{":
                stack.append(["type", exposed, type_kw, type_kw == "enum"] if type_kw else ["block"])
        elif c == "{":
            stack.append(["block"])
        header_start = i = i + 1


def main():
    args = sys.argv[1:]
    list_mode, strict = "--list" in args, "--strict" in args
    scopes = [a.replace("\\", "/").rstrip("/") for a in args if not a.startswith("--")]
    files = subprocess.run(["git", "ls-files", ROOT], capture_output=True, text=True, encoding="utf-8",
                           check=True).stdout.splitlines()
    findings = []
    for path in files:
        if not path.endswith(".java") or EXEMPT.search(path) or not os.path.exists(path):
            continue
        if scopes and not any(path == s or path.startswith(s + "/") for s in scopes):
            continue
        for line, kind, name in scan(path):
            findings.append((path, line, kind, name))
    if list_mode:
        for path, line, kind, name in findings:
            print(f"{path}:{line} {kind} {name}")
    else:
        counts = {}
        for path, *_ in findings:
            pkg = os.path.dirname(path)[len(ROOT):].replace("/", ".")
            counts[pkg] = counts.get(pkg, 0) + 1
        for pkg, count in sorted(counts.items(), key=lambda kv: -kv[1]):
            print(f"{count:5d}  {pkg}")
    print(f"{len(findings)} undocumented public or protected declaration(s). See docs/engineering/CONVENTIONS.md.")
    return 1 if strict and findings else 0


if __name__ == "__main__":
    sys.exit(main())
