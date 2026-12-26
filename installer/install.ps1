param([switch]$Remove, [string]$Shot)
$ErrorActionPreference = 'Continue'
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
[System.Windows.Forms.Application]::EnableVisualStyles()
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$ver = 'v2.7'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$work = Join-Path $env:LOCALAPPDATA 'xiaobao'
New-Item -ItemType Directory -Force $work | Out-Null
$adb = Join-Path $work 'platform-tools\adb.exe'
$navy = [Drawing.Color]::FromArgb(11,23,48); $gold = [Drawing.Color]::FromArgb(240,192,74); $blue = [Drawing.Color]::FromArgb(31,95,208)
function F($s, $st = 'Bold') { New-Object Drawing.Font('Microsoft JhengHei UI', $s, [Drawing.FontStyle]$st, [Drawing.GraphicsUnit]::Pixel) }
function Lbl($t, $y, $h, $size, $c) {
    $l = New-Object Windows.Forms.Label; $l.Text = $t; $l.SetBounds(40, $y, 820, $h); $l.Font = F $size; $l.ForeColor = $c; $l.TextAlign = 'MiddleCenter'; $form.Controls.Add($l); $l }
$form = New-Object Windows.Forms.Form
$form.Text = "小寶安裝程式 $ver"; $form.ClientSize = '900,620'; $form.BackColor = $navy; $form.StartPosition = 'CenterScreen'
$form.FormBorderStyle = 'FixedSingle'; $form.MaximizeBox = $false; $form.AutoScaleMode = 'None'
$title = Lbl $(if ($Remove) { '移除小寶' } else { '把小寶裝到平板' }) 24 60 40 ([Drawing.Color]::White)
$msg = Lbl $(if ($Remove) { "請用 USB 線接上平板，再按下面的按鈕。`n小寶和它的設定會從平板移除。" } else { "1. 用 USB 線把平板接上電腦`n2. 按「開始安裝」`n更新不用金鑰，原來的會留著" }) 96 210 27 ([Drawing.Color]::White)
$key = New-Object Windows.Forms.TextBox; $key.SetBounds(150, 330, 600, 44); $key.Font = F 26 'Regular'; $key.TextAlign = 'Center'; $key.UseSystemPasswordChar = $true
$key.Visible = $false; $form.Controls.Add($key)
$first = New-Object Windows.Forms.Button; $first.Text = '第一次裝才按這裡，輸入金鑰'; $first.SetBounds(225, 326, 450, 56); $first.Font = F 24; $first.ForeColor = [Drawing.Color]::White; $first.BackColor = $navy; $first.FlatStyle = 'Flat'; $first.Visible = -not $Remove
$first.Add_Click({ $first.Visible = $false; $key.Visible = $true; $key.Focus() }); $form.Controls.Add($first)
$go = New-Object Windows.Forms.Button; $go.Text = $(if ($Remove) { '開始移除' } else { '開始安裝' }); $go.SetBounds(270, 410, 360, 96)
$go.Font = F 36; $go.BackColor = $blue; $go.ForeColor = [Drawing.Color]::White; $go.FlatStyle = 'Flat'; $go.FlatAppearance.BorderSize = 0; $form.Controls.Add($go)
$by = Lbl "作者：ArchieKUO　　$ver" 555 40 22 $gold; $by.Font = F 22 'Bold, Italic'

