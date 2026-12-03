# CI only: puts the files SignPath returned over their unsigned originals, at the same paths, and fails unless each one
# carries a signature (a test-signing one counts, though Windows does not trust it).
param([Parameter(Mandatory = $true)][string]$Signed, [Parameter(Mandatory = $true)][string]$Into)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path -LiteralPath $Signed).Path
$files = @(Get-ChildItem -LiteralPath $root -Recurse -File)
if ($files.Count -eq 0) { throw "SignPath returned no files in $root." }
foreach ($file in $files) {
    $target = Join-Path $Into $file.FullName.Substring($root.Length).TrimStart('\')
    if (-not (Test-Path -LiteralPath $target -PathType Leaf)) { throw "SignPath returned $target, which the build did not make." }
    Copy-Item -LiteralPath $file.FullName -Destination $target -Force
    if (-not (Get-AuthenticodeSignature -LiteralPath $target).SignerCertificate) { throw "$target came back from SignPath unsigned." }
    "Signed: $target"
}
