"""Stands in for Gemini in the emulator test: calls the tools once it has heard about 2 seconds of sound, then answers with a tone."""
import os, asyncio, base64, json, math, struct, websockets
import wave
PCM = wave.open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "bot.wav")).readframes(10**9); PCM = PCM[:len(PCM) // 9600 * 9600]; pcm = PCM[:144000]       # real speech, so that the echo can be followed
def J(o): return json.dumps(o, ensure_ascii=False)
async def sound(ws, n):
    pcm = PCM * (n // len(PCM) + 1)
    for i in range(0, n, 9600):
        await ws.send(J({"serverContent": {"modelTurn": {"parts": [{"inlineData": {"mimeType": "audio/pcm;rate=24000", "data": base64.b64encode(pcm[i:i+9600]).decode()}}]}}}))
async def h(ws):
    s = json.loads(await ws.recv())["setup"]; fs = [f["name"] for t in s.get("tools", []) for f in t.get("functionDeclarations", [])]
    print("ENGLISH" if "natural American English" in json.dumps(s, ensure_ascii=False) else "", "SETUP", s["model"], s["generationConfig"]["speechConfig"]["voiceConfig"]["prebuiltVoiceConfig"], fs, s.get("realtimeInputConfig"), flush=True)
    await ws.send(J({"setupComplete": {}})); n = loud = 0; done = 0
    async for m in ws:
        o = json.loads(m)
        if "toolResponse" in o:
            for r in o["toolResponse"]["functionResponses"]: print("TOOLRESP", r["id"], r["name"], J(r["response"])[:160], flush=True)
            await sound(ws, len(pcm))
            await ws.send(J({"serverContent": {"outputTranscription": {"text": "明天下午可能會下雨，出門記得帶傘喔。"}}})); await ws.send(J({"serverContent": {"turnComplete": True}})); continue
        ri = o["realtimeInput"]
        if "text" in ri:
            print("SAY", ri["text"], flush=True); await sound(ws, 60000)
            await ws.send(J({"serverContent": {"outputTranscription": {"text": ri["text"]}}})); await ws.send(J({"serverContent": {"turnComplete": True}})); continue
        a = base64.b64decode(ri["audio"]["data"]); v = struct.unpack("<%dh" % (len(a)//2), a); n += 1
        if max(map(abs, v)) > 500: loud += 1
        if done == 2 and max(map(abs, v)) > 3000:
            done = 1; print("INTERRUPTED", flush=True)
            await ws.send(J({"serverContent": {"interrupted": True}})); await ws.send(J({"serverContent": {"turnComplete": True}}))
            await ws.send(J({"serverContent": {"inputTranscription": {"text": "換一個話題"}}})); continue
        if done == 0 and n >= 20 and not os.path.exists("hold"):
            done = 1
            if os.path.exists("voice"):
                os.remove("voice"); print("ASK new voice", flush=True)
                await ws.send(J({"toolCall": {"functionCalls": [{"id": "v1", "name": "change_voice", "args": {"voice": "next"}}]}})); continue
            if os.path.exists("twice"):
                t = "新店現在十四度，下毛毛雨。"
                await ws.send(J({"serverContent": {"inputTranscription": {"text": "現在外面幾度"}}}))
                for x in (t, "現在新店十四度，下著毛毛雨。"):
                    await ws.send(J({"serverContent": {"outputTranscription": {"text": x}}})); await sound(ws, 48000); await ws.send(J({"serverContent": {"turnComplete": True}}))
                print("SAID TWICE", flush=True); continue
            if os.path.exists("english"):
                ans = "The Great Barrier Reef is the largest coral reef system in the world. It stretches for over two thousand kilometers along the coast of Australia, and it is home to thousands of kinds of fish. Many people visit it every year to go diving, but warmer water has been hurting the coral, so scientists are trying different ways to protect it."
                await ws.send(J({"serverContent": {"inputTranscription": {"text": "Tell me in detail about the reef"}}}))
                await ws.send(J({"serverContent": {"outputTranscription": {"text": ans}}})); await sound(ws, 48000 * 6)
                await ws.send(J({"serverContent": {"inputTranscription": {"text": " Tell me more about the coral in Australia"}}}))      # late words, while it is speaking
                await sound(ws, 48000 * 14); await ws.send(J({"serverContent": {"turnComplete": True}})); print("ENGLISH ANSWER", flush=True); continue
            if os.path.exists("screenoff"):
                await ws.send(J({"toolCall": {"functionCalls": [{"id": "s1", "name": "screen", "args": {"state": "off"}}, {"id": "s2", "name": "end_conversation", "args": {}}]}})); print("SCREEN OFF", flush=True); continue
            if os.path.exists("dismiss"):
                await ws.send(J({"serverContent": {"inputTranscription": {"text": "退下吧。"}}})); print("DISMISS", flush=True); continue
            if os.path.exists("wordy"):
                await ws.send(J({"serverContent": {"inputTranscription": {"text": "鄧麗君是誰"}}}))
                for x in ("好的，我幫您查一下。鄧麗君是台灣著名的歌手，", "一九五三年出生在雲林。她的歌聲甜美，在整個華人世界都很受歡迎。", "代表作有月亮代表我的心和甜蜜蜜。她在一九九五年過世。還需要我幫您查什麼嗎？"):
                    await ws.send(J({"serverContent": {"outputTranscription": {"text": x}}})); await sound(ws, 48000 * 5)
                await ws.send(J({"serverContent": {"turnComplete": True}})); print("WORDY", flush=True); continue
            if os.path.exists("half"):
                await ws.send(J({"serverContent": {"inputTranscription": {"text": "說一個故事"}}}))
                await ws.send(J({"serverContent": {"outputTranscription": {"text": "從前有一個小村子，村子旁邊有一條很清的河。河裡住著一隻老烏龜，牠最喜歡在下午曬太陽，聽孩子們唱歌。後來下了一場大雨，河水漲得很高，老烏龜就背著孩子們過河，大家都平安回家。"}}})); await sound(ws, 48000 * 4)
                await ws.send(J({"serverContent": {"turnComplete": True}})); print("HALF", flush=True); continue
            if os.path.exists("spanish"):
                await ws.send(J({"serverContent": {"inputTranscription": {"text": "現在外面幾度"}}}))
                await ws.send(J({"serverContent": {"outputTranscription": {"text": "Hola, ahora en la ciudad hay catorce grados y está lloviendo."}}})); await sound(ws, 48000)
                await ws.send(J({"serverContent": {"turnComplete": True}})); print("SPANISH", flush=True); continue
            if os.path.exists("interrupt"):
                await ws.send(J({"serverContent": {"inputTranscription": {"text": "說一個故事"}}}))
                for _ in range(5): await sound(ws, len(pcm))
                done = 2; loud = 0; print("TALKING", flush=True); continue
            if os.path.exists("long"):
                print("LONG answer", flush=True)
                for _ in range(5): await sound(ws, len(pcm))
                await ws.send(J({"serverContent": {"turnComplete": True}})); continue
            print("REPLY frames", n, "loud", loud, flush=True)
            await ws.send(J({"serverContent": {"inputTranscription": {"text": "明天會下雨嗎"}}}))
            await ws.send(J({"toolCall": {"functionCalls": [{"id": "a1", "name": "get_weather", "args": {"place": "台北", "latitude": 25.04, "longitude": 121.56}},
                {"id": "a2", "name": "get_news", "args": {"topic": "us"}}]}}))
    print("CLOSED", flush=True)
async def main():
    async with websockets.serve(h, "0.0.0.0", 8765): await asyncio.Future()
asyncio.run(main())
