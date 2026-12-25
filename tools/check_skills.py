"""Validiert alle Projekt-Skills: Frontmatter, Name, Beschreibung, Duplikate.

Teil des Quality-Gates (quick). Nur lesend; Exit 1 bei Problemen.
"""
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SKILLS = ROOT / ".opencode" / "skills"


def frontmatter(text):
    lines = text.splitlines()
    if not lines or lines[0].strip() != "---":
        return {}
    out = {}
    for line in lines[1:]:
        if line.strip() == "---":
            break
        if ":" in line and not line.startswith((" ", "\t")):
            key, _, value = line.partition(":")
            out[key.strip()] = value.strip().strip("\"'")
    return out


def main():
    problems, names = [], {}
    skill_files = sorted(SKILLS.glob("*/SKILL.md")) if SKILLS.is_dir() else []
    if not skill_files:
        problems.append(f"Keine Skills gefunden unter {SKILLS}")
    for path in skill_files:
        meta = frontmatter(path.read_text(encoding="utf-8-sig", errors="replace"))
        rel = path.relative_to(ROOT)
        if not meta.get("name"):
            problems.append(f"{rel}: name fehlt")
        if not meta.get("description"):
            problems.append(f"{rel}: description fehlt")
        elif len(meta["description"]) < 50:
            problems.append(f"{rel}: description zu kurz ({len(meta['description'])} Zeichen, min. 50)")
        name = meta.get("name", "")
        if name in names:
            problems.append(f"{rel}: doppelter Skill-Name {name!r} (auch in {names[name]})")
        elif name:
            names[name] = rel
    for problem in problems:
        print(problem, flush=True)
    print(f"Skills: {len(skill_files)} geprueft, {len(problems)} Probleme", flush=True)
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
