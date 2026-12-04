"""Generate original bounded local test media; never included in release packages."""
import math
import pathlib
import struct
import subprocess
import sys
import wave
import zlib

out = pathlib.Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)

def png(name, variant):
    width, height = 480, 320
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind+data)&0xffffffff)
    raw = bytearray()
    for y in range(height):
        raw.append(0)
        for x in range(width):
            u, v = x/width, y/height
            r = math.hypot(u-.5,v-.5)
            if variant==0:
                pixel=(int(18+95*u),int(30+170*v),int(45+190*(1-r)))
            else:
                pixel=(int(65+180*(1-v)),int(25+145*u),int(35+130*r))
            if abs(r-.27)<.014 or abs(u-.5)<.005 or abs(v-.5)<.005:
                pixel=(235,245,250)
            raw.extend(pixel)
    payload=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack(">IIBBBBB",width,height,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b'')
    (out/name).write_bytes(payload)

png("audit-image-a.png",0)
png("audit-image-b.png",1)
# A 40-second bounded mono PCM signal with repeating envelopes and multiple bands.
with wave.open(str(out/"audit-audio.wav"),"wb") as audio:
    rate=24000
    audio.setnchannels(1);audio.setsampwidth(2);audio.setframerate(rate)
    for second in range(40):
        block=bytearray()
        for index in range(rate):
            t=second+index/rate
            beat=math.exp(-10*(t%0.5))
            signal=(.14+.25*beat)*math.sin(2*math.pi*125*t)+.10*math.sin(2*math.pi*880*t)+.06*math.sin(2*math.pi*4200*t)
            block.extend(struct.pack("<h",int(32767*max(-.8,min(.8,signal)))))
        audio.writeframes(block)

# Two-page vector PDF with distinguishable page content and no external resources.
objects=[
    b"<< /Type /Catalog /Pages 2 0 R >>",
    b"<< /Type /Pages /Count 2 /Kids [3 0 R 4 0 R] >>",
    b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 480 320] /Resources << /Font << /F1 5 0 R >> >> /Contents 6 0 R >>",
    b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 480 320] /Resources << /Font << /F1 5 0 R >> >> /Contents 7 0 R >>",
    b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
]
for page,color in [(1,b"0.05 0.30 0.46"),(2,b"0.52 0.20 0.09")]:
    stream=color+b" rg 0 0 480 320 re f 1 1 1 rg BT /F1 32 Tf 30 240 Td (Skime audit page "+str(page).encode()+b") Tj ET 0.8 0.9 1 rg 30 40 420 120 re f"
    objects.append(b"<< /Length "+str(len(stream)).encode()+b" >>\nstream\n"+stream+b"\nendstream")
pdf=bytearray(b"%PDF-1.4\n")
offsets=[0]
for n,obj in enumerate(objects,1):
    offsets.append(len(pdf));pdf.extend(str(n).encode()+b" 0 obj\n"+obj+b"\nendobj\n")
xref=len(pdf);pdf.extend(b"xref\n0 "+str(len(offsets)).encode()+b"\n0000000000 65535 f \n")
for offset in offsets[1:]:pdf.extend(f"{offset:010d} 00000 n \n".encode())
pdf.extend(b"trailer\n<< /Size "+str(len(offsets)).encode()+b" /Root 1 0 R >>\nstartxref\n"+str(xref).encode()+b"\n%%EOF\n")
(out/"audit-document.pdf").write_bytes(pdf)

subprocess.run(["ffmpeg","-hide_banner","-loglevel","error","-y","-f","lavfi","-i","testsrc2=size=480x320:rate=24","-t","20","-c:v","libx264","-pix_fmt","yuv420p","-movflags","+faststart",str(out/"audit-video.mp4")],check=True)
for name in ("audit-image-a.png","audit-image-b.png","audit-audio.wav","audit-document.pdf","audit-video.mp4"):
    file=out/name
    assert 0<file.stat().st_size<10_000_000,name
    print(name,file.stat().st_size)
