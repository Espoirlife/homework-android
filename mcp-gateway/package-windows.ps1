# Build :mcp-desktop:installDist first, on Windows x64 with JDK 17.
$ErrorActionPreference = 'Stop'
$desktop = Join-Path $PSScriptRoot '../mcp-desktop/build'
$inputDir = Join-Path $desktop 'install/mcp-desktop/lib'
$icon = Join-Path $desktop 'homework.ico'
$dest = Join-Path $PSScriptRoot ('build/windows/' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
$image = Join-Path $dest 'Homework-MCP'
$gui = '作业统计 MCP 助手'
$version = '0.2.0'
foreach ($file in @("$inputDir/mcp-desktop.jar", "$inputDir/mcp-gateway.jar", $icon)) {
    if (!(Test-Path -LiteralPath $file)) { throw 'Run gradlew.bat :mcp-desktop:installDist first.' }
}
New-Item -Type Directory -Path $dest | Out-Null
$launcher = Join-Path $dest 'desktop.properties'
@('main-jar=mcp-desktop.jar','main-class=com.hwt.desktop.DesktopKt','win-console=false') | Set-Content $launcher -Encoding Ascii
& jpackage --type app-image --name Homework-MCP --app-version $version --win-console --icon $icon `
    --input $inputDir --main-jar mcp-gateway.jar --main-class com.hwt.gateway.MainKt `
    --add-launcher "$gui=$launcher" `
    --add-modules java.base,java.logging,java.desktop,java.management,java.naming,jdk.crypto.ec,jdk.unsupported,jdk.charsets `
    --jlink-options '--strip-debug --no-man-pages --no-header-files' --dest $dest
if ($LASTEXITCODE -ne 0) { throw 'jpackage failed' }
# Keep GUI-only jars off the stdio launcher classpath.
$cfg = "$image/app/Homework-MCP.cfg"
$entries = Get-Content -LiteralPath $cfg -Encoding UTF8 | Where-Object { $_ -notmatch '(mcp-desktop|flatlaf-[^\\]+)\.jar$' }
[IO.File]::WriteAllLines($cfg, [string[]]$entries, [Text.UTF8Encoding]::new($false))
Copy-Item "$PSScriptRoot/../docs/使用说明.html" $image
Copy-Item "$PSScriptRoot/../LICENSE" $image
Copy-Item "$PSScriptRoot/THIRD-PARTY.txt" "$image/app"
Add-Type -AssemblyName System.IO.Compression.FileSystem
$flat = Get-ChildItem "$inputDir/flatlaf-*.jar"
$jar = [IO.Compression.ZipFile]::OpenRead($flat.FullName)
try { [IO.Compression.ZipFileExtensions]::ExtractToFile($jar.GetEntry('META-INF/LICENSE'), "$image/app/Apache-2.0.txt") }
finally { $jar.Dispose() }
# Verify the PE subsystem flags, not just the two filenames.
function Check-Subsystem($path, $expected) {
    $bytes = [IO.File]::ReadAllBytes($path)
    $pe = [BitConverter]::ToInt32($bytes, 60)
    if ([BitConverter]::ToUInt16($bytes, $pe+4) -ne 0x8664 -or [BitConverter]::ToUInt16($bytes, $pe+92) -ne $expected) {
        throw "Unexpected architecture or subsystem: $path"
    }
}
Check-Subsystem "$image/$gui.exe" 2
Check-Subsystem "$image/Homework-MCP.exe" 3
$zip = Join-Path $dest 'Homework-MCP-Windows-x64.zip'
[IO.Compression.ZipFile]::CreateFromDirectory($image, $zip, [IO.Compression.CompressionLevel]::Optimal, $true)
Write-Output $zip
