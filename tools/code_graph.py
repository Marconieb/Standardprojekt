"""Leichter Code-Graph fuer PlaylistSync (Kotlin) + tools/ (Python).

Wird durch .opencode/plugins/code-graph-autorebuild.js nach jeder
.kt/.py-Aenderung automatisch neu gebaut.

Ein Durchlauf, nur Stdlib: parst Deklarationen, Imports und Symbol-Referenzen
Call-Kanten sind heuristisch: Symbole im Block einer Deklaration gelten als
("wahrscheinlich") aufgerufen. Die Dateien schreibt das Skript nach
``tools/code-graph.json`` + ``docs/code-graph.md``. Die Abfrage
antwortet in einem Befehl, wo ein Symbol definiert ist, wer es nutzt, welche
Tests es beruehren und welche Dateien von einer Aenderung betroffen waeren -
das ersetzt mehrere grep-/Lese-Runden.

Verwendung:
  python tools/code_graph.py                 # neu bauen + Kurzstatistik
  python tools/code_graph.py PlaybackController   # Symbol-Auskunft
  python tools/code_graph.py --impact PlaybackController
  python tools/code_graph.py --hot 15
  python tools/code_graph.py --file HomeViewModel
  python tools/code_graph.py --check         # Exit 1, wenn Graph veraltet ist
"""
import argparse
import json
import re
import sys
import time
from collections import defaultdict
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APP_SRC = ROOT / "PlaylistSync" / "app" / "src"
TOOLS = ROOT / "tools"
JSON_OUT = TOOLS / "code-graph.json"
MD_OUT = ROOT / "docs" / "code-graph.md"
TOKEN_RE = re.compile(r"\b[A-Za-z_]\w*\b")
KT_IMPORT_RE = re.compile(r"(?m)^\s*import\s+([\w.]+)")
KT_PACKAGE_RE = re.compile(r"(?m)^\s*package\s+([\w.]+)")
KT_DECL_RE = re.compile(
    r"(?m)^[ \t]*(?:@[\w.]+(?:\([^)]*\))?[ \t]*(?:\n[ \t]*)?)*"
    r"(?:(?:public|private|protected|internal|open|final|abstract|sealed|data|"
    r"inline|inner|external|override|suspend|operator|tailrec|infix|expect|"
    r"actual|lateinit|const|external)[ \t]+)*"
    r"(enum\s+class|sealed\s+class|data\s+class|annotation\s+class|class|"
    r"interface|object|typealias|fun|val|var)\b[ \t]*"
    r"(?:<[^>\n]*>[ \t]*)?(?:(\w+)[ \t]*\.[ \t]*)?([A-Za-z_]\w*)"
)
PY_DECL_RE = re.compile(r"(?m)^[ \t]*(?:async[ \t]+)?(def|class)[ \t]+([A-Za-z_]\w*)")
PY_IMPORT_RE = re.compile(r"(?m)^\s*(?:from\s+([\w.]+)\s+import|import\s+([\w.,\s]+))")
CLASS_KINDS = {"class", "interface", "object", "enum class", "sealed class",
               "data class", "annotation class"}


def source_files():
    files = []
    if APP_SRC.is_dir():
        files += sorted(APP_SRC.rglob("*.kt"))
        files += sorted(APP_SRC.rglob("*.py"))  # z. B. Chaquopy-Bridge
    if TOOLS.is_dir():
        files += sorted(TOOLS.glob("*.py"))
        tests = TOOLS / "tests"
        if tests.is_dir():
            files += sorted(tests.glob("test_*.py"))
    files = [f for f in files if f != Path(__file__).resolve()]
    return files


def strip_noise(text, lang):
    """Kommentare/Strings durch Leerzeichen ersetzen (Zeilen erhalten)."""
    out, i, n = [], 0, len(text)
    slow = lang != "py"
    while i < n:
        c = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if (slow and c == "/" and nxt == "/") or (not slow and c == "#"):
            j = text.find("\n", i)
            j = n if j < 0 else j
            out.append(" " * (j - i)); i = j
        elif slow and c == "/" and nxt == "*":
            depth, j = 1, i + 2
            while j < n and depth:
                if text[j:j + 2] == "/*":
                    depth += 1; j += 2
                elif text[j:j + 2] == "*/":
                    depth -= 1; j += 2
                else:
                    j += 1
            out.append("".join("\n" if ch == "\n" else " " for ch in text[i:j])); i = j
        elif c in "\"'":
            triple = slow and text[i:i + 3] == '\"\"\"'
            if not slow and text[i:i + 3] in ('\"\"\"', "'''"):
                triple = text[i:i + 3]
            else:
                triple = '\"\"\"' if triple else None
            if triple:
                j = text.find(triple, i + 3)
                j = n if j < 0 else j + 3
            else:
                j, prev = i + 1, ""
                while j < n and text[j] != c and text[j] != "\n":
                    if text[j] == "\\" and prev != "\\":
                        j += 1
                    prev = text[j]; j += 1
                j = min(j + 1, n)
            out.append("".join("\n" if ch == "\n" else " " for ch in text[i:j])); i = j
        else:
            out.append(c); i += 1
    return "".join(out)


