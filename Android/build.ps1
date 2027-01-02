# PowerShell 7, Java 17, Android SDK 35 build tools, Eclipse compiler
[CmdletBinding()]
param(
  [Parameter(Mandatory)] [string] $AndroidJar,
  [Parameter(Mandatory)] [string] $BuildTools,
  [Parameter(Mandatory)] [string] $Ecj,
  [Parameter(Mandatory)] [string] $KeyStore,
  [Parameter(Mandatory)] [string] $OutputApk,
  [string] $Java = "java",
  [string] $WorkDir = [IO.Path]::GetTempPath(),
  [string] $KeyAlias = 'tiezhu'
)
$ErrorActionPreference = 'Stop'
if (-not $env:TIEZHU_KEY_PASS) { throw 'Set TIEZHU_KEY_PASS for your own PKCS12 signing key.' }
function Invoke-BuildTool([string] $Tool, [string[]] $ArgList) {
    & $Tool @ArgList
    if($LASTEXITCODE) { throw "Build tool failed: $Tool ($LASTEXITCODE)" }
}
$stage = Join-Path $WorkDir ("build-"+[guid]::NewGuid().ToString('N'))
$gen="$stage\gen"
$classes="$stage\classes"
$dex="$stage\dex"
New-Item -ItemType Directory -Force -Path $gen,$classes,$dex | Out-Null
$m = "$PSScriptRoot\app\src\main"
$aapt="$BuildTools\aapt.exe"
$raw="$stage\raw.apk"
Invoke-BuildTool $aapt @('package','-f','-M',"$m\AndroidManifest.xml",'-S',"$m\res",'-A',"$m\assets",'-J',$gen,'-I',$AndroidJar,'-F',$raw)
Invoke-BuildTool $Java @('-jar',$Ecj,'-1.8','-proc:none','-warn:none','-encoding','UTF-8','-classpath',$AndroidJar,'-d',$classes,$gen,"$m\java")
[IO.Compression.ZipFile]::CreateFromDirectory($classes, "$stage\code.jar")
Invoke-BuildTool $Java @('-cp',"$BuildTools\lib\d8.jar",'com.android.tools.r8.D8','--lib',$AndroidJar,'--min-api','26','--output',$dex,"$stage\code.jar")
Push-Location $dex
try { Invoke-BuildTool $aapt @('add',$raw,'classes.dex') } finally { Pop-Location }
Invoke-BuildTool "$BuildTools\zipalign.exe" @('-f','4',$raw,"$stage\aligned.apk")
Invoke-BuildTool $Java @('-jar',"$BuildTools\lib\apksigner.jar",'sign','--ks',$KeyStore,'--ks-key-alias',$KeyAlias,'--ks-pass','env:TIEZHU_KEY_PASS','--key-pass','env:TIEZHU_KEY_PASS','--v4-signing-enabled','false','--out',$OutputApk,"$stage\aligned.apk")
Write-Output "APK: $OutputApk"
