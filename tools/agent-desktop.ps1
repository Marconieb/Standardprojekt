$ErrorActionPreference = 'Stop'
$cli = Join-Path $PSScriptRoot 'agent-tools/node_modules/.bin/agent-desktop.cmd'
if (!(Test-Path -LiteralPath $cli)) { throw 'agent-desktop fehlt. Siehe docs/agent-tools.md.' }
& $cli @args
if ($LASTEXITCODE -ne 0) { throw "agent-desktop: Exitcode $LASTEXITCODE" }
