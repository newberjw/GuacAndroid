#Requires -Version 7.2
[CmdletBinding()]param([ValidateSet('browser','editor','terminal','textarea')][string]$Application='browser',[ValidateSet('fit','fill','actual','custom')][string]$ViewMode='fit',[int]$ClickX=200,[int]$ClickY=100,[switch]$SkipInstall,[switch]$Baseline109,[switch]$Baseline110,[switch]$Baseline111,[switch]$TrackingOff,[ValidateSet('default','crop')][string]$CaptureMode='default',[switch]$Automatic,[switch]$Continuous,[switch]$Measurement,[switch]$Performance,[switch]$GeckoReference,[switch]$Ordinary,[ValidateSet('full','roi','none')][string]$SampleMode='full',[ValidateRange(30,500)][int]$KeyDelay=110,[ValidateRange(3,25)][int]$TextRepeats=7,[switch]$Immediate,[switch]$Extended,[switch]$PanRecovery,[switch]$OrdinaryTerminal,[ValidateSet('bar','block','underline')][string]$OracleShape='bar',[ValidatePattern('^[A-Za-z0-9_-]+$')][string]$Tag='v1.0.7')
$ErrorActionPreference='Stop'
if((@($Baseline109,$Baseline110,$Baseline111)|Where-Object {$_}).Count -gt 1){throw 'Select only one historical tracker'}
. "$PSScriptRoot\..\Manager\Initialize-Environment.ps1"
$window=& wsl -d GuacAndroidLab -u root -- docker exec -u lab -e DISPLAY=:1 guacandroid_stock_lab-target-1 xdotool getwindowfocus getwindowname
$expected=switch($Application){browser{'Mozilla Firefox'};textarea{'Mozilla Firefox'};editor{'Mousepad'};terminal{'CaretTerminal'}}
if($LASTEXITCODE -or ($window -join '') -notmatch [regex]::Escape($expected)){throw 'Focus the intended disposable test application before running this assessment'}
& wsl -d GuacAndroidLab -u root -- docker exec -u lab -e DISPLAY=:1 guacandroid_stock_lab-target-1 xdotool getwindowfocus windowraise
if($LASTEXITCODE){throw 'Could not raise the intended disposable application above overlapping windows'}
$serial=(& $managerPwsh -NoProfile -File "$PSScriptRoot\..\Manager\GuacAndroid.ps1" -Action Wait -Json -NoPrompt|ConvertFrom-Json).result
if($serial -notmatch '^emulator-\d+$'){throw 'Managed emulator is not running'}
function Device([string[]]$Arguments){
 $info=[Diagnostics.ProcessStartInfo]::new($adb);$info.UseShellExecute=$false;$info.CreateNoWindow=$true;$info.RedirectStandardOutput=$true;$info.RedirectStandardError=$true
 foreach($value in @('-s',$serial)+$Arguments){$info.ArgumentList.Add($value)}
 $process=[Diagnostics.Process]::Start($info);$stdout=$process.StandardOutput.ReadToEndAsync();$stderr=$process.StandardError.ReadToEndAsync()
 try{if(!$process.WaitForExit(180000)){$process.Kill();throw 'Scoped ADB operation timed out'};if($process.ExitCode){throw 'Scoped ADB operation failed'};return $stdout.GetAwaiter().GetResult()}finally{$process.Dispose()}
}
if(!$SkipInstall){foreach($file in @('app/build/outputs/apk/releaseCheck/app-releaseCheck.apk','app/build/outputs/apk/androidTest/releaseCheck/app-releaseCheck-androidTest.apk')){Device @('install','--no-incremental','--no-streaming','-r',(Join-Path $PSScriptRoot $file))|Out-Null}}
$target='/sdcard/Android/data/dev.guacandroid.releasecheck/files'
Device @('shell','mkdir','-p',$target)|Out-Null
$oracle=@{X=0;Y=0;WIDTH=0;HEIGHT=0}
if($OrdinaryTerminal){
 if($Application -ne 'terminal'){throw 'Ordinary terminal reference requires the passive terminal'}
 $geometry=& wsl -d GuacAndroidLab -u root --exec docker exec -u lab -e DISPLAY=:1 guacandroid_stock_lab-target-1 xdotool getwindowfocus getwindowgeometry --shell
 if($LASTEXITCODE){throw 'Independent terminal bounds unavailable'}
 foreach($line in $geometry){if($line -match '^(X|Y|WIDTH|HEIGHT)=(\d+)$'){$oracle[$Matches[1]]=[int]$Matches[2]}}
 if(!$oracle.WIDTH -or !$oracle.HEIGHT){throw 'Invalid terminal bounds'}
}
$referenceProcess=$null
$baseline='none'
try{
 if($Baseline109 -or $Baseline110 -or $Baseline111){
  $baseline=if($Baseline111){'3a815b13310f1a8eeb5a007962bfa4f44f1f6805'}elseif($Baseline110){'2e7de3ea3a3d86dc7a3fd9acfaa525b8fa86952d'}else{'e5d36862ad895843dcc3f59186c6a31c993d4a99'}
  $historical=@();foreach($file in @('caret.js','typing.js')){$part=& $git -C $src show "${baseline}:app/src/main/assets/session/$file";if($LASTEXITCODE){throw 'Historical tracker unavailable'};$historical+=($part -join "`n")}
  # Retain the original class identities so the independent measurement wrappers
  # observe the historical methods too. Never change the normal APK or renderer.
  $body=($historical -join "`n").Replace('class GuacCaret {','class HistoricalCaret {').Replace('GuacCaret.capture=function','HistoricalCaret.capture=function').Replace('class GuacTyping {','class HistoricalTyping {').Replace('globalThis.GuacCaret=GuacCaret;','').Replace('globalThis.GuacTyping=GuacTyping;','')
  $code="(()=>{`n"+$body+';for(const [current,old] of [[GuacCaret,HistoricalCaret],[GuacTyping,HistoricalTyping]])for(const [key,value] of Object.entries(Object.getOwnPropertyDescriptors(old.prototype)))if(key!=="constructor")Object.defineProperty(current.prototype,key,value);GuacCaret.capture=HistoricalCaret.capture;window.__typing.detector=new GuacCaret();window.__typing.clear();return JSON.stringify({baseline:"1.0.9"});})()'
  $code=$code.Replace('baseline:"1.0.9"',('baseline:"'+$baseline+'"'))
  $file=Join-Path $src 'app/build/caret-baseline109.js';[IO.File]::WriteAllText($file,$code,[Text.UTF8Encoding]::new($false));Device @('push',$file,"$target/caret-baseline109.js")|Out-Null
 }
 if($GeckoReference -or $Performance){
  $info=[Diagnostics.ProcessStartInfo]::new($node);$info.UseShellExecute=$false;$info.CreateNoWindow=$true;$info.RedirectStandardInput=$true;$info.RedirectStandardOutput=$true;$info.RedirectStandardError=$true
  $info.ArgumentList.Add((Join-Path $PSScriptRoot 'tests/caret-oracle/reference-bridge.cjs'))
  $info.Environment['CARET_REFERENCE_APP']=$Application
  $info.Environment['CARET_PERFORMANCE']=$Performance.ToString().ToLowerInvariant()
  if($Ordinary){$info.Environment['CARET_REFERENCE_THEME']='ordinary'}
  $referenceProcess=[Diagnostics.Process]::Start($info);$referenceError=$referenceProcess.StandardError.ReadToEndAsync();$ready=$referenceProcess.StandardOutput.ReadLineAsync()
  if(!$ready.Wait(10000) -or $ready.Result -ne 'reference-ready'){throw 'Independent browser reference failed to start'}
 }
 foreach($name in 'account','desktop'){Device @('push',"$runtime\LabSecrets\$name","$target/stock-$name")|Out-Null}
 $output=Device @('shell','am','instrument','-w','-r','-e','oracleX',[string]$oracle.X,'-e','oracleY',[string]$oracle.Y,'-e','oracleWidth',[string]$oracle.WIDTH,'-e','oracleHeight',[string]$oracle.HEIGHT,'-e','ordinaryTerminal',$OrdinaryTerminal.ToString().ToLowerInvariant(),'-e','oracleShape',$OracleShape,'-e','caretApp',$Application,'-e','viewMode',$ViewMode,'-e','automatic',$Automatic.ToString().ToLowerInvariant(),'-e','continuous',$Continuous.ToString().ToLowerInvariant(),'-e','panRecovery',$PanRecovery.ToString().ToLowerInvariant(),'-e','extended',$Extended.ToString().ToLowerInvariant(),'-e','measurement',$Measurement.ToString().ToLowerInvariant(),'-e','trackingOff',$TrackingOff.ToString().ToLowerInvariant(),'-e','expectedBaseline',$baseline,'-e','baseline109',($Baseline109 -or $Baseline110 -or $Baseline111).ToString().ToLowerInvariant(),'-e','captureMode',$CaptureMode,'-e','geckoReference',$GeckoReference.ToString().ToLowerInvariant(),'-e','performance',$Performance.ToString().ToLowerInvariant(),'-e','sampleMode',$SampleMode,'-e','textRepeats',[string]$TextRepeats,'-e','keyDelay',[string]$KeyDelay,'-e','immediate',$Immediate.ToString().ToLowerInvariant(),'-e','clickX',[string]$ClickX,'-e','clickY',[string]$ClickY,'-e','class','dev.guacandroid.CaretLabTest','dev.guacandroid.releasecheck.test/androidx.test.runner.AndroidJUnitRunner')
 $dir=Join-Path $PSScriptRoot 'app/build/reports/caret';[IO.Directory]::CreateDirectory($dir)|Out-Null
 $label="$Application-$ViewMode-$Tag$($Automatic ? '-automatic' : '')"
 $output|Set-Content (Join-Path $dir "$label-instrumentation.log")
 Device @('pull',"$target/caret-results-$Application.txt",(Join-Path $dir "$label.txt"))|Out-Null
 if(($output -join [Environment]::NewLine) -notmatch 'OK \(1 test\)'){throw "Caret assessment failed: app/build/reports/caret/$label-instrumentation.log"}
 $finalWindow=& wsl -d GuacAndroidLab -u root -- docker exec -u lab -e DISPLAY=:1 guacandroid_stock_lab-target-1 xdotool getwindowfocus getwindowname
 if($LASTEXITCODE -or ($finalWindow -join '') -notmatch [regex]::Escape($expected)){throw 'Application focus changed during assessment; do not attribute these measurements to the requested application'}
 Get-Content (Join-Path $dir "$label.txt")
}finally{if($referenceProcess){if(!$referenceProcess.HasExited){try{$referenceProcess.StandardInput.WriteLine('stop')}catch{}};if(!$referenceProcess.WaitForExit(5000)){$referenceProcess.Kill()};if($referenceError){$referenceError.GetAwaiter().GetResult() | Set-Content (Join-Path $src "app/build/reports/caret/reference-$Tag.log")};$referenceProcess.Dispose()};Device @('shell','rm','-f',"$target/stock-account","$target/stock-desktop","$target/caret-results-$Application.txt","$target/caret-baseline109.js")|Out-Null}
