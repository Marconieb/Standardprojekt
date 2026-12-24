"""Run local checks. Android mode is the build, unit-test and lint gate."""
import argparse
import re
import subprocess
import sys
from pathlib import Path
from urllib.parse import unquote

ROOT = Path(__file__).resolve().parents[1]


def check_wiki():
    wiki = ROOT / 'docs/wiki'
    pages = list(wiki.rglob('*.md'))
    index = (wiki / 'index.md').read_text(encoding='utf-8-sig')
    problems = []
    for page in pages:
        for link in re.findall(r'\[[^\]]+\]\(([^)]+)\)', page.read_text(encoding='utf-8-sig')):
            link = link.strip()
            if re.match(r'^(https?://|mailto:|#)', link):
                continue
            target = unquote(link.split('#', 1)[0])
            if target and not (page.parent / target).exists():
                problems.append(f'{page.relative_to(ROOT)}: {link}')
    for page in wiki.glob('*.md'):
        if page.name != 'index.md' and f'({page.name})' not in index:
            problems.append(f'Indexeintrag fehlt: {page.name}')
    for problem in problems:
        print(problem, flush=True)
    print(f'Wiki: {len(pages)} Seiten, {len(problems)} Probleme', flush=True)
    return not problems


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--mode', choices=['quick', 'android', 'all'], default='quick')
    args = parser.parse_args()
    ok = check_wiki()
    commands = [([sys.executable, str(ROOT / 'tools/test_skill_routing.py')], ROOT),
                (['git', 'diff', '--check'], ROOT)]
    if args.mode in ('android', 'all'):
        android = ROOT / 'PlaylistSync'
        commands.append(([str(android / 'gradlew.bat'), ':app:assembleDebug',
                          ':app:testDebugUnitTest', ':app:lintDebug', '--offline',
                          '--console=plain'], android))
    for command, cwd in commands:
        print('Prüfung: ' + ' '.join(command), flush=True)
        try:
            code = subprocess.run(command, cwd=cwd, check=False).returncode
        except OSError as exc:
            print(f'Prüfung nicht startbar: {exc}', flush=True)
            code = 1
        print(f'Exit-Code: {code}', flush=True)
        ok = code == 0 and ok
    print('Qualitätsprüfung erfolgreich.' if ok else 'Qualitätsprüfung fehlgeschlagen.')
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
