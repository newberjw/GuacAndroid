#requires -Version 7.2
[CmdletBinding()]
param([ValidateSet('Check','Candidate','Clean','Verify')][string]$Action='Check',[string]$Apk)
$ErrorActionPreference='Stop'
try {
    Set-Location $PSScriptRoot
    $wrapper=if($IsWindows){'.\gradlew.bat'}else{'./gradlew'}
    function Run-Gradle([string[]]$Tasks){& $wrapper --no-daemon @Tasks;if($LASTEXITCODE -ne 0){throw 'Gradle failed'}}
    if($Action -eq 'Clean'){Run-Gradle @('clean');exit 0}
    if($Action -eq 'Candidate' -and $env:GUAC_RELEASE_STORE){throw 'Candidate requires an unsigned build environment; clear GUAC_RELEASE_STORE first.'}
    if($Action -in @('Check','Candidate')){
        Run-Gradle @('assembleDebug','testDebugUnitTest','lintDebug','assembleRelease','lintRelease','releaseDependencyInventory')
        Run-Gradle @('-PtestBuildType=release','testReleaseUnitTest')
        & node --test @(Get-ChildItem -LiteralPath tests -Filter '*.test.cjs' -File | Sort-Object Name | ForEach-Object FullName)
        if($LASTEXITCODE -ne 0){throw 'JavaScript tests failed'}
    }
    if($Action -eq 'Candidate'){
        if($env:GUAC_RELEASE_STORE){throw 'Candidate creates unsigned review artifacts only; use the documented signing workflow after approval.'}
        $source='app/build/outputs/apk/release/app-release-unsigned.apk'
        & python tools/verify-apk.py $source
        if($LASTEXITCODE -ne 0){throw 'Artifact checks failed'}
        New-Item -ItemType Directory -Path dist -Force | Out-Null
        $config=Get-Content -LiteralPath 'app/build.gradle.kts' -Raw
        $version=[regex]::Match($config,'(?m)^\s*versionName\s*=\s*"([0-9.]+)"\s*$').Groups[1].Value
        $code=[regex]::Match($config,'(?m)^\s*versionCode\s*=\s*(\d+)\s*$').Groups[1].Value
        if(!$version -or !$code){throw 'Cannot identify the declared candidate version'}
        $target="dist/GuacAndroid-$version-$code-unsigned-NOT-FOR-DISTRIBUTION.apk"
        if(Test-Path -LiteralPath $target){throw 'Candidate already exists. Preserve it and identify a new output deliberately.'}
        Copy-Item -LiteralPath $source -Destination $target
        (Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash+'  '+(Split-Path $target -Leaf) | Set-Content "$target.sha256"
        Write-Output $target
    }
    if($Action -eq 'Verify'){
        if(!$Apk){throw 'Specify -Apk with an existing candidate APK'}
        & python tools/verify-apk.py $Apk
        if($LASTEXITCODE -ne 0){throw 'Artifact checks failed'}
        (Get-FileHash -LiteralPath $Apk -Algorithm SHA256).Hash
    }
}catch{Write-Error $_ -ErrorAction Continue;exit 1}
