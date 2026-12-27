[CmdletBinding()]
param(
    [string]$OutputDirectory = "app/build/reports/r8-audit"
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

$ProjectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$GradleWrapper = Join-Path $ProjectRoot "gradlew.bat"
if (-not (Test-Path $GradleWrapper)) {
    throw "No se encontró gradlew.bat en: $ProjectRoot"
}

$OutputPath = Join-Path $ProjectRoot $OutputDirectory
New-Item -ItemType Directory -Force -Path $OutputPath | Out-Null

$InitScript = Join-Path ([System.IO.Path]::GetTempPath()) ("solux-r8-audit-" + [guid]::NewGuid().ToString("N") + ".gradle")
$ArtifactList = Join-Path $OutputPath "resolved-artifacts.tsv"
$DependencyReport = Join-Path $OutputPath "release-dependencies.txt"
$RulesReport = Join-Path $OutputPath "consumer-rules.txt"
$ManifestReport = Join-Path $OutputPath "artifact-manifest.tsv"

$InitScriptContent = @'
allprojects {
    afterEvaluate {
        if (path == ":app") {
            def appProject = project
            def rootDirectory = rootProject.projectDir
            tasks.register("exportReleaseR8Artifacts") {
                doLast {
                    def configuration = appProject.configurations.getByName("releaseRuntimeClasspath")
                    def output = new File(rootDirectory, "app/build/reports/r8-audit/resolved-artifacts.tsv")
                    output.parentFile.mkdirs()
                    def rows = configuration.incoming.artifacts.artifacts.collect { artifact ->
                        artifact.id.componentIdentifier.displayName + "\t" + artifact.file.absolutePath
                    }.sort()
                    output.setText(rows.join(System.lineSeparator()) + System.lineSeparator(), "UTF-8")
                    println("R8 audit: " + rows.size() + " resolved artifacts written to " + output)
                }
            }
        }
    }
}
'@

try {
    [System.IO.File]::WriteAllText($InitScript, $InitScriptContent, [System.Text.UTF8Encoding]::new($false))
    Push-Location $ProjectRoot
    try {
        & $GradleWrapper --no-daemon -I $InitScript :app:dependencies --configuration releaseRuntimeClasspath |
            Set-Content -LiteralPath $DependencyReport -Encoding UTF8
        if ($LASTEXITCODE -ne 0) {
            throw "Gradle dependency report failed with exit code $LASTEXITCODE"
        }

        & $GradleWrapper --no-daemon --no-configuration-cache -I $InitScript :app:exportReleaseR8Artifacts
        if ($LASTEXITCODE -ne 0) {
            throw "Gradle artifact resolution failed with exit code $LASTEXITCODE"
        }
    }
    finally {
        Pop-Location
    }

    if (-not (Test-Path $ArtifactList)) {
        throw "Gradle no generó el inventario: $ArtifactList"
    }

    Add-Type -AssemblyName System.IO.Compression
    Add-Type -AssemblyName System.IO.Compression.FileSystem

    $ruleLines = [System.Collections.Generic.List[string]]::new()
    $manifestLines = [System.Collections.Generic.List[string]]::new()
    $manifestLines.Add(("component{0}artifact{0}sha256{0}bytes" -f [char]9))

    foreach ($line in Get-Content -LiteralPath $ArtifactList) {
        if ([string]::IsNullOrWhiteSpace($line)) { continue }
        $parts = $line -split ([char]9), 2
        if ($parts.Count -ne 2) { continue }

        $component = $parts[0]
        $artifactPath = $parts[1]

        if (-not (Test-Path -LiteralPath $artifactPath -PathType Leaf)) {
            $manifestLines.Add(("$component{0}$artifactPath{0}MISSING{0}0" -f [char]9))
            continue
        }

        $file = Get-Item -LiteralPath $artifactPath
        $hash = (Get-FileHash -LiteralPath $artifactPath -Algorithm SHA256).Hash
        $manifestLines.Add(("$component{0}$($file.FullName){0}$hash{0}$($file.Length)" -f [char]9))

        if ($file.Extension -notin @(".aar", ".jar", ".zip")) { continue }

        $archive = [System.IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($entry in $archive.Entries) {
                $isRuleFile = ($entry.Name -in @("proguard.txt", "consumer-rules.pro")) -or
                    ($entry.FullName -match "^META-INF/proguard/.*\.pro$")
                if (-not $isRuleFile -or $entry.Length -eq 0) { continue }

                $reader = [System.IO.StreamReader]::new($entry.Open())
                try {
                    $ruleContent = $reader.ReadToEnd()
                }
                finally {
                    $reader.Dispose()
                }

                $ruleLines.Add("")
                $ruleLines.Add("# COMPONENT: $component")
                $ruleLines.Add("# ARTIFACT: $($file.Name)")
                $ruleLines.Add("# ENTRY: $($entry.FullName)")
                $ruleLines.Add($ruleContent.TrimEnd())
            }
        }
        finally {
            $archive.Dispose()
        }
    }

    Set-Content -LiteralPath $ManifestReport -Value $manifestLines -Encoding UTF8
    Set-Content -LiteralPath $RulesReport -Value $ruleLines -Encoding UTF8

    Write-Host ""
    Write-Host "Auditoría R8 completada."
    Write-Host "Dependencias: $DependencyReport"
    Write-Host "Artefactos:   $ArtifactList"
    Write-Host "Manifest:     $ManifestReport"
    Write-Host "Consumer R8:  $RulesReport"
    Write-Host ""
    Write-Host "No ejecuta assembleRelease ni modifica version.properties o reglas ProGuard."
}
finally {
    if (Test-Path -LiteralPath $InitScript) {
        Remove-Item -LiteralPath $InitScript -Force
    }
}
