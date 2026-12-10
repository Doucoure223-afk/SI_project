$ErrorActionPreference = 'Stop'

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$renderer = Join-Path $root 'node_modules\.bin\mmdc.cmd'
$outputRoot = Join-Path $root 'rendus\mermaid'
$tempRoot = Join-Path $root '.render-tmp'
$rootPrefix = $root.TrimEnd([System.IO.Path]::DirectorySeparatorChar) + [System.IO.Path]::DirectorySeparatorChar

if (-not (Test-Path -LiteralPath $renderer)) {
    throw 'Mermaid CLI est introuvable. Depuis docs/conception, lancez npm install.'
}

New-Item -ItemType Directory -Path $outputRoot -Force | Out-Null
New-Item -ItemType Directory -Path $tempRoot -Force | Out-Null
$utf8NoBom = [System.Text.UTF8Encoding]::new($false)

function Invoke-MermaidRender {
    param(
        [Parameter(Mandatory = $true)][string]$InputPath,
        [Parameter(Mandatory = $true)][string]$OutputPath
    )

    New-Item -ItemType Directory -Path (Split-Path -Parent $OutputPath) -Force | Out-Null
    & $renderer --input $InputPath --output $OutputPath --outputFormat svg --backgroundColor white
    if ($LASTEXITCODE -ne 0) {
        throw "Échec du rendu Mermaid pour '$InputPath' (code $LASTEXITCODE)."
    }
}

$diagramFiles = @()
$diagramFiles += Get-ChildItem -LiteralPath (Join-Path $root '01-merise') -Filter '*.mmd' -File -Recurse
$diagramFiles += Get-ChildItem -LiteralPath (Join-Path $root '07-architecture') -Filter '*.mmd' -File -Recurse

foreach ($file in $diagramFiles) {
    $relativePath = $file.FullName.Substring($rootPrefix.Length)
    $outputPath = Join-Path $outputRoot ([System.IO.Path]::ChangeExtension($relativePath, '.svg'))
    Invoke-MermaidRender -InputPath $file.FullName -OutputPath $outputPath
    Write-Output "Mermaid: $relativePath"
}

$markdownFiles = @()
$markdownFiles += Get-ChildItem -LiteralPath (Join-Path $root '04-sequences') -Filter '*.md' -File -Recurse
$markdownFiles += Get-ChildItem -LiteralPath (Join-Path $root '06-activites') -Filter '*.md' -File -Recurse
$mermaidBlockPattern = '(?s)```mermaid\s*\r?\n(.*?)\r?\n```'

foreach ($file in $markdownFiles) {
    $content = [System.IO.File]::ReadAllText($file.FullName)
    $blocks = [regex]::Matches($content, $mermaidBlockPattern)
    for ($index = 0; $index -lt $blocks.Count; $index++) {
        $relativePath = $file.FullName.Substring($rootPrefix.Length)
        $sourceStem = [System.IO.Path]::GetFileNameWithoutExtension($relativePath)
        $sourceDirectory = [System.IO.Path]::GetDirectoryName($relativePath)
        $outputDirectory = Join-Path $outputRoot $sourceDirectory
        $outputName = '{0}-{1:D2}.svg' -f $sourceStem, ($index + 1)
        $outputPath = Join-Path $outputDirectory $outputName
        $tempInput = Join-Path $tempRoot ([guid]::NewGuid().ToString() + '.mmd')

        try {
            [System.IO.File]::WriteAllText($tempInput, $blocks[$index].Groups[1].Value, $utf8NoBom)
            Invoke-MermaidRender -InputPath $tempInput -OutputPath $outputPath
            Write-Output "Mermaid: $relativePath (diagramme $($index + 1))"
        }
        finally {
            if (Test-Path -LiteralPath $tempInput) {
                Remove-Item -LiteralPath $tempInput -Force
            }
        }
    }
}
