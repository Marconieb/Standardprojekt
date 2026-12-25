import importlib.util
import shutil
import tempfile
import unittest
from pathlib import Path

TOOLS = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('code_graph', TOOLS / 'code_graph.py')
code_graph = importlib.util.module_from_spec(spec)
spec.loader.exec_module(code_graph)

A_KT = """package de.test

class Alpha {
    val memberTitle: String = "x"

    fun runAlpha() {
        BetaFactory.buildBeta()
        get()
    }
}

object BetaFactory {
    fun buildBeta(): Int = 42
    fun get(): Int = 1
}

@Composable
fun AlphaScreen() {
    Alpha()
}
"""

B_KT = """package de.test

class Gamma {
    fun useIt() {
        Alpha()
        get()
    }
}
"""

C_PY = '''def helper_long_name():
    return 1


class WidgetThing:
    pass
'''


class CodeGraphTests(unittest.TestCase):
    def setUp(self):
        self.dir = Path(tempfile.mkdtemp(prefix='.cgtest-', dir=TOOLS))
        self.addCleanup(shutil.rmtree, self.dir, True)
        (self.dir / 'A.kt').write_text(A_KT, encoding='utf-8')
        (self.dir / 'B.kt').write_text(B_KT, encoding='utf-8')
        (self.dir / 'c.py').write_text(C_PY, encoding='utf-8')
        files = [self.dir / 'A.kt', self.dir / 'B.kt', self.dir / 'c.py']
        self.graph = code_graph.build(files)
        self.a_rel = (self.dir / 'A.kt').relative_to(code_graph.ROOT).as_posix()
        self.b_rel = (self.dir / 'B.kt').relative_to(code_graph.ROOT).as_posix()

    def test_declares_classes_composables_and_python_symbols(self):
        alpha = self.graph['symbols']['Alpha']
        self.assertEqual(alpha[0]['kind'], 'class')
        self.assertEqual(alpha[0]['file'], self.a_rel)
        screen = self.graph['symbols']['AlphaScreen'][0]
        self.assertTrue(screen.get('composable'))
        self.assertIn('WidgetThing', self.graph['symbols'])
        self.assertIn('helper_long_name', self.graph['symbols'])

    def test_member_properties_do_not_pollute_the_index(self):
        self.assertNotIn('memberTitle', self.graph['symbols'])

    def test_references_and_impact_follow_definitions(self):
        files = self.graph['files']
        self.assertIn('Alpha', files[self.b_rel]['references'])
        self.assertIn(self.a_rel, files[self.b_rel]['dependsOn'])
        self.assertIn(self.b_rel, code_graph.impact_files(self.graph, [self.a_rel]))

    def test_call_edges_from_declaration_blocks(self):
        edges = self.graph['callEdges']
        self.assertIn('BetaFactory', edges['runAlpha'])
        self.assertIn('buildBeta', edges['runAlpha'])
        self.assertIn('Alpha', edges['AlphaScreen'])
        self.assertNotIn('runAlpha', edges.get('Alpha', []))

    def test_short_names_do_not_create_reference_noise(self):
        self.assertNotIn('get', self.graph['files'][self.b_rel]['references'])


if __name__ == '__main__':
    unittest.main()
