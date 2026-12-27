param(
    [string]$ReportDirectory = ".\app\build\outputs\mapping\release",
    [string]$OutputPath = ".\app\build\reports\r8-audit\r8-audit-summary.txt",
    [string]$PackagePrefix = "com.danielitocode.facturador.",
    [int]$MaxEvidence = 120
)

$ErrorActionPreference = "Stop"

if (!(Test-Path -LiteralPath $ReportDirectory -PathType Container)) {
    throw "R8 report directory not found: $ReportDirectory"
}

$files = @{
    Mapping       = Join-Path $ReportDirectory "mapping.txt"
    Seeds         = Join-Path $ReportDirectory "seeds.txt"
    Usage         = Join-Path $ReportDirectory "usage.txt"
    Configuration = Join-Path $ReportDirectory "configuration.txt"
    MissingRules  = Join-Path $ReportDirectory "missing_rules.txt"
}

$parent = Split-Path -Parent $OutputPath
if ($parent -and !(Test-Path -LiteralPath $parent)) {
    New-Item -ItemType Directory -Path $parent -Force | Out-Null
}

$writer = New-Object System.IO.StreamWriter(
    $OutputPath,
    $false,
    (New-Object System.Text.UTF8Encoding($false))
)

function Write-Section([string]$Title) {
    $writer.WriteLine("")
    $writer.WriteLine("=== $Title ===")
}

function Write-FileInfo([string]$Name, [string]$Path) {
    if (Test-Path -LiteralPath $Path -PathType Leaf) {
        $file = Get-Item -LiteralPath $Path
        $hash = (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash
        $writer.WriteLine("$Name | $($file.Length) bytes | SHA256 $hash")
    }
    else {
        $writer.WriteLine("$Name | NOT FOUND")
    }
}

function Test-AppPackage([string]$Value) {
    return $Value.StartsWith($PackagePrefix, [StringComparison]::Ordinal)
}

try {
    $writer.WriteLine("SOLUX ANDROID R8 AUDIT")
    $writer.WriteLine("Date: $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')")
    $writer.WriteLine("Report directory: $((Resolve-Path $ReportDirectory).Path)")
    $writer.WriteLine("Package prefix: $PackagePrefix")

    Write-Section "FILES"
    foreach ($name in @("Mapping", "Seeds", "Usage", "Configuration", "MissingRules")) {
        Write-FileInfo $name $files[$name]
    }

    Write-Section "MAPPING"
    if (Test-Path -LiteralPath $files.Mapping -PathType Leaf) {
        $totalClasses = 0
        $appClasses = 0
        $appPreserved = 0
        $appRenamed = 0
        $evidence = New-Object 'System.Collections.Generic.List[string]'
        $reader = [System.IO.File]::OpenText($files.Mapping)

        try {
            while (($line = $reader.ReadLine()) -ne $null) {
                if ($line -match '^(\S+)\s+->\s+(\S+):$') {
                    $original = $Matches[1]
                    $obfuscated = $Matches[2]
                    $totalClasses++

                    if (Test-AppPackage $original) {
                        $appClasses++
                        if ($original -ceq $obfuscated) {
                            $appPreserved++
                        }
                        else {
                            $appRenamed++
                        }

                        if ($original -match '(ViewModel|Worker|Database|Dao|Entity|Dto|Serializer|Module|Activity|Application|Repository|DataSource)' -and $evidence.Count -lt $MaxEvidence) {
                            $evidence.Add("$original -> $obfuscated")
                        }
                    }
                }
            }
        }
        finally {
            $reader.Dispose()
        }

        $writer.WriteLine("Mapped classes total: $totalClasses")
        $writer.WriteLine("Application package classes: $appClasses")
        $writer.WriteLine("Application classes preserving names: $appPreserved")
        $writer.WriteLine("Application classes renamed: $appRenamed")
        $writer.WriteLine("Relevant class mappings (max $MaxEvidence):")
        foreach ($item in $evidence) { $writer.WriteLine("  $item") }
    }
    else {
        $writer.WriteLine("mapping.txt not found.")
    }

    foreach ($kind in @("Seeds", "Usage")) {
        Write-Section $kind.ToUpperInvariant()
        $path = $files[$kind]

        if (!(Test-Path -LiteralPath $path -PathType Leaf)) {
            $writer.WriteLine("$kind file not found.")
            continue
        }

        $matchingLines = 0
        $evidence = New-Object 'System.Collections.Generic.List[string]'
        $reader = [System.IO.File]::OpenText($path)

        try {
            while (($line = $reader.ReadLine()) -ne $null) {
                if ($line.IndexOf($PackagePrefix, [StringComparison]::Ordinal) -ge 0) {
                    $matchingLines++
                    if ($evidence.Count -lt $MaxEvidence) {
                        $evidence.Add($line)
                    }
                }
            }
        }
        finally {
            $reader.Dispose()
        }

        $writer.WriteLine("Lines containing application package: $matchingLines")
        $writer.WriteLine("Evidence (max $MaxEvidence):")
        foreach ($item in $evidence) { $writer.WriteLine("  $item") }
    }

    Write-Section "CONFIGURATION"
    if (Test-Path -LiteralPath $files.Configuration -PathType Leaf) {
        $patterns = @(
            'com\.danielitocode\.facturador',
            'ViewModel',
            'AndroidViewModel',
            'RoomDatabase',
            'RoomDatabaseConstructor',
            'Serializable',
            'SyncWorker',
            'HttpClientEngineContainer',
            'KoinComponent',
            'Parcelable',
            'BuildConfig',
            'enum',
            'dontwarn'
        )

        $reader = [System.IO.File]::OpenText($files.Configuration)
        $matchedLines = 0
        try {
            while (($line = $reader.ReadLine()) -ne $null) {
                foreach ($pattern in $patterns) {
                    if ($line -match $pattern) {
                        $writer.WriteLine($line)
                        $matchedLines++
                        break
                    }
                }
            }
        }
        finally {
            $reader.Dispose()
        }
        $writer.WriteLine("Relevant configuration lines: $matchedLines")
    }
    else {
        $writer.WriteLine("configuration.txt not found.")
    }

    Write-Section "MISSING RULES"
    if (Test-Path -LiteralPath $files.MissingRules -PathType Leaf) {
        $reader = [System.IO.File]::OpenText($files.MissingRules)
        $lineCount = 0
        try {
            while (($line = $reader.ReadLine()) -ne $null) {
                $lineCount++
                if ($lineCount -le $MaxEvidence) { $writer.WriteLine($line) }
            }
        }
        finally {
            $reader.Dispose()
        }
        $writer.WriteLine("Total lines: $lineCount")
        if ($lineCount -gt $MaxEvidence) {
            $writer.WriteLine("Output truncated to $MaxEvidence lines.")
        }
    }
    else {
        $writer.WriteLine("missing_rules.txt not found.")
    }

    Write-Section "END"
    $writer.WriteLine("Audit completed.")
}
finally {
    $writer.Dispose()
}

Write-Host "Summary generated: $OutputPath"
Get-Item -LiteralPath $OutputPath | Select-Object FullName, Length
