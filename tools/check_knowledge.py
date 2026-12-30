#!/usr/bin/env python3
"""Checks the agent knowledge base: AGENTS.md, CLAUDE.md, .claude/rules, the `incoming` plugin.

Every agent (claude.ai project threads, Claude Code, Codex) starts from these files, so a structural slip silently
changes what agents know. Checks:
  - CLAUDE.md is exactly `@AGENTS.md` (Claude Code reads AGENTS.md through it; Codex reads AGENTS.md directly).
  - AGENTS.md <= AGENTS_MAX bytes: Codex stops reading project AGENTS.md files at 32 KiB (project_doc_max_bytes;
    its global ~/.codex/AGENTS.md is not counted, measured 20.11), and every line costs every session attention.
  - Every .claude/rules/*.md is <= RULE_MAX bytes and <= RULE_LINES_MAX lines, and the rules whose `paths:` match any
    one tracked file add up to <= LOAD_MAX bytes. Claude Code loads every matching rule whole and warns past ~40k
    characters of instructions (bytes >= characters, so the byte limits are on the safe side); its memory docs
    advise under 200 lines per file (/doctor, 12.12). RULE_OVERSIZE entries are exceptions whose ceiling only falls:
    rewrite instead of appending, split by paths, drop the entry.
  - Every .claude/rules/*.md has strict frontmatter with a `paths:` list (Claude Code treats a rule with broken
    frontmatter as unscoped: it would load into every session) whose globs each match a tracked file (a rename leaves
    no dead rule), and appears in AGENTS.md's rule list; every rule AGENTS.md lists exists; no nested rule folders
    (Claude Code reads .claude/rules recursively, the list and the hooks do not).
  - The marketplace lists the `incoming` plugin at its folder; the plugin's hooks.json registers knowledge.py for
    SessionStart, InstructionsLoaded and PostToolUse; every hook script named exists.
  - Rules that must always hold keep their anchor text in their home (ANCHORS), checked where .claude/skills
    exists: a rewrite that drops the rule fails here instead of silently.
  - A session sees every tool there is: each file and folder of tools/ (tests aside) is named in AGENTS.md, a rule or a
    skill, each skill in AGENTS.md, and every `tools/…` path these texts name exists.
  - A `Class.member` of ours that a rule, a skill or AGENTS.md names exists, so a rename does not leave a rule that misleads.
  - Public repository: no IPv4 addresses (except loopback/any/multicast), private mounts, personal e-mail addresses
    or claude.ai links in AGENTS.md, rules or any plugin file.
Run: python3 tools/check_knowledge.py [repo root]; exit 1 with the list of problems.
"""

from __future__ import annotations

import json
import re
import subprocess
import sys
from pathlib import Path

AGENTS_MAX = 28 * 1024
RULE_MAX = 20 * 1024
RULE_LINES_MAX = 200
LOAD_MAX = 40 * 1024  # all rules that load for one tracked file together
RULE_OVERSIZE: dict[str, int] = {}  # bytes; lower it when the rule shrinks, drop it once under RULE_MAX
RULE_SLACK = 1024  # an oversized rule may sit this far under its ceiling; further shrinking must lower the ceiling
HOOK_EVENTS = {"SessionStart", "InstructionsLoaded", "PostToolUse"}
HOOK_COMMAND = 'python3 "${CLAUDE_PLUGIN_ROOT}/hooks/knowledge.py"'
POST_TOOLS = {"Read", "Edit", "Write", "MultiEdit", "NotebookEdit", "Bash"}
PLUGIN = Path(".claude/plugins/incoming")  # hooks only: an account plugin loads in every project
SKILLS = Path(".claude/skills")  # project skills: threads and sessions load them only for this repository
# home file -> (anchor regex, the rule it guards)
ANCHORS = {
    Path("docs/dev-pipeline.md"): [
        (r"--quickPlaySingleplayer", "the dev client opens the saved test world directly (vanilla quick play)"),
        (r"AllowEnhancedClassRedefinition", "code goes into the running client by hot swap on JetBrains Runtime"),
    ],
}
PRIVATE = [
    (re.compile(r"\b(?!127\.0\.0\.1\b|0\.0\.0\.0\b|224\.)(?:\d{1,3}\.){3}\d{1,3}\b"), "IPv4 address"),
    (re.compile(r"/mnt/project-files"), "private claude.ai project files path"),
    (re.compile(r"claude\.ai/(?:chat|project|artifact)"), "claude.ai link"),
    (re.compile(r"(?<![\w.+-])[\w.+-]+@(?!(?:example\.(?:com|org)|anthropic\.com|users\.noreply\.github\.com)\b)[\w-]+\.[\w.-]+"),
     "e-mail address"),
]


