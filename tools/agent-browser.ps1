$ErrorActionPreference = 'Stop'
$tools = Join-Path $PSScriptRoot 'agent-tools'
$cli = Join-Path $tools 'node_modules/.bin/agent-browser.cmd'
$chrome = Join-Path $tools 'chrome/chrome-win64/chrome.exe'
if (!(Test-Path -LiteralPath $cli)) { throw 'agent-browser fehlt. Siehe docs/agent-tools.md.' }
if (Test-Path -LiteralPath $chrome) {
    & $cli --executable-path $chrome @args
} else {
    & $cli @args
}
if ($LASTEXITCODE -ne 0) { throw "agent-browser: Exitcode $LASTEXITCODE" }
