"""Validate skill fixtures; optionally measure OpenCode's actual skill selection."""
import argparse
import json
import subprocess
import sys
import tempfile
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--live', action='store_true', help='Send tasks and project instructions to the model provider')
    args = parser.parse_args()
    cases = json.loads((ROOT / 'tools/skill-routing-cases.json').read_text(encoding='utf-8-sig'))
    for case in cases:
        if not case.get('task') or not case.get('expectedAny'):
            raise ValueError('Ungültiger Testfall')
        for skill in case['expectedAny']:
            if not (ROOT / '.opencode/skills' / skill / 'SKILL.md').is_file():
                raise ValueError(f'Skill fehlt: {skill}')
    print(f'Skill-Testfälle gültig: {len(cases)}', flush=True)
    if not args.live:
        return 0
    cli = ROOT / 'tools/agent-tools/node_modules/@opencode/cli/bin/opencode.exe'
    if not cli.is_file():
        raise FileNotFoundError('Projektlokales OpenCode fehlt')
    results = []
    for case in cases:
        prompt = (case['task'] + ' Bearbeite nur die Auswahl des Vorgehens. '
                  'Lade bei Bedarf passende vorhandene Anleitungen über das Skill-Werkzeug. '
                  'Ändere keine Dateien. Fasse die Auswahl kurz zusammen.')
        print(f"Starte Fall {len(results) + 1}/{len(cases)}", flush=True)
        # Native executable and file handles avoid a Windows batch wrapper
        # retaining output pipes after a timeout.
        with tempfile.TemporaryFile() as log:
            try:
                proc = subprocess.run([str(cli), '--standalone', 'run', '--archived', '--agent',
                                       'skill-probe', '--format', 'json', prompt], cwd=ROOT,
                                      stdin=subprocess.DEVNULL, stdout=log,
                                      stderr=subprocess.STDOUT, timeout=120)
                code = proc.returncode
            except subprocess.TimeoutExpired:
                code = -1
            log.seek(0)
            output = log.read().decode('utf-8', errors='replace')
        selected = []
        for line in output.splitlines():
            try:
                event = json.loads(line)
            except json.JSONDecodeError:
                continue
            part = event.get('part', {})
            state = part.get('state', {})
            if (event.get('type') == 'tool_use' and part.get('tool') == 'skill'
                    and state.get('status') == 'completed'):
                skill = state.get('input', {}).get('id')
                if skill and skill not in selected:
                    selected.append(skill)
        matched = code == 0 and bool(set(selected) & set(case['expectedAny']))
        results.append(dict(task=case['task'], expected=case['expectedAny'], selected=selected,
                            matched=matched, exitCode=code))
        print(f"Fall {len(results)}/{len(cases)}: Treffer={matched}; Skills={', '.join(selected)}", flush=True)
        if len(results) >= 2 and all(r['exitCode'] != 0 for r in results[-2:]):
            print('Zwei Aufrufe fehlgeschlagen; weitere Aufrufe ausgelassen.', flush=True)
            break
    out = ROOT / 'tools/agent-tools/artifacts' / f'skill-routing-{datetime.now():%Y%m%d-%H%M%S}.json'
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding='utf-8')
    print(f'Ergebnis: {out}')
    return 0 if len(results) == len(cases) and all(r['matched'] for r in results) else 1


if __name__ == '__main__':
    sys.exit(main())