def tracked(root: Path) -> list[str]:
    out = subprocess.run(["git", "-C", str(root), "ls-files", "-z"], capture_output=True, text=True, check=True).stdout
    return [f for f in out.split("\0") if f]


def glob_regex(glob: str) -> re.Pattern:
    sys.path.insert(0, str(Path(__file__).resolve().parent.parent / PLUGIN / "hooks"))
    import knowledge  # the hook's own matcher: the gate checks exactly what the hook uses

    return knowledge.glob_regex(glob)


def rule_paths(text: str) -> list[str] | None:
    sys.path.insert(0, str(Path(__file__).resolve().parent.parent / PLUGIN / "hooks"))
    import knowledge

    if not text.startswith("---\n"):
        return None
    return knowledge.rule_paths(text)


def braces(path: str) -> list[str]:
    m = re.search(r"\{([^{}]*)\}", path)
    return [q for part in m[1].split(",") for q in braces(path[:m.start()] + part + path[m.end():])] if m else [path]


def check_tools(root: Path, files: list[str]) -> list[str]:
    """The workshop is visible: no tool without a word about it, no word about a tool that is gone."""
    problems: list[str] = []
    texts = {f: re.sub(r"\A---\n.*?\n---\n", "", f.read_text(encoding="utf-8"), flags=re.S) for f in  # paths: are not words
             [root / "AGENTS.md", *sorted((root / ".claude/rules").glob("*.md")), *sorted((root / SKILLS).rglob("*.md"))]}
    everything = "\n".join(texts.values())
    tops = {f.split("/")[1]: f.count("/") > 1 for f in files if f.startswith("tools/")}
    for name, folder in sorted(tops.items()):
        word = re.escape(name) + ("/" if folder else r"(?!\w)")
        if not name.startswith("test_") and not re.search(rf"(?<![\w-]){word}", everything):
            problems.append(f"tools/{name}: no instruction names it: a line in .claude/rules/tools.md (a row of AGENTS.md's "
                            "table for a new kind of job), or remove it")
    for skill in sorted(p.parent.name for p in (root / SKILLS).glob("*/SKILL.md")):
        if f"`{skill}`" not in texts[root / "AGENTS.md"]:
            problems.append(f"{SKILLS}/{skill}: AGENTS.md does not name it in its table of tools")
    for f, text in texts.items():
        for named in sorted(set(re.findall(r"(?<![\w./-])tools/(?!\.)[\w./*{},-]*[\w*}]", text))):
            for path in braces(re.sub(r"(?<!/)\*\*$", "", named)):  # **bold** ends in stars of its own
                if not any(root.glob(path)):
                    problems.append(f"{f.relative_to(root)}: names `{path}`, which does not exist")
    catalogue = root / ".claude/rules/tools.md"  # names the scripts without their folder
    known = {f.rsplit("/", 1)[-1] for f in files}
    for named in sorted(set(re.findall(r"`([\w./-]+\.(?:py|sh))\b", texts.get(catalogue, "")))):
        if named.rsplit("/", 1)[-1] not in known:
            problems.append(f"{catalogue.relative_to(root)}: names `{named}`, which does not exist")
    return problems


