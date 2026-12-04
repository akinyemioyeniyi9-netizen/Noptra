"""Original Lumit sonic mark: deterministic stereo synthesis, no sampled assets."""
import math, pathlib, struct, subprocess, sys, tempfile, wave, json
RATE=44100
DURATION=2.35
def voice(t,start,duration,freq,pan,amp):
    x=t-start
    if not 0<=x<duration: return (0.,0.)
    env=min(1.,x/.045)*math.exp(-2.6*x/duration)*min(1.,(duration-x)/.26)
    # Soft bell fundamental plus inharmonic optical shimmer.
    y=amp*env*(math.sin(2*math.pi*freq*x)+.21*math.sin(2*math.pi*freq*2.01*x)+.09*math.sin(2*math.pi*freq*3.97*x))
    return (y*math.sqrt((1-pan)/2),y*math.sqrt((1+pan)/2))
def render(out):
    out=pathlib.Path(out);out.parent.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        wav=pathlib.Path(tmp)/"launch.wav"
        with wave.open(str(wav),"wb") as f:
            f.setnchannels(2);f.setsampwidth(2);f.setframerate(RATE)
            data=bytearray()
            for n in range(round(RATE*DURATION)):
                t=n/RATE
                tones=[voice(t,0.03,1.8,261.63,-.28,.12),voice(t,.20,1.65,392.,.35,.095),voice(t,.42,1.66,523.25,-.4,.08),voice(t,.67,1.66,659.25,.38,.074),voice(t,.87,1.44,1046.5,0,.04)]
                l,r=map(sum,zip(*tones))
                data.extend(struct.pack("<hh",round(l*32767),round(r*32767)))
            f.writeframes(data)
        subprocess.run(["ffmpeg","-hide_banner","-loglevel","error","-y","-i",str(wav),"-codec:a","libmp3lame","-b:a","192k","-ar",str(RATE),"-ac","2","-map_metadata","-1",str(out)],check=True)
    result=json.loads(subprocess.check_output(["ffprobe","-v","error","-show_streams","-of","json",str(out)]))
    stream=result["streams"][0]
    assert stream["codec_name"]=="mp3" and stream["channels"]==2 and stream["sample_rate"]==str(RATE)
    assert 2.3<float(stream["duration"])<2.6
if __name__=="__main__":
    render(sys.argv[1])
