"""Stands in for Gemini in the emulator test: answers with a tone once it has heard about 2 seconds of real sound."""
import asyncio, base64, json, math, struct, websockets
async def h(ws):
    s = json.loads(await ws.recv())["setup"]; print("SETUP", s["model"], [list(t) for t in s["tools"]], flush=True)
    if any("googleSearch" in t for t in s["tools"]): print("REFUSE search", flush=True); await ws.close(1008, "tool not supported"); return
    await ws.send(json.dumps({"setupComplete": {}})); n = loud = 0; done = 0
    async for m in ws:
        o = json.loads(m)
        if "toolResponse" in o: print("TOOLRESP", flush=True); continue
        a = base64.b64decode(o["realtimeInput"]["audio"]["data"]); v = struct.unpack("<%dh" % (len(a)//2), a); n += 1
        if max(map(abs, v)) > 500: loud += 1
        if done == 0 and n >= 20:
            done = 1; print("REPLY frames", n, "loud", loud, flush=True)
            await ws.send(json.dumps({"serverContent": {"inputTranscription": {"text": "明天會下雨嗎"}}}, ensure_ascii=False))
            pcm = b"".join(struct.pack("<h", int(8000*math.sin(i/24000*440*6.283))) for i in range(24000*3))
            for i in range(0, len(pcm), 9600):
                await ws.send(json.dumps({"serverContent": {"modelTurn": {"parts": [{"inlineData": {"mimeType": "audio/pcm;rate=24000", "data": base64.b64encode(pcm[i:i+9600]).decode()}}]}}}))
            await ws.send(json.dumps({"serverContent": {"outputTranscription": {"text": "明天下午可能會下雨，出門記得帶傘喔。"}}}, ensure_ascii=False))
            await ws.send(json.dumps({"serverContent": {"turnComplete": True}}))
    print("CLOSED", flush=True)
async def main():
    async with websockets.serve(h, "0.0.0.0", 8765): await asyncio.Future()
asyncio.run(main())