def source_set(rel):
    parts = set(Path(rel).parts)
    if "androidTest" in parts:
        return "androidTest"
    if "test" in parts:
        return "test"
    if "main" in parts:
        return "main"
    return "tools"


def build(files):
    nodes, symbols = {}, defaultdict(list)
    fqcn_to_file, module_to_file, parsed = {}, {}, []
    for path in files:
        rel = path.relative_to(ROOT).as_posix()
        lang = "kt" if path.suffix == ".kt" else "py"
        text = path.read_text(encoding="utf-8-sig", errors="replace")
        clean = strip_noise(text, lang)
        pkg = ""
        if lang == "kt":
            m = KT_PACKAGE_RE.search(clean)
            pkg = m.group(1) if m else ""
        else:
            module_to_file[path.stem] = rel
        decls = []
        if lang == "kt":
            lines = clean.splitlines()
            for m in KT_DECL_RE.finditer(clean):
                kw, _recv, name = m.group(1), m.group(2), m.group(3)
                line_no = clean.count("\n", 0, m.start()) + 1
                # Nur Top-Level-val/var (Spalte 0): Member-Eigenschaften wuerden
                # den Symbolindex mit Alltagsworten (title, items, ...) fluten.
                if kw in ("val", "var") and lines[line_no - 1][:1] in (" ", "\t"):
                    continue
                head = "\n".join(lines[max(0, line_no - 4):line_no])
                kind = "class" if kw in CLASS_KINDS else kw
                decls.append({"name": name, "kind": kind, "line": line_no,
                              "composable": "@Composable" in head})
                if pkg:
                    fqcn_to_file.setdefault(f"{pkg}.{name}", rel)
        else:
            for m in PY_DECL_RE.finditer(clean):
                line_no = clean.count("\n", 0, m.start()) + 1
                decls.append({"name": m.group(2),
                              "kind": "class" if m.group(1) == "class" else "fun",
                              "line": line_no, "composable": False})
        for d in decls:
            d = dict(d, file=rel)
            if "composable" not in d or not d["composable"]:
                d.pop("composable", None)
            symbols[d["name"]].append(d)
        imports_raw = []
        if lang == "kt":
            imports_raw = KT_IMPORT_RE.findall(clean)
        else:
            for m in PY_IMPORT_RE.finditer(clean):
                imports_raw += [g for g in m.groups() if g]
        parsed.append({"rel": rel, "lang": lang, "pkg": pkg, "clean": clean,
                       "decls": decls, "imports_raw": imports_raw,
                       "lines": text.count("\n") + 1})
    names = set(symbols)
    # Referenzen nur auf distinktive Namen zaehlen (Klassen oder >=6 Zeichen):
    # Kurznamen wie get/parse/run wuerden sonst jede Datei mit jeder verbinden.
    ref_names = {n for n, defs in symbols.items()
                 if len(n) >= 6 or any(d["kind"] == "class" for d in defs)}
    def_files = defaultdict(set)
    for n, defs in symbols.items():
        for d in defs:
            def_files[n].add(d["file"])
    for p in parsed:
        own = {d["name"] for d in p["decls"]}
        refs = sorted({t for t in TOKEN_RE.findall(p["clean"]) if t in ref_names} - own)
        resolved = sorted({fqcn_to_file[i] for i in p["imports_raw"]
                           if i in fqcn_to_file} |
                          {module_to_file[i.split(".")[0]] for i in p["imports_raw"]
                           if i.split(".")[0] in module_to_file})
        p["refs"] = refs
        p["imports"] = [r for r in resolved if r != p["rel"]]
    # Heuristische Call-Kanten: Token im Block einer Deklaration (bis zur
    # naechsten Deklaration) gelten als Aufrufe. Keine Flussanalyse.
    call_edges = defaultdict(set)
    for p in parsed:
        lines = p["clean"].splitlines()
        decls = sorted(p["decls"], key=lambda d: d["line"])
        for i, d in enumerate(decls):
            if d["kind"] != "fun":  # Klassen-Spannen wuerden nur rauschen
                continue
            start = d["line"]  # 0-basiert: Zeile nach der Deklarationszeile
            end = decls[i + 1]["line"] - 1 if i + 1 < len(decls) else len(lines)
            body = "\n".join(lines[start:end])
            callees = {t for t in TOKEN_RE.findall(body) if t in ref_names} - {d["name"]}
            call_edges[d["name"]] |= callees
    call_edges = {k: sorted(v)[:25] for k, v in sorted(call_edges.items()) if v}
    by_name_files = defaultdict(set)
    for p in parsed:
        for r in p["refs"]:
            by_name_files[r].add(p["rel"])
    for p in parsed:
        deps = sorted((set(p["imports"]) |
                       {f for r in p["refs"] for f in def_files.get(r, ())}) - {p["rel"]})
        nodes[p["rel"]] = {
            "lang": p["lang"], "sourceSet": source_set(p["rel"]),
            "package": p["pkg"], "lines": p["lines"],
            "symbols": [d["name"] for d in p["decls"]],
            "imports": p["imports"], "dependsOn": deps,
            "references": p["refs"],
        }
    for rel, node in nodes.items():
        node["referencedBy"] = sorted(r for r, o in nodes.items()
                                      if rel in o["dependsOn"])
    hot = sorted(((len(by_name_files.get(n, ())), n) for n in names), reverse=True)
    graph = {
        "generator": "tools/code_graph.py (Stdlib, ein Durchlauf)",
        "generatedAt": datetime.now(timezone.utc).isoformat(timespec="seconds"),
        "sourceMtimeMax": max((f.stat().st_mtime for f in files), default=0),
        "fileCount": len(files),
        "stats": {"files": len(nodes), "symbols": len(names),
                  "edges": sum(len(n["dependsOn"]) for n in nodes.values()),
                  "callEdges": sum(len(v) for v in call_edges.values())},
        "callEdges": call_edges,
        "hotSymbols": [{"symbol": n, "referencingFiles": c} for c, n in hot[:30] if c],
        "files": nodes,
        "symbols": {k: sorted(v, key=lambda d: (d["file"], d["line"]))
                    for k, v in sorted(symbols.items())},
    }
    return graph


