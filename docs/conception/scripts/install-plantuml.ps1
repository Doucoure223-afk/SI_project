$ErrorActionPreference = 'Stop'

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$toolsDirectory = Join-Path $root '.tools'
$jarPath = Join-Path $toolsDirectory 'plantuml.jar'
$downloadPath = Join-Path $toolsDirectory 'plantuml.download.jar'
$downloadUrl = 'https://github.com/plantuml/plantuml/releases/latest/download/plantuml.jar'

if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    throw 'Java est introuvable. Installez un JDK ou ajoutez java au PATH avant le rendu PlantUML.'
}

New-Item -ItemType Directory -Path $toolsDirectory -Force | Out-Null
try {
    & curl.exe --fail --location --silent --show-error $downloadUrl --output $downloadPath
    if ($LASTEXITCODE -ne 0) {
        throw "Le téléchargement de PlantUML a échoué (code $LASTEXITCODE)."
    }

    $download = Get-Item -LiteralPath $downloadPath
    if ($download.Length -lt 1000000) {
        throw "Le fichier téléchargé ne semble pas être un JAR PlantUML valide ($($download.Length) octets)."
    }

    Move-Item -LiteralPath $downloadPath -Destination $jarPath -Force
    & java -jar $jarPath -version
    if ($LASTEXITCODE -ne 0) {
        throw 'Le JAR PlantUML téléchargé ne peut pas être exécuté.'
    }
}
finally {
    if (Test-Path -LiteralPath $downloadPath) {
        Remove-Item -LiteralPath $downloadPath -Force
    }
}
