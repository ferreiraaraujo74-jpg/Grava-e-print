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

def conferir(f):
    i = json.loads(subprocess.check_output(["ffprobe", "-v", "error", "-show_streams", "-of", "json", f]))["streams"]
    print([(s["codec_name"], s.get("width"), s.get("height"), s["duration"]) for s in i])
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
    dur = float(i[0]["duration"])
    apito = [float(x) for x in re.findall(r"silence_end: ([\d.]+)", p.stderr) if float(x) < dur - 0.5]
    print("clarões", claro, "\napitos ", apito)
    # original 7-13 (11), narração (1), original 31-37 (31), mudo (1, sem apito), narração em pé (1)
    assert abs(dur - 30) < 0.6, dur
    assert {s["codec_name"] for s in i} == {"h264", "aac"} and (i[0]["width"], i[0]["height"]) == (1280, 720)
    sem_som = [c for c in claro if 18 < c < 24]
    com_som = [c for c in claro if c not in sem_som]
    assert len(com_som) >= 4 and all(min(abs(c - a) for a in apito) < 0.12 for c in com_som), "som fora da imagem"
    print("SOM E IMAGEM JUNTOS")

criar() if sys.argv[1] == "criar" else conferir(sys.argv[2])