def write_outputs(graph):
    JSON_OUT.write_text(json.dumps(graph, ensure_ascii=False, indent=1) + "\n",
                        encoding="utf-8")
    s, hot = graph["stats"], graph["hotSymbols"]
    entry = [n for n in ("MainActivity", "PlaylistSyncApp", "PlaybackService",
                         "SyncForegroundService") if n in graph["symbols"]]
    test_files = [r for r, n in sorted(graph["files"].items())
                  if n["sourceSet"] in ("test", "androidTest")]
    lines = ["# Code-Graph (generiert - nicht von Hand editieren)", "",
             f"Quelle: `python tools/code_graph.py` · Stand: {graph['generatedAt']}",
             f"{s['files']} Dateien, {s['symbols']} Symbole, {s['edges']} Datei-Kanten.",
             "Abfrage: `python tools/code_graph.py <Symbol>` (Definition, Nutzer, Tests, Impact).", "",
             "## Einstiegspunkte", *[f"- `{e}` ({graph['symbols'][e][0]['file']}:{graph['symbols'][e][0]['line']})" for e in entry], "",
             "## Heißeste Symbole (nach referenzierenden Dateien)", "",
             "| Symbol | Dateien |", "|---|---:|",
             *[f"| `{h['symbol']}` | {h['referencingFiles']} |" for h in hot[:20]], "",
             "## Dateien", "", "| Datei | Set | Symbole | hängt ab von |", "|---|---|---:|---:|"]
    for rel, n in sorted(graph["files"].items()):
        lines.append(f"| `{rel}` | {n['sourceSet']} | {len(n['symbols'])} | {len(n['dependsOn'])} |")
    lines += ["", "## Tests", *[f"- `{t}`" for t in test_files], ""]
    MD_OUT.write_text("\n".join(lines), encoding="utf-8")


