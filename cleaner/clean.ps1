param([switch]$Restore, [string]$Shot, [string]$FakeAdb)
$ErrorActionPreference = 'Continue'
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
[System.Windows.Forms.Application]::EnableVisualStyles()
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$ver = 'v1.0'
$work = Join-Path $env:LOCALAPPDATA 'xiaobao'
New-Item -ItemType Directory -Force $work | Out-Null
$adb = if ($FakeAdb) { $FakeAdb } else { Join-Path $work 'platform-tools\adb.exe' }
$log = Join-Path $work 'cleaned.txt'
$navy = [Drawing.Color]::FromArgb(11,23,48); $gold = [Drawing.Color]::FromArgb(240,192,74); $blue = [Drawing.Color]::FromArgb(31,95,208)
$row = [Drawing.Color]::FromArgb(24,42,78); $white = [Drawing.Color]::White; $dim = [Drawing.Color]::FromArgb(170,185,210)

# pattern | name | ticked beforehand (1) or not (0). First match wins.
$known = @'
^com\.amazon\.kindle|Kindle 電子書|1
^com\.amazon\.mShop|Amazon 購物|1
^com\.amazon\.|Amazon 其他|1
zinio|Zinio 電子雜誌|1
tripadvisor|TripAdvisor 旅遊|1
freegame|Free Games 遊戲|1
gameloft|Gameloft 遊戲|1
wildtangent|WildTangent 遊戲|1
^com\.facebook\.|Facebook|1
^com\.instagram|Instagram|1
flipboard|Flipboard 新聞|1
^com\.evernote|Evernote 筆記|1
cleanmaster|Clean Master|1
puffin|Puffin 瀏覽器|1
^com\.android\.chrome$|Chrome 瀏覽器|1
^com\.google\.android\.youtube$|YouTube|1
^com\.google\.android\.apps\.youtube|YouTube 其他|1
^com\.google\.android\.music$|Google 音樂|1
^com\.google\.android\.videos$|Google 影片|1
^com\.google\.android\.apps\.books$|Google 圖書|1
^com\.google\.android\.apps\.magazines$|Google 書報攤|1
^com\.google\.android\.play\.games$|Google Play 遊戲|1
^com\.google\.android\.apps\.plus$|Google+|1
^com\.google\.android\.talk$|Hangouts 聊天|1
^com\.google\.android\.gm$|Gmail 郵件|1
^com\.google\.android\.apps\.maps$|Google 地圖|1
^com\.google\.android\.street$|Google 街景|1
^com\.google\.android\.apps\.docs$|Google 雲端硬碟|1
^com\.google\.android\.apps\.docs\.|Google 文件／試算表|1
^com\.google\.android\.apps\.photos$|Google 相簿|1
^com\.google\.android\.keep$|Google Keep 筆記|1
^com\.google\.android\.apps\.genie|Google 新聞氣象|1
^com\.google\.android\.apps\.cloudprint$|Google 雲端列印|1
^com\.google\.android\.googlequicksearchbox$|Google 搜尋|0
^com\.google\.android\.calendar$|Google 日曆|0
'@ -split "`r?`n" | ForEach-Object { $a = $_ -split '\|(?=[^|]*\|[01]$)|\|(?=[01]$)'; [pscustomobject]@{ P = $a[0]; N = $a[1]; On = $a[2] -eq '1' } }
# never shown: the tablet needs these to start, connect, type, install, or they are 小寶 itself
$keep = '^android$|^app\.xiaobao|^com\.android\.|^com\.google\.android\.|^com\.intel\.|^com\.svox|^com\.qualcomm|launcher|systemui|setting|provider|inputmethod|keyboard|\.ime|zenime|install|filemanager|gallery|webview|service|wifi|bluetooth|audio|power|update|dm\b|fota|theme|lockscreen|keyguard|permission|account|display|sensor|config|resource|framework'

function F($s, $st = 'Bold') { New-Object Drawing.Font('Microsoft JhengHei UI', $s, [Drawing.FontStyle]$st, [Drawing.GraphicsUnit]::Pixel) }
function Lbl($t, $y, $h, $size, $c) {
    $l = New-Object Windows.Forms.Label; $l.Text = $t; $l.SetBounds(40, $y, 920, $h); $l.Font = F $size; $l.ForeColor = $c; $l.TextAlign = 'MiddleCenter'; $form.Controls.Add($l); $l }
