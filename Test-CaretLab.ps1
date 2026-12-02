#Requires -Version 7.2
[CmdletBinding()]param([ValidateSet('browser','editor','terminal','textarea')][string]$Application='browser',[ValidateSet('fit','fill','actual','custom')][string]$ViewMode='fit',[int]$ClickX=200,[int]$ClickY=100,[switch]$SkipInstall,[switch]$Automatic,[switch]$Continuous,[switch]$Measurement,[switch]$GeckoReference,[switch]$Ordinary,[ValidateSet('full','roi','none')][string]$SampleMode='full',[ValidateRange(30,500)][int]$KeyDelay=110,[switch]$Immediate,[switch]$Extended,[ValidatePattern('^[A-Za-z0-9_-]+$')][string]$Tag='v1.0.7')
$ErrorActionPreference='Stop'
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
$referenceProcess=$null
try{
 if($GeckoReference){
  $info=[Diagnostics.ProcessStartInfo]::new($node);$info.UseShellExecute=$false;$info.CreateNoWindow=$true;$info.RedirectStandardInput=$true;$info.RedirectStandardOutput=$true;$info.RedirectStandardError=$true
  $info.ArgumentList.Add((Join-Path $PSScriptRoot 'tests/caret-oracle/reference-bridge.cjs'))
  $info.Environment['CARET_REFERENCE_APP']=$Application
  if($Ordinary){$info.Environment['CARET_REFERENCE_THEME']='ordinary'}
  $referenceProcess=[Diagnostics.Process]::Start($info);$ready=$referenceProcess.StandardOutput.ReadLineAsync()
  if(!$ready.Wait(10000) -or $ready.Result -ne 'reference-ready'){throw 'Independent browser reference failed to start'}
 }
 foreach($name in 'account','desktop'){Device @('push',"$runtime\LabSecrets\$name","$target/stock-$name")|Out-Null}
 $output=Device @('shell','am','instrument','-w','-r','-e','caretApp',$Application,'-e','viewMode',$ViewMode,'-e','automatic',$Automatic.ToString().ToLowerInvariant(),'-e','continuous',$Continuous.ToString().ToLowerInvariant(),'-e','extended',$Extended.ToString().ToLowerInvariant(),'-e','measurement',$Measurement.ToString().ToLowerInvariant(),'-e','geckoReference',$GeckoReference.ToString().ToLowerInvariant(),'-e','sampleMode',$SampleMode,'-e','keyDelay',[string]$KeyDelay,'-e','immediate',$Immediate.ToString().ToLowerInvariant(),'-e','clickX',[string]$ClickX,'-e','clickY',[string]$ClickY,'-e','class','dev.guacandroid.CaretLabTest','dev.guacandroid.releasecheck.test/androidx.test.runner.AndroidJUnitRunner')
 $dir=Join-Path $PSScriptRoot 'app/build/reports/caret';[IO.Directory]::CreateDirectory($dir)|Out-Null
 $label="$Application-$ViewMode-$Tag$($Automatic ? '-automatic' : '')"
 $output|Set-Content (Join-Path $dir "$label-instrumentation.log")
 Device @('pull',"$target/caret-results-$Application.txt",(Join-Path $dir "$label.txt"))|Out-Null
 if(($output -join [Environment]::NewLine) -notmatch 'OK \(1 test\)'){throw "Caret assessment failed: app/build/reports/caret/$label-instrumentation.log"}
 $finalWindow=& wsl -d GuacAndroidLab -u root -- docker exec -u lab -e DISPLAY=:1 guacandroid_stock_lab-target-1 xdotool getwindowfocus getwindowname
 if($LASTEXITCODE -or ($finalWindow -join '') -notmatch [regex]::Escape($expected)){throw 'Application focus changed during assessment; do not attribute these measurements to the requested application'}
 Get-Content (Join-Path $dir "$label.txt")
}finally{if($referenceProcess){if(!$referenceProcess.HasExited){try{$referenceProcess.StandardInput.WriteLine('stop')}catch{}};if(!$referenceProcess.WaitForExit(5000)){$referenceProcess.Kill()};$referenceProcess.Dispose()};Device @('shell','rm','-f',"$target/stock-account","$target/stock-desktop","$target/caret-results-$Application.txt")|Out-Null}
