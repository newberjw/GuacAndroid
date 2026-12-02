#Requires -Version 7.2
# Reuses the prepared ReleaseCheck APKs and the isolated stock lab only.
[CmdletBinding()]param()
$ErrorActionPreference='Stop'
. "$PSScriptRoot\..\Manager\Initialize-Environment.ps1"
$serial=(& $managerPwsh -NoProfile -File "$PSScriptRoot\..\Manager\GuacAndroid.ps1" -Action Wait -Json -NoPrompt|ConvertFrom-Json).result
if($serial -notmatch '^emulator-\d+$'){throw 'Managed emulator unavailable'}
function Run([string]$Exe,[string[]]$Arguments,[int]$Seconds=180,[string]$InputText=''){
 $info=[Diagnostics.ProcessStartInfo]::new($Exe);$info.UseShellExecute=$false;$info.CreateNoWindow=$true;$info.RedirectStandardOutput=$true;$info.RedirectStandardError=$true;$info.RedirectStandardInput=$true
 foreach($a in $Arguments){$info.ArgumentList.Add($a)}
 $p=[Diagnostics.Process]::Start($info);$o=$p.StandardOutput.ReadToEndAsync();$e=$p.StandardError.ReadToEndAsync()
 try{if($InputText){$p.StandardInput.Write($InputText)};$p.StandardInput.Close();if(!$p.WaitForExit($Seconds*1000)){$p.Kill($true);throw 'Scoped test operation timed out'};if($p.ExitCode){throw 'Scoped test operation failed'};return $o.GetAwaiter().GetResult()}finally{$p.Dispose()}
}
$lab=@('-d','GuacAndroidLab','-u','root','--','docker','exec','-u','lab','-e','DISPLAY=:1','guacandroid_stock_lab-target-1')
$target='/sdcard/Android/data/dev.guacandroid.releasecheck/files'
$watch=$null
try{
 $body=[IO.File]::ReadAllText((Join-Path $PSScriptRoot 'tests/stock-passive.sh')).Replace("`r`n","`n")
 Run wsl.exe @('-d','GuacAndroidLab','-u','root','--','docker','exec','-i','-u','lab','guacandroid_stock_lab-target-1','sh','-c','cat > /tmp/guac-stock-passive.sh') 30 $body|Out-Null
 Run wsl.exe ($lab+@('sh','/tmp/guac-stock-passive.sh','start')) 30|Out-Null
 $info=[Diagnostics.ProcessStartInfo]::new('wsl.exe');$info.UseShellExecute=$false;$info.CreateNoWindow=$true;$info.RedirectStandardOutput=$true;$info.RedirectStandardError=$true
 foreach($a in $lab+@('sh','/tmp/guac-stock-passive.sh','watch')){$info.ArgumentList.Add($a)}
 $watch=[Diagnostics.Process]::Start($info)
 foreach($name in 'account','desktop'){Run $adb @('-s',$serial,'push',"$runtime\LabSecrets\$name","$target/stock-$name")|Out-Null}
 $out=Run $adb @('-s',$serial,'shell','am','instrument','-w','-r','-e','stockClipboard','true','-e','passiveStockInput','true','-e','class','dev.guacandroid.StockLabTest#signInOpenBothDesktopsAndReuseSavedPassword','dev.guacandroid.releasecheck.test/androidx.test.runner.AndroidJUnitRunner') 240
 $out|Set-Content (Join-Path $src 'app/build/reports/caret-response-stock-passive.log')
 if($out -notmatch 'OK \(1 test\)'){throw 'Stock regression failed; see its private instrumentation log'}
 if(!$watch.WaitForExit(5000) -or $watch.ExitCode){throw 'Stock clipboard fixture did not complete'}
 Run wsl.exe ($lab+@('sh','/tmp/guac-stock-passive.sh','verify')) 30
}finally{
 if($watch){if(!$watch.HasExited){$watch.Kill($true)};$watch.Dispose()}
 Run $adb @('-s',$serial,'shell','rm','-f',"$target/stock-account","$target/stock-desktop")|Out-Null
 Run wsl.exe ($lab+@('sh','/tmp/guac-stock-passive.sh','stop')) 30|Out-Null
}
