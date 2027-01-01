import asyncio, edge_tts, os
VOICES=["ar-AE-HamdanNeural","ar-SY-LaithNeural","ar-SA-HamedNeural","ar-EG-ShakirNeural","ar-JO-TaimNeural","ar-KW-FahedNeural","ar-QA-MoazNeural","ar-BH-AliNeural","ar-OM-AbdullahNeural"]
async def main():
    os.makedirs("out",exist_ok=True)
    lines=[l.split("|",1) for l in open("tts/lines.txt",encoding="utf-8").read().strip().splitlines()]
    for v in VOICES:
        for k,t in lines:
            try:
                await edge_tts.Communicate(t,v,rate="+8%").save(f"out/{v}_{k}.mp3")
            except Exception as e:
                print("FAIL",v,k,e); await asyncio.sleep(3)
                try: await edge_tts.Communicate(t,v,rate="+8%").save(f"out/{v}_{k}.mp3")
                except Exception as e2: print("FAIL2",v,k,e2)
    print(sorted(os.listdir("out")))
asyncio.run(main())
