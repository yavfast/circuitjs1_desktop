#!/usr/bin/env python3
"""What a video says and shows, as text and still frames, without the video file itself.

python3 -I video.py <url> <new empty dir> [--lang ru] [--yt-dlp <path>]
Writes info.txt (title, author, length, description), captions.txt ("[m:ss] text") and frames/<mmss>.png,
cut from the storyboard of the player (about 320x180, one frame every few seconds).
yt-dlp: python3 -m venv <dir>/venv && <dir>/venv/bin/pip install yt-dlp. Needs Pillow.
"""
import argparse, email, io, json, os, re, subprocess, sys

def run(tool, *args):
    r = subprocess.run([tool, '--no-warnings', '--ignore-config', *args], capture_output=True, text=True, timeout=120)
    if r.returncode: print('yt-dlp:', r.stderr.strip().splitlines()[-1] if r.stderr.strip() else r.returncode, file=sys.stderr)
    return r

def captions(path):
    for e in json.load(open(path, encoding='utf8'))['events']:
        s = re.sub(r'\s+', ' ', ''.join(x.get('utf8', '') for x in e.get('segs', []))).strip()
        if s: t = e.get('tStartMs', 0) // 1000; yield f'[{t // 60}:{t % 60:02d}] {s}'

def main():
    p = argparse.ArgumentParser(); p.add_argument('url'); p.add_argument('out'); p.add_argument('--lang'); p.add_argument('--yt-dlp', default='yt-dlp')
    a = p.parse_args(); os.makedirs(os.path.join(a.out, 'frames'), exist_ok=True); at = lambda *n: os.path.join(a.out, *n)
    r = run(a.yt_dlp, '-J', '--skip-download', a.url)
    if r.returncode: sys.exit(1)
    d = json.loads(r.stdout); own, auto = d.get('subtitles') or {}, d.get('automatic_captions') or {}
    open(at('info.txt'), 'w', encoding='utf8').write('\n'.join(str(d.get(k)) for k in ('title', 'channel', 'duration_string', 'webpage_url', 'description')))
    spoken = d.get('language') or ''      # a dubbed video has captions of the dub too, which are a machine translation
    lang = a.lang or next((k for k in (spoken, spoken + '-orig') if k in own or k in auto), None) or next(iter(k for k in own if k != 'live_chat'), None) or next((k for k in auto if k.endswith('-orig')), None)
    print('spoken:', spoken or '?', '| captions by the author:', sorted(own)[:8], '| taken:', lang)
    if lang:
        run(a.yt_dlp, '--skip-download', '--write-subs', '--write-auto-subs', '--sub-langs', lang, '--sub-format', 'json3', '-o', at('v'), a.url)
        f = at(f'v.{lang}.json3')
        if os.path.exists(f): n = list(captions(f)); open(at('captions.txt'), 'w', encoding='utf8').write('\n'.join(n)); print('captions.txt:', len(n), 'lines')
        else: print('no captions in', lang)
    boards = [f for f in d['formats'] if f.get('ext') == 'mhtml' and f.get('columns')]
    if not boards: print('no storyboard'); return
    from PIL import Image
    b = max(boards, key=lambda f: f['width']); run(a.yt_dlp, '-f', b['format_id'], '-o', at('board.mhtml'), a.url)
    t = 0.; n = 0; parts = [x for x in email.message_from_bytes(open(at('board.mhtml'), 'rb').read()).walk() if x.get_content_maintype() == 'image']
    step = 1 / b['fps'] if b.get('fps') else d['duration'] / (len(parts) * b['rows'] * b['columns'])
    for x in parts:
        im = Image.open(io.BytesIO(x.get_payload(decode=True))).convert('RGB')
        for j in range(im.height // b['height'] * b['columns']):
            if t > d['duration']: break
            c, q = j % b['columns'] * b['width'], j // b['columns'] * b['height']
            im.crop((c, q, c + b['width'], q + b['height'])).save(at('frames', f'{int(t) // 60:02d}{int(t) % 60:02d}.png')); t += step; n += 1
    print('frames:', n, f'one every {step:.1f} s, {b["width"]}x{b["height"]}')

main()
