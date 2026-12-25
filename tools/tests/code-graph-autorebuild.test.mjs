import test from 'node:test';
import assert from 'node:assert/strict';
import plugin, { shouldRebuild } from '../../.opencode/plugins/code-graph-autorebuild.js';

const ev = (tool, path, status = 'completed') => ({ tool, status, input: { path } });

test('only completed edits/writes to .kt/.py trigger a rebuild', () => {
  assert.equal(shouldRebuild(ev('edit', 'PlaylistSync/app/src/main/java/x.kt')), true);
  assert.equal(shouldRebuild(ev('write', 'tools/check_skills.py')), true);
  assert.equal(shouldRebuild(ev('edit', 'C:\\proj\\app\\src\\main\\python\\ytdlp_bridge.py')), true);
  assert.equal(shouldRebuild(ev('edit', 'README.md')), false);
  assert.equal(shouldRebuild(ev('read', 'x.kt')), false);
  assert.equal(shouldRebuild(ev('edit', 'x.kt', 'error')), false);
  assert.equal(shouldRebuild({ tool: 'edit', status: 'completed' }), false);
  assert.equal(shouldRebuild(undefined), false);
});

test('setup registers the execute.after hook and dispose clears the timer', async () => {
  let handler;
  const ctx = {
    location: { directory: process.cwd() },
    tool: {
      async hook(name, fn) {
        assert.equal(name, 'execute.after');
        handler = fn;
        return { async dispose() {} };
      },
    },
  };
  const dispose = await plugin.setup(ctx);
  assert.equal(typeof handler, 'function');
  handler(ev('edit', 'README.md')); // no rebuild scheduled
  handler(ev('edit', 'tools/code_graph.py')); // schedules, dispose cancels before firing
  await dispose();
});
