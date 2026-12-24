"""Save or read a concise project handoff without overwriting by default."""
import argparse
import os
import re
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DIRECTORY = ROOT / 'docs/wiki/handoffs/active'


def task_path(task, directory=DIRECTORY):
    if not re.fullmatch(r'[a-z0-9]+(?:-[a-z0-9]+)*', task) or len(task) > 80:
        raise ValueError('Aufgabenname muss aus Kleinbuchstaben, Zahlen und Bindestrichen bestehen.')
    return directory / f'{task}.md'


def render(goal, done, checks, next_step, blockers):
    def section(title, items):
        return f'## {title}\n\n' + '\n'.join(f'- {item}' for item in (items or ['Keine Angaben'])) + '\n\n'
    return (section('Ziel', [goal]) + section('Erledigt', done) + section('Prüfungen', checks)
            + section('Nächster Schritt', [next_step]) + section('Offen', blockers))


def main():
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest='command', required=True)
    commands.add_parser('list')
    show = commands.add_parser('show')
    show.add_argument('task')
    save = commands.add_parser('save')
    save.add_argument('task')
    save.add_argument('--goal', required=True)
    save.add_argument('--done', action='append', default=[])
    save.add_argument('--check', action='append', default=[])
    save.add_argument('--next', required=True)
    save.add_argument('--blocker', action='append', default=[])
    save.add_argument('--update', action='store_true')
    args = parser.parse_args()
    if args.command == 'list':
        for path in sorted(DIRECTORY.glob('*.md')):
            print(path.stem)
        return
    path = task_path(args.task)
    if args.command == 'show':
        print(path.read_text(encoding='utf-8'))
        return
    DIRECTORY.mkdir(parents=True, exist_ok=True)
    content = render(args.goal, args.done, args.check, args.next, args.blocker)
    if not args.update:
        with path.open('x', encoding='utf-8') as file:
            file.write(content)
    else:
        if not path.exists():
            raise FileNotFoundError(path)
        with tempfile.NamedTemporaryFile('w', encoding='utf-8', dir=DIRECTORY, delete=False) as file:
            file.write(content)
            temporary = file.name
        os.replace(temporary, path)
    print(path)


if __name__ == '__main__':
    main()
