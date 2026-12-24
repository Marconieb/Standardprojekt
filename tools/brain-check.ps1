$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$wiki = Join-Path $root 'docs/wiki'
$problems = [System.Collections.Generic.List[string]]::new()
$pages = Get-ChildItem -LiteralPath $wiki -Recurse -File -Filter '*.md'
foreach ($page in $pages) {
    $text = [System.IO.File]::ReadAllText($page.FullName)
    foreach ($match in [regex]::Matches($text, '\[[^\]]+\]\(([^)]+)\)')) {
        $link = $match.Groups[1].Value.Trim()
        if ($link -match '^(https?://|mailto:|#)') { continue }
        $path = [uri]::UnescapeDataString(($link -split '#', 2)[0])
        if (!$path) { continue }
        $target = Join-Path $page.DirectoryName $path
        if (!(Test-Path -LiteralPath $target)) {
            $problems.Add("$($page.FullName.Substring($root.Length + 1)): $link")
        }
    }
}
$index = [System.IO.File]::ReadAllText((Join-Path $wiki 'index.md'))
foreach ($page in (Get-ChildItem -LiteralPath $wiki -File -Filter '*.md')) {
    if ($page.Name -eq 'index.md') { continue }
    if (!$index.Contains("($($page.Name))")) {
        $problems.Add("Missing index entry: $($page.Name)")
    }
}
if ($problems.Count -gt 0) {
    $problems | ForEach-Object { Write-Output $_ }
    exit 1
}
Write-Output "Wiki OK: $($pages.Count) Markdown pages checked."