function Say($t) { $msg.Text = $t; [Windows.Forms.Application]::DoEvents() }
function Nap($ms) { $e = (Get-Date).AddMilliseconds($ms); while ((Get-Date) -lt $e) { [Windows.Forms.Application]::DoEvents(); Start-Sleep -Milliseconds 40 } }
function Adb([string]$a, [int]$sec = 30) {
    $o = Join-Path $work 'out.txt'; $x = Join-Path $work 'err.txt'
    $p = Start-Process $adb -ArgumentList $a -NoNewWindow -PassThru -RedirectStandardOutput $o -RedirectStandardError $x
    $null = $p.Handle; $end = (Get-Date).AddSeconds($sec)
    while (-not $p.HasExited -and (Get-Date) -lt $end) { [Windows.Forms.Application]::DoEvents(); Start-Sleep -Milliseconds 60 }
    if (-not $p.HasExited) { try { $p.Kill() } catch {}; return 'TIMEOUT' }
    ((Get-Content $o -Raw -Encoding UTF8 -ErrorAction SilentlyContinue) + "`n" + (Get-Content $x -Raw -Encoding UTF8 -ErrorAction SilentlyContinue)).Trim()
}
function GetAdb {
    if (Test-Path $adb) { return $true }
    Say "第一次使用，正在下載 Google 官方的`n平板連線工具，請稍等…"
    $zip = Join-Path $work 'pt.zip'
    try {
        $w = New-Object Net.WebClient; $t = $w.DownloadFileTaskAsync('https://dl.google.com/android/repository/platform-tools-latest-windows.zip', $zip)
        while (-not $t.IsCompleted) { [Windows.Forms.Application]::DoEvents(); Start-Sleep -Milliseconds 80 }
        if ($t.IsFaulted) { throw $t.Exception }
        Expand-Archive $zip $work -Force; Remove-Item $zip
    } catch { }
    Test-Path $adb
}
# returns the tablet's serial number, or $null
function FindTablet {
    $null = Adb 'start-server' 40
    $end = (Get-Date).AddMinutes(3)
    while ((Get-Date) -lt $end -and $form.Visible) {
        $ready = @(); $asks = $false
        foreach ($l in ((Adb 'devices') -split "`r?`n")) {
            if ($l -match '^(\S+)\s+device$') { $ready += $Matches[1] } elseif ($l -match 'unauthorized') { $asks = $true }
        }
        foreach ($s in $ready) {
            if ((Adb "-s $s shell getprop ro.product.model") -match 'P022|P02|Z380') { return $s }
        }
        if ($asks) { Say "請看平板：`n勾選「一律允許」，再按「確定」" }
        elseif ($ready.Count) { Say "接到的不是那台華碩平板。`n請把手機的線拔掉，只接平板。" }
        else { Say "正在找平板…`n請確認線接好了、「USB 偵錯」有打開。" }
        Nap 1500
    }
    $null
}
# what the old version wrote down, for finding out what went wrong; never the key
function SaveLog($s) {
    try {
        $o = @("小寶安裝程式 $ver  $(Get-Date -Format 'yyyy-MM-dd HH:mm')")
        foreach ($c in 'getprop ro.product.model', 'getprop ro.board.platform', 'getprop ro.build.version.release', 'cat /proc/cpuinfo', 'cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq', 'dumpsys package app.xiaobao | grep versionName', 'dumpsys cpuinfo', 'dumpsys meminfo app.xiaobao', 'dumpsys battery', 'cat /system/etc/audio_effects.conf', 'cat /system/vendor/etc/audio_effects.conf', 'dumpsys media.audio_flinger', 'dumpsys wifi | grep -i rssi') { $o += "`r`n===== $c"; $o += (Adb "-s $s shell $c" 20) }
        foreach ($n in 'log.txt.old', 'log.txt') { $o += "`r`n===== $n"; $o += (Adb "-s $s shell cat /sdcard/Android/data/app.xiaobao/files/$n" 40) }
        $o += "`r`n===== log"; $o += (Adb "-s $s logcat -d -v time xiaobao:I AndroidRuntime:E AudioRecord:W AudioTrack:W AudioFlinger:W art:W *:S" 40)
        $t = ($o -join "`r`n") -replace 'AIza[0-9A-Za-z_\-]+', '(金鑰)' -replace 'key=[^\s&"]+', 'key=(金鑰)'
        [IO.File]::WriteAllText((Join-Path ([Environment]::GetFolderPath('Desktop')) '小寶紀錄.txt'), $t, (New-Object Text.UTF8Encoding $true)); $true
    } catch { $false }
}
function Done($t, $ok) { Say $t; $go.Enabled = $true; $go.Text = $(if ($ok) { '關閉' } else { '再試一次' }); $go.Tag = $ok }

$go.Add_Click({
    if ($go.Tag -eq $true) { $form.Close(); return }
    $k = $key.Text.Trim()
    if ($k -and $k -notmatch '^[A-Za-z0-9_.\-]{20,200}$') { Say "這個金鑰看起來不完整。`n請重新複製貼上，或先清空，之後在平板輸入。"; return }
    $go.Enabled = $false; $go.Text = '進行中…'; $first.Visible = $false
    if (-not (GetAdb)) { Done "下載連線工具失敗。`n請檢查電腦的網路，再試一次。" $false; return }
    $s = FindTablet
    if (-not $s) { Done "找不到平板。`n請看說明檔的「方法二」，不用這個程式也能裝。" $false; return }
    if ($Remove) {
        $r = Adb "-s $s uninstall app.xiaobao" 60
        if ($r -match 'Success') { Done "完成！小寶已經從平板移除。" $true } else { Done "移除沒成功，請拍這個畫面給 Claude：`n$r" $false }
        return
    }
    $apk = Get-ChildItem $here -Filter '*.apk' | Select-Object -First 1
    if (-not $apk) { Done "找不到安裝檔。`n請先把 zip 解壓縮，再執行。" $false; return }
    Say "找到平板了，先存下舊版的紀錄…"
    $saved = SaveLog $s
    Say "找到平板了，正在安裝小寶…`n大約一兩分鐘，不要拔線。"
    $tmp = Join-Path $work 'xiaobao.apk'; Copy-Item $apk.FullName $tmp -Force
    $r = Adb "-s $s install -r `"$tmp`"" 300
    if ($r -notmatch 'Success') { Done "安裝沒成功，請拍這個畫面給 Claude：`n$(($r -split "`n" | Select-Object -Last 2) -join "`n")" $false; return }
    Say '正在設定平板…'
    foreach ($c in 'pm grant app.xiaobao android.permission.RECORD_AUDIO', 'settings put global stay_on_while_plugged_in 0', 'settings put global wifi_sleep_policy 2', 'settings put system screen_off_timeout 60000') { $null = Adb "-s $s shell $c" 20 }
    $x = if ($k) { " --es key $k" } else { '' }
    $null = Adb "-s $s shell am start -n app.xiaobao/.MainActivity$x" 30
    $key.Text = ''; $key.Visible = $false
    Done ("完成！平板上應該已經打開小寶了。`n可以拔線試試看。" + $(if ($saved) { "`n`n桌面上的「小寶紀錄.txt」請傳給 Claude。" } else { "" })) $true
})
if ($Shot) { $form.Show(); Nap 500; $b = New-Object Drawing.Bitmap $form.Width, $form.Height; $form.DrawToBitmap($b, (New-Object Drawing.Rectangle 0, 0, $form.Width, $form.Height)); $b.Save($Shot); if (-not (GetAdb)) { exit 3 }; Write-Host (Adb 'version'); Write-Host (Adb 'devices' 40); $form.Close(); exit 0 }
[void]$form.ShowDialog()
if (Test-Path $adb) { $null = Start-Process $adb -ArgumentList 'kill-server' -WindowStyle Hidden }
