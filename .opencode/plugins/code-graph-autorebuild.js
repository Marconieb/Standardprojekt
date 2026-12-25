// Keeps the code graph (tools/code_graph.py) current automatically:
// after any successful edit/write to a .kt or .py file, rebuild once
// (debounced). Failures only warn - they must never break the agent loop.
import { execFile } from 'node:child_process';
import { join } from 'node:path';

const EDIT_TOOLS = new Set(['edit', 'write']);

export function shouldRebuild(event) {
  if (!event || event.status !== 'completed') return false;
  if (!EDIT_TOOLS.has(event.tool)) return false;
  const path = String(event.input?.path ?? '').replaceAll('\\', '/');
  return /\.(kt|py)$/i.test(path);
}

function runRebuild(root) {
  const script = join(root, 'tools', 'code_graph.py');
  const attempts = [['python', [script]], ['py', ['-3', script]]];
  const tryNext = (i) => new Promise((resolve) => {
    if (i >= attempts.length) return resolve(false);
    const [cmd, args] = attempts[i];
    execFile(cmd, args, { cwd: root, timeout: 30_000 }, (error) => {
      if (error && error.code === 'ENOENT') return resolve(tryNext(i + 1));
      if (error) console.warn(`[code-graph] rebuild fehlgeschlagen: ${error.message}`);
      resolve(!error);
    });
  });
  return tryNext(0);
}

export default {
  id: 'code-graph-autorebuild',
  async setup(ctx) {
    const root = ctx.location?.directory;
    if (!root) return undefined;
    let timer;
    const registration = await ctx.tool.hook('execute.after', (event) => {
      if (!shouldRebuild(event)) return;
      clearTimeout(timer);
      timer = setTimeout(() => { void runRebuild(root); }, 400);
    });
    return async () => {
      clearTimeout(timer);
      await registration?.dispose?.();
    };
  },
};
