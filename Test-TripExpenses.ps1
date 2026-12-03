# Launches the signed APK in the workspace's Android emulator.
$ErrorActionPreference = 'Stop'

$toolchain = Join-Path $PSScriptRoot '.android-toolchain'
$sdk = Join-Path $toolchain 'sdk'
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$emulator = Join-Path $sdk 'emulator\emulator.exe'
$apk = Join-Path $PSScriptRoot 'TripExpenses.apk'
$avd = 'TripExpensesApi35'
$serial = 'emulator-5554'
$env:ANDROID_HOME = $sdk
$env:ANDROID_USER_HOME = Join-Path $toolchain 'android-user'
$env:ANDROID_AVD_HOME = Join-Path $toolchain 'avd'

foreach ($path in @($adb, $emulator, $apk, (Join-Path $env:ANDROID_AVD_HOME "$avd.ini"))) {
    if (!(Test-Path -LiteralPath $path)) {
        throw "Missing $path. See 'Test on Windows' in README.md for the Android Studio option."
    }
}

function Invoke-Adb([string]$Arguments, [int]$TimeoutSeconds = 10) {
    # Bound each client call as well as the boot loop. A frozen guest can stall a shell command.
    $process = [Diagnostics.Process]::new()
    $process.StartInfo.FileName = $adb
    $process.StartInfo.Arguments = $Arguments
    $process.StartInfo.UseShellExecute = $false
    $process.StartInfo.CreateNoWindow = $true
    $process.StartInfo.RedirectStandardOutput = $true
    $process.StartInfo.RedirectStandardError = $true
    try {
        [void]$process.Start()
        $stdout = $process.StandardOutput.ReadToEndAsync()
        $stderr = $process.StandardError.ReadToEndAsync()
        if (!$process.WaitForExit($TimeoutSeconds * 1000)) {
            if (!$process.HasExited) { $process.Kill() }
            return @{ ExitCode = -1; Text = "ADB timed out after $TimeoutSeconds seconds." }
        }
        return @{ ExitCode = $process.ExitCode; Text = ($stdout.Result + "`n" + $stderr.Result).Trim() }
    } finally {
        $process.Dispose()
    }
}

function Get-EmulatorName {
    $result = Invoke-Adb "-s $serial emu avd name" 5
    if ($result.ExitCode -eq 0) { return ($result.Text -split '\r?\n')[0].Trim() }
}

function Start-TestEmulator {
    Write-Host 'Opening the Android emulator from a cold boot. This can take a minute or two.'
    Start-Process -FilePath $emulator -WindowStyle Normal -ArgumentList (
        "-avd $avd -port 5554 -no-snapshot-load -no-snapshot-save -no-audio -gpu swiftshader_indirect"
    ) -RedirectStandardOutput (Join-Path $toolchain 'desktop-emulator.log') `
      -RedirectStandardError (Join-Path $toolchain 'desktop-emulator-error.log')
}

function Wait-ForAndroid([int]$TimeoutSeconds) {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    $readyChecks = 0
    do {
        $state = Invoke-Adb "-s $serial get-state" 5
        if ($state.ExitCode -eq 0 -and $state.Text -eq 'device') {
            $boot = Invoke-Adb "-s $serial shell getprop sys.boot_completed" 5
            if ($boot.ExitCode -eq 0 -and $boot.Text -eq '1') {
                $packages = Invoke-Adb "-s $serial shell pm path android" 5
                if ($packages.ExitCode -eq 0 -and $packages.Text -match '^package:') {
                    $readyChecks++
                    if ($readyChecks -eq 2) { return $true }
                    Start-Sleep -Seconds 2
                    continue
                }
            }
        }
        $readyChecks = 0
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    return $false
}

function Restart-TestEmulator {
    # Restart only this AVD, and keep its installed apps and data.
    $name = Get-EmulatorName
    if ($name -and $name -ne $avd) { throw "Port 5554 belongs to $name. Close that emulator and rerun this script." }
    if ($name -eq $avd) {
        $shutdown = Invoke-Adb "-s $serial emu kill" 10
        if ($shutdown.ExitCode -ne 0) { throw "Could not restart $avd. Close its window and rerun the script." }
    }
    $deadline = (Get-Date).AddSeconds(20)
    while (((Invoke-Adb 'devices' 5).Text -match "(?m)^$serial\s") -and (Get-Date) -lt $deadline) {
        Start-Sleep -Seconds 1
    }
    if ((Invoke-Adb 'devices' 5).Text -match "(?m)^$serial\s") {
        throw "The emulator is still offline. Close its window and rerun the script."
    }
    Start-TestEmulator
}

$server = Invoke-Adb '-L tcp:127.0.0.1:5037 start-server' 20
if ($server.ExitCode -ne 0) { throw "Could not start the local Android Debug Bridge. $($server.Text)" }
$devices = Invoke-Adb 'devices'
if ($devices.ExitCode -ne 0) { throw "Could not list Android devices. $($devices.Text)" }
$name = Get-EmulatorName
if ($name -and $name -ne $avd) { throw "Port 5554 belongs to $name. Close that emulator and rerun this script." }
$alreadyRunning = $name -or ($devices.Text -match "(?m)^$serial\s")
if (!$alreadyRunning) { Start-TestEmulator }

for ($attempt = 0; $attempt -lt 2; $attempt++) {
    $bootTimeout = if ($alreadyRunning -and $attempt -eq 0) { 35 } else { 180 }
    if (Wait-ForAndroid $bootTimeout) {
        if ((Get-EmulatorName) -ne $avd) { throw "Could not confirm $avd on $serial. No APK was installed." }
        Write-Host 'Android is ready. Installing Trip Expenses.'
        $install = Invoke-Adb "-s $serial install --no-streaming --no-incremental -r `"$apk`"" 90
        if ($install.ExitCode -eq 0) {
            [void](Invoke-Adb "-s $serial shell input keyevent KEYCODE_WAKEUP")
            [void](Invoke-Adb "-s $serial shell wm dismiss-keyguard")
            $launch = Invoke-Adb "-s $serial shell am start -W -n com.lifetools.tripexpenses/.MainActivity" 30
            if ($launch.ExitCode -eq 0 -and $launch.Text -match '(?m)^Status: ok') {
                Write-Host 'Trip Expenses is ready in the Android emulator.'
                return
            }
            $failure = "Android could not open Trip Expenses. $($launch.Text)"
            $details = $launch.Text
        } else {
            $failure = "Android could not install TripExpenses.apk. $($install.Text)"
            $details = $install.Text
        }
        if ($details -notmatch 'offline|closed|timed out|timeout|not found|no devices|transport|find service') { throw $failure }
    } else {
        $failure = 'Android did not become ready. See .android-toolchain\desktop-emulator-error.log for emulator startup errors.'
    }
    if ($attempt -eq 0) {
        Write-Host 'The emulator connection stalled. Restarting it once.'
        Restart-TestEmulator
    }
}
throw $failure
