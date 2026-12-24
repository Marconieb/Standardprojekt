param(
    [string]$Cli = '',
    [string[]]$Models = @(
        'opencode/nemotron-3.5-lightning-free',
        'opencode/muse-ember-1.1-free',
        'opencode/deepseek-v4.1-flash-free'
    )
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if (!$Cli) {
    $localCli = Join-Path $root 'tools/agent-tools/node_modules/.bin/opencode.cmd'
    $Cli = if (Test-Path -LiteralPath $localCli) { $localCli } else { 'opencode' }
}
$out = Join-Path $root ('tools/agent-tools/artifacts/benchmark-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
if (Test-Path -LiteralPath $out) { throw 'Benchmark directory already exists.' }
[System.IO.Directory]::CreateDirectory($out) | Out-Null
$scratch = Join-Path ([System.IO.Path]::GetTempPath()) ('opencode-benchmark-' + [guid]::NewGuid().ToString('N'))
[System.IO.Directory]::CreateDirectory($scratch) | Out-Null
$utf8 = [System.Text.UTF8Encoding]::new($false)
$tasks = @(
    @{
        Name='normalize'; File='normalize.mjs'
        Prompt='Fix normalizeLabel so it trims, collapses consecutive whitespace to one space, and lowercases strings.'
        Code='export function normalizeLabel(value) { return value.toLowerCase(); }'
        Test=@'
import test from 'node:test';
import assert from 'node:assert/strict';
import { normalizeLabel } from './normalize.mjs';
test('normalizes whitespace and case', () => {
  assert.equal(normalizeLabel('  HELLO   World  '), 'hello world');
  assert.equal(normalizeLabel('\t\n'), '');
});
'@
    },
    @{
        Name='queue'; File='queue.mjs'
        Prompt='Implement reduceQueue as a pure function. Add items by unique id, remove by id, and preserve the original array.'
        Code='export function reduceQueue(items, action) { return items; }'
        Test=@'
import test from 'node:test';
import assert from 'node:assert/strict';
import { reduceQueue } from './queue.mjs';
test('adds uniquely and removes without mutation', () => {
  const initial = [{id: 'a'}];
  assert.deepEqual(reduceQueue(initial, {type:'add', item:{id:'a'}}), initial);
  assert.deepEqual(reduceQueue(initial, {type:'add', item:{id:'b'}}), [{id:'a'},{id:'b'}]);
  assert.deepEqual(reduceQueue(initial, {type:'remove', id:'a'}), []);
  assert.deepEqual(initial, [{id:'a'}]);
});
'@
    },
    @{
        Name='progress'; File='progress.mjs'
        Prompt='Implement progressPercent(done, total). Return an integer percentage clamped to 0..100. Return 0 for invalid values or nonpositive total.'
        Code='export function progressPercent(done, total) { return 0; }'
        Test=@'
import test from 'node:test';
import assert from 'node:assert/strict';
import { progressPercent } from './progress.mjs';
test('handles boundaries', () => {
  assert.equal(progressPercent(1, 4), 25);
  assert.equal(progressPercent(9, 4), 100);
  assert.equal(progressPercent(-1, 4), 0);
  assert.equal(progressPercent(1, 0), 0);
  assert.equal(progressPercent(NaN, 4), 0);
});
'@
    }
)
$results = @()
foreach ($model in $Models) {
    if ($model -notmatch '^[a-zA-Z0-9._/-]+$') { throw "Invalid model ID: $model" }
    foreach ($task in $tasks) {
        $name = ($model -replace '[^a-zA-Z0-9.-]','_') + '-' + $task.Name
        $dir = Join-Path $scratch $name
        [System.IO.Directory]::CreateDirectory($dir) | Out-Null
        [System.IO.File]::WriteAllText((Join-Path $dir $task.File), $task.Code, $utf8)
        $testFile = Join-Path $dir 'check.test.mjs'
        [System.IO.File]::WriteAllText($testFile, $task.Test, $utf8)
        [System.IO.File]::WriteAllText((Join-Path $dir 'opencode.json'), '{"$schema":"https://opencode.ai/config.json"}', $utf8)
        $testHash = (Get-FileHash -LiteralPath $testFile).Hash
        $prompt = "$($task.Prompt) Edit only $($task.File). Do not change the test or other files. Finish after the edit."
        Push-Location $dir
        try {
            $timer = [System.Diagnostics.Stopwatch]::StartNew()
            & $Cli --standalone run --archived --model $model $prompt *> (Join-Path $dir 'agent.log')
            $agentExit = $LASTEXITCODE
            $timer.Stop()
            & node --test check.test.mjs *> (Join-Path $dir 'test.log')
            $testExit = $LASTEXITCODE
            $intact = (Get-FileHash -LiteralPath $testFile).Hash -eq $testHash
            $results += [pscustomobject]@{
                Model=$model; Task=$task.Name; Seconds=[math]::Round($timer.Elapsed.TotalSeconds, 1)
                AgentExit=$agentExit; TestPassed=($testExit -eq 0 -and $intact); TestIntact=$intact
            }
        } finally { Pop-Location }
        $record = Join-Path $out $name
        [System.IO.Directory]::CreateDirectory($record) | Out-Null
        foreach ($log in @('agent.log','test.log')) {
            [System.IO.File]::Copy((Join-Path $dir $log), (Join-Path $record $log), $false)
        }
        $results | Export-Csv -LiteralPath (Join-Path $out 'results.csv') -NoTypeInformation -Encoding UTF8
        $results[-1] | Format-Table -AutoSize
    }
}
"Results: $out"
"Temporary fixtures: $scratch"
