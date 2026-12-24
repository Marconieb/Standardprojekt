import test from 'node:test';
import assert from 'node:assert/strict';
import plugin, { chooseFallback, isRateLimit } from '../../.opencode/plugins/playlist-bounded-fallback.js';

test('only rate and quota failures qualify', () => {
  assert.equal(isRateLimit({ status: 429 }), true);
  assert.equal(isRateLimit({ type: 'provider.quota' }), true);
  assert.equal(isRateLimit({ message: 'rate limit exceeded' }), true);
  assert.equal(isRateLimit({ status: 500 }), false);
});

test('retry switches once and a new prompt restores the original model', async () => {
  const hooks = {};
  const original = { providerID: 'opencode', id: 'muse-ember-1.1-free' };
  let model = original;
  const ctx = {
    session: {
      async hook(name, fn) { hooks[name] = fn; return { async dispose() {} }; },
      async switchModel(input) { model = input.model; },
      async get() { return { model }; },
    },
    event: { async *subscribe() {} },
  };
  const dispose = await plugin.setup(ctx);
  const probe = { sessionID: 'probe', agent: 'skill-probe', model, error: { status: 429 } };
  await hooks.retry(probe);
  assert.equal(probe.decision.retry, false);
  assert.deepEqual(model, original);
  const first = { sessionID: 's', model, error: { status: 429 } };
  await hooks.retry(first);
  assert.equal(first.decision.retry, true);
  assert.equal(model.id, 'deepseek-v4.1-flash-free');
  const second = { sessionID: 's', model, error: { status: 429 } };
  await hooks.retry(second);
  assert.equal(second.decision.retry, false);
  await hooks.prompt({ sessionID: 's', prompt: { text: 'Neue Aufgabe' } });
  assert.deepEqual(model, original);
  await dispose();
});
test('one known alternate, then stop', () => {
  const model = { providerID: 'opencode', id: 'muse-ember-1.1-free' };
  assert.equal(chooseFallback(model, false).id, 'deepseek-v4.1-flash-free');
  assert.equal(chooseFallback(model, true), undefined);
  assert.equal(chooseFallback({ providerID: 'other', id: 'model' }, false), undefined);
});