$form = New-Object Windows.Forms.Form
$form.Text = "平板清理 $ver"; $form.ClientSize = '1000,700'; $form.BackColor = $navy; $form.StartPosition = 'CenterScreen'
$form.FormBorderStyle = 'FixedSingle'; $form.MaximizeBox = $false; $form.AutoScaleMode = 'None'
$title = Lbl $(if ($Restore) { '還原平板軟體' } else { '清掉平板的垃圾軟體' }) 14 54 38 $white
$msg = Lbl "1. 用 USB 線把平板接上電腦`n2. 按「開始」`n`n會先列出來給你看，不會馬上動手。" 72 80 26 $white
$msg.SetBounds(40, 150, 920, 260)
$panel = New-Object Windows.Forms.Panel; $panel.SetBounds(40, 156, 920, 392); $panel.AutoScroll = $true; $panel.Visible = $false; $form.Controls.Add($panel)
$go = New-Object Windows.Forms.Button; $go.Text = '開始'; $go.SetBounds(300, 562, 400, 80); $go.Font = F 32
$go.BackColor = $blue; $go.ForeColor = $white; $go.FlatStyle = 'Flat'; $go.FlatAppearance.BorderSize = 0; $form.Controls.Add($go)
$by = Lbl "作者：ArchieKUO　　$ver" 652 38 22 $gold; $by.Font = F 22 'Bold, Italic'

