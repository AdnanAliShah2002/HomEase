import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import esbuild from 'esbuild';

async function loadNotifyModule() {
  (globalThis as Record<string, unknown>).__HOMEASE_NOTIFY_TEST__ = true;
  const candidates = [
    path.resolve(process.cwd(), '../HomEase/supabase/functions/notify-job-event/index.ts'),
    path.resolve(process.cwd(), 'supabase/functions/notify-job-event/index.ts'),
  ];
  const entry = candidates.find((p) => fs.existsSync(p));
  assert.ok(entry, `Could not locate notify-job-event/index.ts from ${process.cwd()}`);

  const tmpOut = path.join(os.tmpdir(), `notify_job_event_test_${Date.now()}.mjs`);
  await esbuild.build({
    entryPoints: [entry],
    bundle: true,
    format: 'esm',
    platform: 'node',
    outfile: tmpOut,
    plugins: [
      {
        name: 'stub-deno-https-imports',
        setup(build) {
          build.onResolve({ filter: /^https:\/\// }, (args) => ({
            path: args.path,
            namespace: 'deno-stub',
          }));
          build.onLoad({ filter: /.*/, namespace: 'deno-stub' }, () => ({
            contents: 'export const serve = () => {}; export const createClient = () => ({});',
            loader: 'js',
          }));
        },
      },
    ],
  });

  try {
    return await import(pathToFileURL(tmpOut).href);
  } finally {
    fs.rmSync(tmpOut, { force: true });
  }
}

test('partial retry with mixed success and transient failure stays partial_failed and never marks event sent', async () => {
  const mod = await loadNotifyModule();
  const res = mod.evaluateRetryReceiptsBatch(0, [
    {
      token: 'tok-success-1',
      userId: 'u1',
      sendResult: { success: true, permanentInvalid: false, transientFailure: false },
    },
    {
      token: 'tok-transient-2',
      userId: 'u2',
      sendResult: { success: false, permanentInvalid: false, transientFailure: true, error: 'HTTP 503: UNAVAILABLE' },
    },
  ]);

  assert.equal(res.sentInBatch, 1);
  assert.equal(res.transientFailedInBatch, 1);
  assert.deepEqual(res.invalidTokensInBatch, []);
  assert.equal(res.outcome.eventStatus, 'partial_failed');
  assert.equal(res.outcome.retryable, true);
  assert.equal(res.outcome.httpStatus, 207);
});

test('mixed retry with prior sent + new sent + transient failure + permanent invalid token stays partial_failed and prunes only dead token', async () => {
  const mod = await loadNotifyModule();
  const res = mod.evaluateRetryReceiptsBatch(1, [
    {
      token: 'tok-recovered-2',
      userId: 'u2',
      sendResult: { success: true, permanentInvalid: false, transientFailure: false },
    },
    {
      token: 'tok-dead-3',
      userId: 'u3',
      sendResult: { success: false, permanentInvalid: true, transientFailure: false, errorCode: 'UNREGISTERED', error: 'UNREGISTERED' },
    },
    {
      token: 'tok-transient-4',
      userId: 'u4',
      sendResult: { success: false, permanentInvalid: false, transientFailure: true, error: 'fcm_network_error' },
    },
  ]);

  assert.equal(res.sentInBatch, 1);
  assert.equal(res.transientFailedInBatch, 1);
  assert.deepEqual(res.invalidTokensInBatch, ['tok-dead-3']);
  assert.equal(res.outcome.eventStatus, 'partial_failed');
  assert.equal(res.outcome.retryable, true);
});

test('retry completes as sent when remaining transient targets all succeed or prune permanent invalid tokens and priorSent > 0', async () => {
  const mod = await loadNotifyModule();
  const res = mod.evaluateRetryReceiptsBatch(1, [
    {
      token: 'tok-recovered-2',
      userId: 'u2',
      sendResult: { success: true, permanentInvalid: false, transientFailure: false },
    },
    {
      token: 'tok-dead-3',
      userId: 'u3',
      sendResult: { success: false, permanentInvalid: true, transientFailure: false, errorCode: 'UNREGISTERED', error: 'UNREGISTERED' },
    },
  ]);

  assert.equal(res.sentInBatch, 1);
  assert.equal(res.transientFailedInBatch, 0);
  assert.deepEqual(res.invalidTokensInBatch, ['tok-dead-3']);
  assert.equal(res.outcome.eventStatus, 'sent');
  assert.equal(res.outcome.retryable, false);
  assert.equal(res.outcome.httpStatus, 200);
});

test('retry with zero prior or current deliveries and only permanent invalid tokens fails closed (non-retryable)', async () => {
  const mod = await loadNotifyModule();
  const res = mod.evaluateRetryReceiptsBatch(0, [
    {
      token: 'tok-dead-only',
      userId: 'u9',
      sendResult: { success: false, permanentInvalid: true, transientFailure: false, errorCode: 'UNREGISTERED', error: 'UNREGISTERED' },
    },
  ]);

  assert.equal(res.sentInBatch, 0);
  assert.equal(res.transientFailedInBatch, 0);
  assert.deepEqual(res.invalidTokensInBatch, ['tok-dead-only']);
  assert.equal(res.outcome.eventStatus, 'failed');
  assert.equal(res.outcome.retryable, false);
  assert.equal(res.outcome.httpStatus, 502);
});