def check_members(root: Path, files: list[str]) -> list[str]:
    """`Class.member` of ours in the rules, skills and AGENTS.md exists: in a file that declares the class or one it extends."""
    source: dict[str, str] = {}  # class, nested ones too -> the text of the files that declare it
    above: dict[str, set[str]] = {}
    top = set()
    for f in files:
        if f.endswith(".java") and (root / f).is_file():
            top.add(Path(f).stem)
            text = (root / f).read_text(encoding="utf-8")
            for name, parents in re.findall(r"\b(?:class|record|enum|interface)\s+(\w+)[^{;]*?((?:extends|implements)\s[^{;]*)?\{", re.sub(r"/\*[\s\S]*?\*/|//.*", "", text)):
                source[name] = source.get(name, "") + text
                above.setdefault(name, set()).update(re.findall(r"\b[A-Z]\w+", parents))

    def has(name: str, member: str, seen: frozenset = frozenset()) -> bool:
        if name not in source:  # a class of the game or of Java: what it has is not known here
            return bool(seen)
        return bool(re.search(rf"\b{member}\b", source[name])) or any(has(p, member, seen | {name}) for p in above[name] - seen - {name})

    problems = []
    for f in [root / "AGENTS.md", *sorted((root / ".claude/rules").glob("*.md")), *sorted((root / SKILLS).rglob("*.md"))]:
        for quoted in re.findall(r"`([^`\n]+)`", f.read_text(encoding="utf-8")):
            for name, member in re.findall(r"(?<![\w.])([A-Z]\w+)\.(\w+)(?!\w|\*)", quoted):
                if name in top and member not in ("java", "class", "md") and not has(name, member):
                    problems.append(f"{f.relative_to(root)}: names `{name}.{member}`, which {name} does not have")
    return problems


