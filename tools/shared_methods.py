"""Port complete methods without replacing the Minecraft hooks around them."""
import re
from collections import defaultdict


# Only declarations on the outer class are accepted. Ignore braces in literals and comments.
TOKEN = re.compile(r'//[^\n]*|/\*.*?\*/|"""(?:\\.|(?!""").)*"""|"(?:\\.|[^"\\])*"|'
                   r"'(?:\\.|[^'\\])*'|[{}]", re.S)
DECLARATION = re.compile(
    r"^\t(?:[\w@.$<>\[\],?]+[ \t]+)+(?P<name>[\w$]+)\s*\([^;{}]*\)"
    r"(?:\s+throws\s+[\w.$, ]+)?\s*\{", re.M)


def methods(text):
    """Index unambiguous top-level methods by name. Preserve leading annotations on each port."""
    starts = {m.end() - 1: m for m in DECLARATION.finditer(text)}
    stack = []
    matches = defaultdict(list)
    for token in TOKEN.finditer(text):
        if token[0] == "{":
            stack.append(token.start())
        elif token[0] == "}":
            if not stack:
                raise ValueError("Unbalanced Java closing brace")
            opening = stack.pop()
            if len(stack) == 1 and opening in starts and "record " not in starts[opening][0]:
                declaration = starts[opening]
                matches[declaration["name"]].append((declaration.start(), token.end()))
    if stack:
        raise ValueError("Unbalanced Java opening brace")
    return {name: spans[0] for name, spans in matches.items() if len(spans) == 1}


def merge_methods(path, names, current, incoming, previous, *, report=True):
    target = current.decode("utf-8")
    source = incoming.decode("utf-8")
    base = previous.decode("utf-8") if previous is not None else None
    local, origin = methods(target), methods(source)
    before = methods(base) if base is not None else {}
    edits = []
    for name in names:
        label = f"{path}#{name}"
        if name not in local or name not in origin:
            raise ValueError(f"Missing or overloaded shared method: {label}")
        start, end = local[name]
        existing = target[start:end]
        replacement = source[slice(*origin[name])]
        if existing == replacement:
            continue
        if base is not None and (name not in before or existing != base[slice(*before[name])]):
            raise ValueError(f"Shared method diverged: {label}")
        if report:
            print(f"  {label}")
        edits.append((start, end, replacement))
    for start, end, replacement in sorted(edits, reverse=True):
        target = target[:start] + replacement + target[end:]
    return target.encode("utf-8")