function Say($t) { $msg.Text = $t; [Windows.Forms.Application]::DoEvents() }
function Nap($ms) { $e = (Get-Date).AddMilliseconds($ms); while ((Get-Date) -lt $e) { [Windows.Forms.Application]::DoEvents(); Start-Sleep -Milliseconds 40 } }
function Adb([string]$a, [int]$sec = 30) {
    $o = Join-Path $work 'out.txt'; $x = Join-Path $work 'err.txt'
    $p = Start-Process $adb -ArgumentList $a -NoNewWindow -PassThru -RedirectStandardOutput $o -RedirectStandardError $x
    $null = $p.Handle; $end = (Get-Date).AddSeconds($sec)
    while (-not $p.HasExited -and (Get-Date) -lt $end) { [Windows.Forms.Application]::DoEvents(); Start-Sleep -Milliseconds 60 }
    if (-not $p.HasExited) { try { $p.Kill() } catch {}; return 'TIMEOUT' }
    ((Get-Content $o -Raw -ErrorAction SilentlyContinue) + "`n" + (Get-Content $x -Raw -ErrorAction SilentlyContinue)).Trim()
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

function Look($list) {
    $panel.Visible = $list
    if ($list) { $msg.SetBounds(40, 70, 920, 80) } else { $msg.SetBounds(40, 150, 920, 260) }
}
function Finish($t, $ok) { Look $false; $msg.Text = $t; $go.Enabled = $true; $script:step = $(if ($ok) { 'close' } else { 'start' }); $go.Text = $(if ($ok) { '關閉' } else { '再試一次' }) }
function Pkgs($flag) { @((Adb "-s $serial shell pm list packages $flag" 60) -split "`r?`n" | Where-Object { $_ -match '^package:(\S+)' } | ForEach-Object { $_.Trim().Substring(8) }) }
function Mark($b) { $b.Text = $(if ($b.Checked) { '☑ ' } else { '☐ ' }) + $b.Tag.N; $b.BackColor = $(if ($b.Checked) { $blue } else { $row }) }
function Picked { @($panel.Controls | Where-Object { $_ -is [Windows.Forms.CheckBox] -and $_.Checked }) }
function Count { $script:step = 'pick'; $n = (Picked).Count; $go.Enabled = $n -gt 0; $go.Text = $(if ($Restore) { "還原 $n 個" } else { "停用 $n 個" }) }
function Head($t, $y) { $l = New-Object Windows.Forms.Label; $l.Text = $t; $l.SetBounds(0, $y, 890, 44); $l.Font = F 24; $l.ForeColor = $gold; $l.TextAlign = 'MiddleLeft'; $panel.Controls.Add($l) }
function Rows($items, $y) {
    $i = 0
    foreach ($it in $items) {
        $b = New-Object Windows.Forms.CheckBox; $b.Appearance = 'Button'; $b.FlatStyle = 'Flat'; $b.FlatAppearance.BorderSize = 0; $b.FlatAppearance.CheckedBackColor = $blue
        $b.SetBounds((($i % 2) * 448), ($y + [math]::Floor($i / 2) * 60), 440, 52); $b.Font = F 24; $b.ForeColor = $white; $b.TextAlign = 'MiddleLeft'; $b.AutoEllipsis = $true; $b.UseMnemonic = $false
        $b.Tag = $it; $b.Checked = $it.On; Mark $b; $b.Add_CheckedChanged({ Mark $this; Count }); $panel.Controls.Add($b); $i++
    }
    $y + [math]::Ceiling($i / 2) * 60
}
function Scan {
    $go.Enabled = $false; $go.Text = '進行中…'
    if (-not (GetAdb)) { Finish "下載連線工具失敗。`n請檢查電腦的網路，再試一次。" $false; return }
    $script:serial = FindTablet
    if (-not $serial) { Finish "找不到平板。`n請換一條線，或確認「USB 偵錯」有打開。" $false; return }
    Say '找到平板了，正在看裡面有哪些軟體…'
    $all = if ($Restore) { Pkgs '-d' } else { Pkgs '-e' }
    $mine = @(if (Test-Path $log) { Get-Content $log })
    $a = @(); $u = @()
    foreach ($p in ($all | Sort-Object -Unique)) {
        $k = $known | Where-Object { $p -match $_.P } | Select-Object -First 1
        if ($Restore) { if ($k -or $mine -contains $p) { $a += [pscustomobject]@{ Id = $p; N = $(if ($k) { $k.N } else { $p }); On = $false } } }
        elseif ($k) { $a += [pscustomobject]@{ Id = $p; N = $k.N; On = $k.On } }
        elseif ($p -notmatch $keep) { $u += [pscustomobject]@{ Id = $p; N = $p; On = $false } }
    }
    foreach ($g in ($a | Group-Object N | Where-Object Count -gt 1)) { foreach ($i in $g.Group) { $i.N += '（' + ($i.Id -split '\.')[-1] + '）' } }
    if (-not ($a.Count + $u.Count)) { Finish $(if ($Restore) { '沒有需要還原的軟體。' } else { '已經很乾淨，沒有可以停用的軟體了。' }) $true; return }
    $panel.Controls.Clear(); $y = 0
    if ($a.Count) { if (-not $Restore) { Head '認得的軟體' $y; $y += 48 }; $y = Rows @($a | Sort-Object { -not $_.On }, N) $y }
    if ($u.Count) { Head '不確定的：看不懂就不要勾' $y; $null = Rows $u ($y + 48) }
    Look $true
    $msg.Text = $(if ($Restore) { "點一下打勾，選要放回平板的軟體。" } else { "打勾的會停用，圖示會消失。`n想留的，點一下取消打勾。" }); Count
}
function Run {
    $go.Enabled = $false; $go.Text = '進行中…'; $sel = Picked; $n = 0; Look $false
    foreach ($b in $sel) {
        $n++; Say "正在處理 $n / $($sel.Count)`n$($b.Tag.N)`n`n不要拔線"
        $null = Adb "-s $serial shell pm $(if ($Restore) { 'enable' } else { 'disable-user' }) $($b.Tag.Id)" 60
    }
    Say '正在確認結果…'
    $off = Pkgs '-d'; $on = Pkgs '-e'
    # success is what the tablet itself reports afterwards, not what the command printed
    $good = @($sel | Where-Object { $(if ($Restore) { $on } else { $off }) -contains $_.Tag.Id }); $bad = @($sel | Where-Object { $good -notcontains $_ })
    if (-not $Restore -and $good.Count) { Add-Content $log @($good | ForEach-Object { $_.Tag.Id }) }
    $t = $(if ($Restore) { "完成！放回了 $($good.Count) 個。" } else { "完成！停用了 $($good.Count) 個。`n請把平板重新開機一次。" })
    if ($bad.Count) { $t += "`n`n有 $($bad.Count) 個沒成功，請拍這個畫面給 Claude：`n" + (($bad | Select-Object -First 4 | ForEach-Object { $_.Tag.Id }) -join "`n") }
    Finish $t ($good.Count -gt 0)
}
$script:step = 'start'
$go.Add_Click({
    switch ($script:step) {
        'close' { $form.Close() }
        'start' { Scan }
        'pick' { $n = (Picked).Count; $script:step = 'sure'; $go.Text = "確定，$n 個"; $msg.Text = $(if ($Restore) { "確定要放回這 $n 個嗎？`n確定就再按一次下面的按鈕。" } else { "確定要停用這 $n 個嗎？之後可以還原。`n確定就再按一次下面的按鈕。" }) }
        'sure' { Run }
    }
})
if ($Shot) {
    function Snap($n) { Nap 400; $b = New-Object Drawing.Bitmap $form.Width, $form.Height; $form.DrawToBitmap($b, (New-Object Drawing.Rectangle 0, 0, $form.Width, $form.Height)); $b.Save("$Shot-$n.png") }
    $form.Show(); Snap 1; $go.PerformClick(); Snap 2
    if ($Restore) { $panel.Controls | Select-Object -First 1 | ForEach-Object { $_.Checked = $true } }
    $panel.AutoScrollPosition = '0,9999'; Snap 3; $go.PerformClick(); Snap 4; $go.PerformClick(); Snap 5; Write-Host $msg.Text; $form.Close(); exit 0
}
[void]$form.ShowDialog()
if (Test-Path $adb) { $null = Start-Process $adb -ArgumentList 'kill-server' -WindowStyle Hidden }