def load_or_build():
    if JSON_OUT.is_file():
        try:
            graph = json.loads(JSON_OUT.read_text(encoding="utf-8"))
            files = source_files()
            newest = max((f.stat().st_mtime for f in files), default=0)
            if newest <= graph.get("sourceMtimeMax", 0) and len(files) == graph.get("fileCount"):
                return graph, False
        except (ValueError, OSError):
            pass
    return build(source_files()), True


def resolve(graph, query):
    if query in graph["symbols"]:
        return [query]
    low = query.lower()
    return [n for n in graph["symbols"] if low in n.lower()]


def impact_files(graph, seeds):
    rev = defaultdict(set)
    for rel, n in graph["files"].items():
        for d in n["dependsOn"]:
            rev[d].add(rel)
    seen, stack = set(seeds), list(seeds)
    while stack:
        for nxt in rev.get(stack.pop(), ()):
            if nxt not in seen:
                seen.add(nxt); stack.append(nxt)
    return sorted(seen - set(seeds))


def show_symbol(graph, names):
    files = graph["files"]
    for name in names[:5]:
        print(f"== {name}")
        for d in graph["symbols"][name]:
            tag = " @Composable" if d.get("composable") else ""
            print(f"  Definition: {d['file']}:{d['line']} ({d['kind']}{tag})")
            callees = graph.get("callEdges", {}).get(name)
            if callees:
                print(f"  Ruft vermutlich auf: {', '.join(callees[:15])}")
            users = sorted(r for r, n in files.items() if name in n["references"])
            imports = sorted(r for r, n in files.items()
                             if d["file"] in n["imports"] and r != d["file"])
            tests = [u for u in users if files[u]["sourceSet"] in ("test", "androidTest")]
            print(f"  Referenzen ({len(users)}): " +
                  (", ".join(users[:12]) + (" …" if len(users) > 12 else "") or "-"))
            if imports and set(imports) - set(users):
                print(f"  Importiert von: {', '.join(sorted(set(imports) - set(users))[:12])}")
            if tests:
                print(f"  Tests: {', '.join(tests)}")
            imp = impact_files(graph, [d["file"]])
            print(f"  Impact bei Aenderung ({len(imp)} Dateien): " +
                  (", ".join(imp[:12]) + (" …" if len(imp) > 12 else "") or "-"))


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("query", nargs="?")
    ap.add_argument("--impact", action="store_true")
    ap.add_argument("--hot", type=int, default=0)
    ap.add_argument("--file", help="Symbole einer Datei (Teilstring) listen")
    ap.add_argument("--check", action="store_true", help="nur Frische pruefen")
    args = ap.parse_args()
    t0 = time.perf_counter()
    if args.check:
        graph, rebuilt = load_or_build()
        print("VERALTET - neu bauen." if rebuilt else "Code-Graph aktuell.")
        return 1 if rebuilt else 0
    graph, rebuilt = load_or_build()
    if rebuilt:
        write_outputs(graph)
    ms = (time.perf_counter() - t0) * 1000
    s = graph["stats"]
    if args.file:
        for rel, n in sorted(graph["files"].items()):
            if args.file.lower() in rel.lower():
                print(f"{rel} [{n['sourceSet']}] Zeilen={n['lines']}")
                for name in n["symbols"]:
                    defs = [d for d in graph["symbols"][name] if d["file"] == rel]
                    for d in defs:
                        print(f"  {d['line']}: {d['kind']} {name}")
        return 0
    if args.hot:
        print(f"{s['files']} Dateien, {s['symbols']} Symbole ({ms:.0f} ms)")
        for h in graph["hotSymbols"][:args.hot]:
            print(f"  {h['referencingFiles']:3d}  {h['symbol']}")
        return 0
    if args.query:
        names = resolve(graph, args.query)
        if not names:
            print(f"Kein Symbol fuer {args.query!r} gefunden.")
            return 1
        if args.impact:
            seeds = sorted({d["file"] for n in names for d in graph["symbols"][n]})
            imp = impact_files(graph, seeds)
            print(f"Impact von {', '.join(names)} ({len(imp)} Dateien):")
            [print(f"  {f}") for f in imp]
            return 0
        show_symbol(graph, names)
        return 0
    print(f"Code-Graph neu gebaut: {s['files']} Dateien, {s['symbols']} Symbole, "
          f"{s['edges']} Kanten ({ms:.0f} ms). -> {JSON_OUT.name}, {MD_OUT.name}")


if __name__ == "__main__":
    sys.exit(main())
