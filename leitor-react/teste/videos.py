"""Cria vídeos com clarão e apito juntos a cada 5 s e confere se continuam juntos depois da montagem."""
import json, re, subprocess, sys

def criar():
    def v(nome, tam, dur, extra, som=True, taxa=44100, canais="stereo"):
        c = ["ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i",
             f"color=c=gray:s={tam}:r=30:d={dur},drawbox=c=white:t=fill:enable='between(mod(t,5),1,1.2)'"]
        if som:
            c += ["-f", "lavfi", "-i", f"aevalsrc='if(between(mod(t,5),1,1.2),0.6*sin(2*PI*1000*t),0)':s={taxa}:d={dur}:c=mono",
                  "-ac", "2" if canais == "stereo" else "1"]
        subprocess.run(c + ["-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p"] + extra + [nome], check=True)
    v("original.mp4", "1280x720", 45, ["-bf", "2", "-g", "150", "-c:a", "aac"])
    v("narracao1.mp4", "1920x1080", 6, ["-bf", "0", "-c:a", "aac", "-strict", "-2"], taxa=48000, canais="mono")
    v("mudo.mp4", "640x360", 6, ["-bf", "0"], som=False)
    v("narracao2.mp4", "720x1280", 6, ["-bf", "0", "-c:a", "libopus"], taxa=48000, canais="mono")

# (arquivo, início, duração, tem som)
O = lambda a: ("original", a, 6, True)
N1, N2, MUDO = ("narracao1", 0, 6, True), ("narracao2", 0, 6, True), ("mudo", 0, 6, False)
CASOS = {
    "react": [O(7), N1, O(31), N2] * 3 + [N2, N1],
    "mudo": [O(7), MUDO, N1, MUDO, N2, O(31)],
}

def conferir(caso):
    f = f"saida_{caso}.mp4"
    i = json.loads(subprocess.check_output(["ffprobe", "-v", "error", "-show_streams", "-of", "json", f]))["streams"]
    v = [x for x in i if x["codec_type"] == "video"][0]
    print("==", caso, [(x["codec_name"], x.get("width"), x.get("height"), x["duration"]) for x in i])
    p = subprocess.run(["ffmpeg", "-i", f, "-vf", "crop=60:60,signalstats,metadata=print:key=lavfi.signalstats.YAVG:file=-",
                        "-af", "silencedetect=n=-30dB:d=0.3", "-f", "null", "/dev/null"], capture_output=True, text=True)
    t, claro, luz = 0, [], False
    for l in p.stdout.splitlines():
        m = re.search(r"pts_time:([\d.]+)", l)
        if m: t = float(m[1])
        if "YAVG=" in l:
            b = float(l.split("=")[1]) > 180
            if b and not luz: claro.append(t)
            luz = b
    apito = [float(x) for x in re.findall(r"silence_end: ([\d.]+)", p.stderr)]
    ruim, base = 0, 0
    for n, (nome, a, d, som) in enumerate(CASOS[caso]):
        alvo = base + ((1 - a) % 5)
        img = min(claro, key=lambda x: abs(x - alvo))
        dif = min((x - img for x in apito), key=abs) if som else 0
        print(f"pedaço {n} {nome}: devia {alvo:.2f} imagem {img:.2f} som {dif:+.3f}")
        ruim += abs(dif) > 0.12 or abs(img - alvo) > 0.4
        base += d
    assert {x["codec_name"] for x in i} == {"h264", "aac"} and (v["width"], v["height"]) == (1280, 720)
    assert abs(float(v["duration"]) - base) < 0.6, v["duration"]
    print("RESULTADO", caso, "JUNTOS" if not ruim else f"{ruim} fora")
    return not ruim

if sys.argv[1] == "criar": criar()
else: sys.exit(0 if all([conferir(c) for c in sys.argv[2:]]) else 1)
