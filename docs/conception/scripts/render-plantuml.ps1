$ErrorActionPreference = 'Stop'

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$jarPath = Join-Path $root '.tools\plantuml.jar'
$outputRoot = Join-Path $root 'rendus\plantuml'
$rootPrefix = $root.TrimEnd([System.IO.Path]::DirectorySeparatorChar) + [System.IO.Path]::DirectorySeparatorChar

if (-not (Test-Path -LiteralPath $jarPath)) {
    throw 'PlantUML est introuvable. Lancez npm run install:plantuml depuis docs/conception.'
}
if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    throw 'Java est introuvable. Installez un JDK ou ajoutez java au PATH.'
}

$diagramFiles = Get-ChildItem -LiteralPath $root -Filter '*.puml' -File -Recurse |
    Where-Object { $_.FullName -notlike (Join-Path $root 'rendus\*') }

foreach ($file in $diagramFiles) {
    $relativePath = $file.FullName.Substring($rootPrefix.Length)
    $relativeDirectory = [System.IO.Path]::GetDirectoryName($relativePath)
    $outputDirectory = Join-Path $outputRoot $relativeDirectory
    New-Item -ItemType Directory -Path $outputDirectory -Force | Out-Null

    & java -DPLANTUML_LIMIT_SIZE=8192 -jar $jarPath -charset UTF-8 -tsvg -Playout=smetana -o $outputDirectory $file.FullName
    if ($LASTEXITCODE -ne 0) {
        throw "Échec du rendu PlantUML pour '$($file.FullName)' (code $LASTEXITCODE)."
    }

    Write-Output "PlantUML: $relativePath"
}