def check(root: Path) -> list[str]:
    problems: list[str] = []
    claude = root / "CLAUDE.md"
    if not claude.is_file() or claude.read_text(encoding="utf-8").strip() != "@AGENTS.md":
        problems.append("CLAUDE.md must contain exactly `@AGENTS.md`")
    agents_path = root / "AGENTS.md"
    agents = agents_path.read_text(encoding="utf-8")
    size = len(agents.encode("utf-8"))
    if size > AGENTS_MAX:
        problems.append(f"AGENTS.md is {size} B > {AGENTS_MAX} B: move area detail into .claude/rules or a skill")

    files = tracked(root)
    listed = set(re.findall(r"`([\w-]+\.md)`", agents.split("## `.claude/rules/` files", 1)[-1]))
    rules = sorted((root / ".claude/rules").glob("*.md"))
    for f in sorted((root / ".claude/rules").rglob("*")):
        if f.parent != root / ".claude/rules" and f.is_file():
            problems.append(f"{f.relative_to(root)}: nested rule files are not supported; keep rules flat")
    for f in rules:
        text = f.read_text(encoding="utf-8")
        size = len(f.read_bytes())  # raw bytes, as read into a session
        ceiling = RULE_OVERSIZE.get(f.name, RULE_MAX)
        if size > ceiling:
            problems.append(f"{f.name} is {size} B > {ceiling} B: rewrite old text instead of appending, or split the "
                            "rule by paths")
        elif f.name in RULE_OVERSIZE and size <= RULE_MAX:
            problems.append(f"{f.name} is under {RULE_MAX} B now: drop it from RULE_OVERSIZE")
        elif f.name in RULE_OVERSIZE and size < ceiling - RULE_SLACK:
            problems.append(f"{f.name} shrank to {size} B: lower its RULE_OVERSIZE ceiling to that size, so it cannot "
                            "grow back")
        lines = len(text.splitlines())
        if lines > RULE_LINES_MAX:
            problems.append(f"{f.name} has {lines} lines > {RULE_LINES_MAX}: condense it or split it by paths")
        globs = rule_paths(text)
        if not globs:
            problems.append(f"{f.name}: no strict `paths:` frontmatter (only `paths:` with `  - \"glob\"` items and an "
                            "optional `description:`); an unscoped rule loads into every session and every project "
                            "thread: put session-wide rules in AGENTS.md")
        for g in globs or []:
            rx = glob_regex(g)
            if not any(rx.match(t) for t in files):
                problems.append(f"{f.name}: paths glob `{g}` matches no tracked file")
        if f.name not in listed:
            problems.append(f"{f.name}: missing from AGENTS.md's `.claude/rules/` files list")
    matchers = []
    for f in rules:
        globs = rule_paths(f.read_text(encoding="utf-8")) or []
        matchers.append((f.name, len(f.read_bytes()), [glob_regex(g) for g in globs]))
    heavy: dict[tuple[str, ...], tuple[int, list[str]]] = {}  # rule set -> (bytes, files it loads for)
    for t in files:
        hit = [(n, s) for n, s, rxs in matchers if any(rx.match(t) for rx in rxs)]
        total = sum(s for _, s in hit)
        if total > LOAD_MAX:
            heavy.setdefault(tuple(n for n, _ in hit), (total, []))[1].append(t)
    for names, (total, paths) in sorted(heavy.items(), key=lambda kv: -kv[1][0]):
        more = f" and {len(paths) - 1} more files" if len(paths) > 1 else ""
        problems.append(f"{paths[0]}{more} load {total} B of rules > {LOAD_MAX} B ({', '.join(names)}): condense them "
                        "or narrow their paths")
    for name in sorted(listed - {f.name for f in rules}):
        problems.append(f"AGENTS.md lists `{name}` but .claude/rules/{name} does not exist")

    problems += check_tools(root, files)
    problems += check_members(root, files)

    plugin = root / PLUGIN
    for j in [plugin / ".claude-plugin/plugin.json", plugin / "hooks/hooks.json", root / ".claude-plugin/marketplace.json"]:
        try:
            data = json.loads(j.read_text(encoding="utf-8"))
        except (OSError, ValueError) as e:
            problems.append(f"{j.relative_to(root)}: {e}")
            continue
        if j.name == "marketplace.json":
            listed = {(p.get("name"), (root / p.get("source", "")).resolve()) for p in data.get("plugins", [])}
            if ("incoming", plugin.resolve()) not in listed:
                problems.append(f"marketplace.json does not list plugin `incoming` at ./{PLUGIN}")
        if j.name == "hooks.json":
            registered = set()
            for event, groups in data.get("hooks", {}).items():
                for g in groups:
                    if event == "PostToolUse" and any(h.get("command") == HOOK_COMMAND for h in g.get("hooks", [])):
                        missing = POST_TOOLS - set(g.get("matcher", "").split("|"))
                        if missing:
                            problems.append(f"hooks.json PostToolUse matcher lacks {', '.join(sorted(missing))}")
                    for h in g.get("hooks", []):
                        for script in re.findall(r"\$\{CLAUDE_PLUGIN_ROOT\}/([\w./-]+)", h.get("command", "")):
                            if not (plugin / script).is_file():
                                problems.append(f"hooks.json {event}: {script} does not exist in the plugin")
                            elif script == "hooks/knowledge.py" and h.get("command") == HOOK_COMMAND:
                                registered.add(event)
            for event in sorted(HOOK_EVENTS - registered):
                problems.append(f"hooks.json: {event} does not run hooks/knowledge.py")

    if (root / PLUGIN / "skills").exists():
        problems.append(f"{PLUGIN}/skills: skills live in {SKILLS} (the plugin loads in every project of the account)")
    if (root / SKILLS).is_dir():
        for home, anchors in ANCHORS.items():
            text = (root / home).read_text(encoding="utf-8") if (root / home).is_file() else ""
            for rx, rule in anchors:
                if not re.search(rx, text):
                    problems.append(f"{home}: lost the rule \"{rule}\" (anchor `{rx}`): restore it or move the anchor "
                                    "with the rule")

    public = [agents_path, *rules, *[p for d in (plugin, root / SKILLS) for p in d.rglob("*")
                                     if p.is_file() and "__pycache__" not in p.parts]]
    for f in public:
        try:
            text = f.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            continue  # binary
        for n, line in enumerate(text.splitlines(), 1):
            for rx, what in PRIVATE:
                if rx.search(line):
                    problems.append(f"{f.relative_to(root)}:{n}: {what} in a public file")
    return problems


def main() -> int:
    root = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
    problems = check(root)
    print("\n".join(problems) or "knowledge base OK")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
