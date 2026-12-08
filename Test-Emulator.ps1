#requires -Version 7.2
[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidatePattern('^emulator-\d+$')][string]$Serial,
    [ValidateSet('WebBoundaryTest','NotificationActionTest','GatewayBrowserTest','AdaptiveResizeTest','GatewayLifecycleTest','AdaptiveLayoutTest','KeyboardNavigationTest','TypingControlsTest','CaretTypingTest','PhoneFeedbackTest','BackgroundSessionTest','VncChallengeTest','InvalidPointerTest','PasswordStorageTest','MaintenanceLoginTest','MaintenanceOverlayTest','ChromeLifecycleTest','ProtectedStorageTest','RecordingRegressionTest','ReleaseReadinessTest','RenderingAudioTest','TrackpadGestureTest','ViewportIntegrationTest')]
    [string[]]$Classes=@('PhoneFeedbackTest','BackgroundSessionTest','VncChallengeTest','InvalidPointerTest','PasswordStorageTest','MaintenanceLoginTest','MaintenanceOverlayTest','ChromeLifecycleTest','ProtectedStorageTest','RecordingRegressionTest','ReleaseReadinessTest','RenderingAudioTest','TrackpadGestureTest','ViewportIntegrationTest'),
    [switch]$SkipInstall
)
$ErrorActionPreference='Stop'
try {
    $sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{$env:ANDROID_SDK_ROOT}
    if(!$sdk){throw 'Set ANDROID_HOME to the installed Android SDK.'}
    $adb=Join-Path $sdk ('platform-tools/'+$(if($IsWindows){'adb.exe'}else{'adb'}))
    $output=Join-Path $PSScriptRoot 'app/build/reports/emulator'
    New-Item -ItemType Directory -Path $output -Force | Out-Null
    function Device([string[]]$Arguments,[int]$Timeout=180){
        $info=[Diagnostics.ProcessStartInfo]::new($adb)
        $info.UseShellExecute=$false;$info.CreateNoWindow=$true
        $info.RedirectStandardOutput=$true;$info.RedirectStandardError=$true
        foreach($arg in @('-s',$Serial)+$Arguments){$info.ArgumentList.Add($arg)}
        $process=[Diagnostics.Process]::Start($info)
        $stdout=$process.StandardOutput.ReadToEndAsync();$stderr=$process.StandardError.ReadToEndAsync()
        if(!$process.WaitForExit($Timeout*1000)){$process.Kill();throw 'Device command timed out.'}
        $text=$stdout.GetAwaiter().GetResult()+$stderr.GetAwaiter().GetResult()
        if($process.ExitCode -ne 0){throw $text}
        return $text
    }
    if((Device @('get-state')).Trim() -ne 'device'){throw 'The specified emulator is not online.'}
    if(!$SkipInstall){foreach($path in @('app/build/outputs/apk/releaseCheck/app-releaseCheck.apk','app/build/outputs/apk/androidTest/releaseCheck/app-releaseCheck-androidTest.apk')){
        $file=Join-Path $PSScriptRoot $path
        if(!(Test-Path -LiteralPath $file)){throw "Build releaseCheck first. Missing $path"}
        Device @('install','--no-incremental','--no-streaming','-r',$file) | Out-Null
    }}
    if([int](Device @('shell','getprop','ro.build.version.sdk')).Trim() -ge 37){Device @('shell','pm','grant','dev.guacandroid.releasecheck','android.permission.ACCESS_LOCAL_NETWORK') | Out-Null}
    if([int](Device @('shell','getprop','ro.build.version.sdk')).Trim() -ge 33){Device @('shell','pm','grant','dev.guacandroid.releasecheck','android.permission.POST_NOTIFICATIONS') | Out-Null}
    # Separate instrumentation processes isolate the application-owned account model and UI caches.
    foreach($class in $Classes){
        $limit=if($class -eq 'AdaptiveLayoutTest'){600}elseif($class -eq 'PhoneFeedbackTest'){360}else{240}
        $text=Device @('shell','am','instrument','-w','-r','-e','screenshots','false','-e','fixtureBase','https://10.0.2.2:8786/','-e','class',"dev.guacandroid.$class",'dev.guacandroid.releasecheck.test/androidx.test.runner.AndroidJUnitRunner') $limit
        $text | Set-Content -LiteralPath (Join-Path $output "$class.log")
        if($text -notmatch 'OK \(\d+ tests?\)'){throw "$class failed; inspect app/build/reports/emulator/$class.log"}
        Write-Output "PASS $class"
    }
    exit 0
}catch{Write-Error $_ -ErrorAction Continue;exit 1}
