# 測試工具（開發時用的，不會進 App）

> 狀態：**研究用、沒有整理過**。路徑寫死成雲端電腦的 `/home/claude/…`，換電腦要先改。留下來是為了不用從零開始。

| 資料夾 | 用途 | 怎麼用 |
|---|---|---|
| `kws/` | 離線測「名字叫不叫得醒、會不會亂醒」 | 先讀 `w1.py`（模擬距離、雜音、App 的音量門檻）和 `nm.py`（換名字比較），結果在 `docs/名字測試結果.md` |
| `echo/` | v2.1 自寫回音消除、認聲音的實驗 | **失敗的做法**，只留紀錄 |
| `player/` | 假的喇叭，測 `Player.kt` 什麼時候算「說完」 | 用 kotlinc 編 `Stub.kt`＋`Player.kt`＋`T.kt` |
| `cloud/` | `ci.sh`：推上去、等雲端編譯、抓回成品與測試畫面 | `bash ci.sh "訊息"`，一輪約 15 分鐘，要在背景跑 |

`kws/` 需要、但太大沒有放進來的：
- 模型 `sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20`、語音 `vits-zh-aishell3`、`vits-melo-tts-zh_en`（k2-fsa/sherpa-onnx 的 GitHub releases 可下載）。
- 合成語音資料 `d.pkl`、`s2.pkl`、`s3.pkl`（約 100 MB）：用 `synth.py`、`syn2.py`、`gen.py` 重新產生，數字會有一點不同。

作者：*ArchieKUO*
