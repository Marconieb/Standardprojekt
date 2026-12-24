// Project-local OpenCode fallback. At most one alternate per user prompt.
const alternatives = new Map([
  ['opencode/muse-ember-1.1-free', { providerID: 'opencode', id: 'deepseek-v4.1-flash-free' }],
  ['opencode/deepseek-v4.1-flash-free', { providerID: 'opencode', id: 'muse-ember-1.1-free' }],
  ['opencode/nemotron-3.5-lightning-free', { providerID: 'opencode', id: 'deepseek-v4.1-flash-free' }],
]);
const key = (model) => model && `${model.providerID}/${model.id}`;

export function isRateLimit(error) {
  if (!error) return false;
  return error.status === 429 || error.type === 'provider.quota' ||
    /\b429\b|rate[\s_-]*limit|quota exceeded|usage limit/i.test(String(error.message ?? ''));
}

export function chooseFallback(model, alreadyTried) {
  return alreadyTried ? undefined : alternatives.get(key(model));
}

export default {
  id: 'playlist-bounded-fallback',
  async setup(ctx) {
    const attempts = new Map();
    const controller = new AbortController();
    const retry = await ctx.session.hook('retry', async (event) => {
      if (!isRateLimit(event.error)) return;
      // Measurements must stay on the requested model.
      if (event.agent === 'skill-probe') {
        event.decision = { retry: false };
        return;
      }
      const target = chooseFallback(event.model, attempts.has(event.sessionID));
      if (!target) {
        event.decision = { retry: false };
        console.warn('[playlist-fallback] Limit erreicht; kein weiterer Modellwechsel.');
        return;
      }
      attempts.set(event.sessionID, { original: event.model, target });
      try {
        await ctx.session.switchModel({ sessionID: event.sessionID, model: target });
        event.decision = { retry: true, delay: 0 };
      } catch {
        event.decision = { retry: false };
        console.warn('[playlist-fallback] Modellwechsel fehlgeschlagen.');
      }
    });
    const prompt = await ctx.session.hook('prompt', async (event) => {
      if (!String(event?.prompt?.text ?? '').trim()) return;
      const prior = attempts.get(event.sessionID);
      if (!prior) return;
      attempts.delete(event.sessionID);
      try {
        const session = await ctx.session.get({ sessionID: event.sessionID });
        if (key(session?.model) === key(prior.target)) {
          await ctx.session.switchModel({ sessionID: event.sessionID, model: prior.original });
        }
      } catch { /* Leave an explicitly selected or unavailable model alone. */ }
    });
    void (async () => {
      try {
        for await (const event of ctx.event.subscribe({ signal: controller.signal })) {
          if (event.type !== 'session.execution.failed' || !isRateLimit(event.data?.error)) continue;
          const sessionID = event.data?.sessionID;
          if (!sessionID || attempts.has(sessionID)) continue;
          try {
            const session = await ctx.session.get({ sessionID });
            if (attempts.has(sessionID)) continue;
            if (session?.agent === 'skill-probe') continue;
            const target = chooseFallback(session?.model, false);
            if (!target) {
              console.warn('[playlist-fallback] Limit erreicht; Aufgabe angehalten.');
              continue;
            }
            attempts.set(sessionID, { original: session.model, target });
            await ctx.session.switchModel({ sessionID, model: target });
            await ctx.session.prompt({ sessionID, text: '', resume: true });
          } catch { /* Stop here; the original failure remains visible. */ }
        }
      } catch { /* Subscription ends on disposal. */ }
    })();
    return async () => {
      controller.abort();
      await retry?.dispose?.();
      await prompt?.dispose?.();
      attempts.clear();
    };
  },
};
