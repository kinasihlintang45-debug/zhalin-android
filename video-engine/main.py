"""ZHALIN Video Engine: authenticated storyboard-to-MP4 renderer.
This is not a text-to-video diffusion model. It renders designed scene cards and TTS.
"""
import os, uuid, hmac, shutil
from starlette.background import BackgroundTask
from pathlib import Path
from typing import Optional
import edge_tts
from fastapi import FastAPI, File, Form, Header, HTTPException, UploadFile
from fastapi.responses import FileResponse
from moviepy import ImageClip, AudioFileClip, concatenate_videoclips
from PIL import Image, ImageDraw, ImageFont

TOKEN = os.getenv("ZHALIN_API_TOKEN", "")
if len(TOKEN) < 24:
    raise RuntimeError("Set a private ZHALIN_API_TOKEN of at least 24 characters before starting.")
app = FastAPI(title="ZHALIN AI Video Engine", version="0.2.0")
ROOT = Path(os.getenv("ZHALIN_WORKDIR", "/tmp/zhalin-video"))
ROOT.mkdir(parents=True, exist_ok=True)
W, H, FPS = 1280, 720, 24

def authorize(token: str):
    if not token or not hmac.compare_digest(token, TOKEN):
        raise HTTPException(401, "Token akses tidak valid.")

def font(size: int):
    for p in ("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "/usr/share/fonts/truetype/liberation2/LiberationSans-Regular.ttf"):
        if Path(p).exists():
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()

def make_scene_card(text: str, out: Path):
    im = Image.new("RGB", (W, H), (14, 24, 43))
    d = ImageDraw.Draw(im)
    for y in range(H):
        c = int(22 + 28*y/H)
        d.line((0, y, W, y), fill=(10, c, min(80, c+22)))
    d.rounded_rectangle((70, 70, W-70, H-70), radius=28, outline=(105, 190, 190), width=3)
    f = font(40)
    words, lines, line = text.split(), [], ""
    for word in words:
        test = (line + " " + word).strip()
        if d.textbbox((0, 0), test, font=f)[2] > W-220:
            if line: lines.append(line)
            line = word
        else:
            line = test
    if line: lines.append(line)
    lines = lines[:7]
    y = (H-len(lines)*58)//2
    for item in lines:
        box = d.textbbox((0, 0), item, font=f)
        d.text(((W-(box[2]-box[0]))//2, y), item, font=f, fill=(248, 250, 255))
        y += 58
    im.save(out, quality=92)

@app.get("/health")
def health():
    return {"ok": True, "service": "ZHALIN Video Engine", "version": "0.2.0"}

@app.post("/render")
async def render_video(
    story: str = Form(...),
    dialogue: str = Form(""),
    voice: str = Form("id-ID-GadisNeural"),
    duration_seconds: int = Form(15),
    x_zhalin_token: str = Header(default="", alias="X-Zhalin-Token"),
    scene_images: Optional[list[UploadFile]] = File(None),
):
    authorize(x_zhalin_token)
    if duration_seconds not in (15, 30, 60, 90):
        raise HTTPException(400, "Durasi harus 15, 30, 60, atau 90 detik.")
    job = ROOT / uuid.uuid4().hex
    job.mkdir(parents=True)
    video = audio = None
    try:
        scenes = [s.strip() for s in story.split("\n") if s.strip()][:8]
        if not scenes:
            raise HTTPException(400, "Tuliskan minimal satu adegan.")
        per_scene = duration_seconds / len(scenes)
        clips = []
        for i, scene in enumerate(scenes):
            image_path = job / f"scene_{i}.jpg"
            if scene_images and i < len(scene_images):
                raw = await scene_images[i].read()
                if len(raw) > 12 * 1024 * 1024:
                    raise HTTPException(413, "Ukuran gambar maksimal 12 MB.")
                src = job / f"upload_{i}"
                src.write_bytes(raw)
                with Image.open(src) as im:
                    im.convert("RGB").resize((W, H)).save(image_path, quality=90)
            else:
                make_scene_card(scene, image_path)
            clips.append(ImageClip(str(image_path)).with_duration(per_scene))
        video = concatenate_videoclips(clips, method="compose")
        audio_path = job / "voice.mp3"
        spoken = dialogue.strip() or ". ".join(scenes)
        await edge_tts.Communicate(spoken, voice).save(str(audio_path))
        audio = AudioFileClip(str(audio_path))
        final_duration = max(float(video.duration), float(audio.duration))
        if final_duration > float(video.duration):
            clips[-1] = clips[-1].with_duration(per_scene + final_duration - float(video.duration))
            video.close()
            video = concatenate_videoclips(clips, method="compose")
        video = video.with_audio(audio)
        output = job / "zhalin-video.mp4"
        video.write_videofile(str(output), fps=FPS, codec="libx264", audio_codec="aac", logger=None)
        return FileResponse(output, media_type="video/mp4", filename="zhalin-video.mp4", background=BackgroundTask(shutil.rmtree, job, ignore_errors=True))
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(500, f"Gagal membuat video: {type(exc).__name__}") from exc
    finally:
        if video:
            video.close()
        if audio:
            audio.close()
