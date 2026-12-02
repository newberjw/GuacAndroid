#Requires -Version 7.2
[CmdletBinding()]param([ValidateSet('browser','editor','terminal','textarea')][string]$Application='browser',[ValidateSet('fit','fill','actual','custom')][string]$ViewMode='fit',[int]$ClickX=200,[int]$ClickY=100,[switch]$SkipInstall,[switch]$Automatic,[switch]$Continuous)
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
try{
 foreach($name in 'account','desktop'){Device @('push',"$runtime\LabSecrets\$name","$target/stock-$name")|Out-Null}
 $output=Device @('shell','am','instrument','-w','-r','-e','caretApp',$Application,'-e','viewMode',$ViewMode,'-e','automatic',$Automatic.ToString().ToLowerInvariant(),'-e','continuous',$Continuous.ToString().ToLowerInvariant(),'-e','clickX',[string]$ClickX,'-e','clickY',[string]$ClickY,'-e','class','dev.guacandroid.CaretLabTest','dev.guacandroid.releasecheck.test/androidx.test.runner.AndroidJUnitRunner')
 $dir=Join-Path $PSScriptRoot 'app/build/reports/caret';[IO.Directory]::CreateDirectory($dir)|Out-Null
 $label="$Application-$ViewMode-v1.0.7$($Automatic ? '-automatic' : '')"
 $output|Set-Content (Join-Path $dir "$label-instrumentation.log")
 Device @('pull',"$target/caret-results-$Application.txt",(Join-Path $dir "$label.txt"))|Out-Null
 if(($output -join [Environment]::NewLine) -notmatch 'OK \(1 test\)'){throw "Caret assessment failed: app/build/reports/caret/$label-instrumentation.log"}
 $finalWindow=& wsl -d GuacAndroidLab -u root -- docker exec -u lab -e DISPLAY=:1 guacandroid_stock_lab-target-1 xdotool getwindowfocus getwindowname
 if($LASTEXITCODE -or ($finalWindow -join '') -notmatch [regex]::Escape($expected)){throw 'Application focus changed during assessment; do not attribute these measurements to the requested application'}
 Get-Content (Join-Path $dir "$label.txt")
}finally{Device @('shell','rm','-f',"$target/stock-account","$target/stock-desktop","$target/caret-results-$Application.txt")|Out-Null}
