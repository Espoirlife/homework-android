# Run :mcp-gateway:installDist first. Requires a Windows x64 JDK 17 with jpackage.
$ErrorActionPreference = 'Stop'
$inputDir = Join-Path $PSScriptRoot 'build/install/mcp-gateway/lib'
$dest = Join-Path $PSScriptRoot ('build/windows/' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
$image = Join-Path $dest 'Homework-MCP'
if (!(Test-Path "$inputDir/mcp-gateway.jar")) { throw 'Run gradlew.bat :mcp-gateway:installDist first.' }
New-Item -Type Directory -Path $dest | Out-Null
& jpackage --type app-image --name Homework-MCP --app-version 0.1.0 --win-console `
    --input $inputDir --main-jar mcp-gateway.jar --main-class com.hwt.gateway.MainKt `
    --add-modules java.base,java.logging,java.desktop,java.management,java.naming,jdk.crypto.ec,jdk.unsupported,jdk.charsets `
    --jlink-options '--strip-debug --no-man-pages --no-header-files' --dest $dest
if ($LASTEXITCODE -ne 0) { throw 'jpackage failed' }
Copy-Item "$PSScriptRoot/../docs/mcp-guide.md" "$image/README.md"
Copy-Item "$PSScriptRoot/../LICENSE" $image
@('@echo off','cd /d "%~dp0"','Homework-MCP.exe configure','pause') | Set-Content "$image/Configure.cmd" -Encoding Ascii
@{mcpServers=@{homework=@{command='C:\Tools\Homework-MCP\Homework-MCP.exe';args=@('serve','--demo')}}} | ConvertTo-Json -Depth 6 | Set-Content "$image/mcp.example.json" -Encoding Ascii
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = Join-Path $dest 'Homework-MCP-Windows-x64.zip'
[IO.Compression.ZipFile]::CreateFromDirectory($image, $zip, [IO.Compression.CompressionLevel]::Optimal, $true)
Write-Output $zip
