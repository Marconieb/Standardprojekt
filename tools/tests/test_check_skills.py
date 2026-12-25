import contextlib
import importlib.util
import io
import shutil
import tempfile
import unittest
from pathlib import Path

TOOLS = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('check_skills', TOOLS / 'check_skills.py')
check_skills = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check_skills)

LONG = 'x' * 60


def skill(dir_name, name=None, description=LONG):
    lines = ['---']
    if name is not None:
        lines.append(f'name: {name}')
    if description is not None:
        lines.append(f'description: {description}')
    lines += ['---', '', '# Skill']
    path = Path(dir_name)
    path.mkdir(parents=True, exist_ok=True)
    (path / 'SKILL.md').write_text('\n'.join(lines) + '\n', encoding='utf-8')


class CheckSkillsTests(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp(prefix='.skills-', dir=TOOLS))
        self.addCleanup(shutil.rmtree, self.root, True)
        self.orig = check_skills.SKILLS
        check_skills.SKILLS = self.root
        self.addCleanup(setattr, check_skills, 'SKILLS', self.orig)

    def run_check(self):
        with contextlib.redirect_stdout(io.StringIO()):
            return check_skills.main()

    def test_valid_skill_passes(self):
        skill(self.root / 'good', name='good')
        self.assertEqual(self.run_check(), 0)

    def test_missing_description_fails(self):
        skill(self.root / 'nodesc', name='nodesc', description=None)
        self.assertEqual(self.run_check(), 1)

    def test_short_description_fails(self):
        skill(self.root / 'shorty', name='shorty', description='too short')
        self.assertEqual(self.run_check(), 1)

    def test_duplicate_name_fails(self):
        skill(self.root / 'one', name='dup')
        skill(self.root / 'two', name='dup')
        self.assertEqual(self.run_check(), 1)


if __name__ == '__main__':
    unittest.main()
