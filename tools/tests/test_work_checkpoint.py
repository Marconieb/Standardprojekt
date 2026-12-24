import importlib.util
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location('checkpoint', Path(__file__).resolve().parents[1] / 'work_checkpoint.py')
checkpoint = importlib.util.module_from_spec(spec)
spec.loader.exec_module(checkpoint)


class CheckpointTests(unittest.TestCase):
    def test_rejects_paths(self):
        for name in ('../outside', 'A', 'a/b', ''):
            with self.assertRaises(ValueError):
                checkpoint.task_path(name)

    def test_includes_all_handoff_sections(self):
        result = checkpoint.render('Goal', ['Done'], ['Test passed'], 'Next', ['Question'])
        for text in ('Goal', 'Done', 'Test passed', 'Next', 'Question'):
            self.assertIn(text, result)


if __name__ == '__main__':
    unittest.main()
