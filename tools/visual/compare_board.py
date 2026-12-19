"""Compare static regions only. Original photos remain local. See docs/engineering/BOARD_REFERENCE.md."""
import argparse
import hashlib
from pathlib import Path
import numpy as np
from PIL import Image

REFERENCE = "72392d291348abf39cc0544d18ed14f32f0db3c3b1ad779af874cdb76a5d9835"
ALTERNATE = "79f4ca661b6bf4cee71d707a8f2e0c3a216118b27303a725ee5c7f8a6c0a21d3"
Y, X = np.mgrid[:319, :710]

def box(x, y, right, bottom):
    return (X >= x) & (X < right) & (Y >= y) & (Y < bottom)

# Omit live content, corner antialiasing, icons, labels, text and the prompt chip.
SHELL = (box(95,3,622,31) | box(80,32,87,296) | box(417,39,422,290)
         | box(696,36,707,292) | box(90,299,622,315) | box(433,203,687,208))
VOICE = box(97,44,407,287) & ~box(105,63,407,176) & ~box(358,239,403,280)

def crop(path, digest, bounds):
    if hashlib.sha256(path.read_bytes()).hexdigest() != digest:
        raise ValueError(f"Unexpected source file {path.name}. Recheck crop and mask coordinates.")
    with Image.open(path) as source:
        return np.array(source.convert("RGB").crop(bounds), dtype=np.int16)

def render(path):
    data = np.fromfile(path, dtype=np.uint8).reshape((-1,4))
    if len(data) != 128*72+324*261 or not np.all(data[:,0] == 255):
        raise ValueError("Expected two opaque ARGB grids from BoardProbe")
    def scale(layer, width, height, size):
        surface = Image.fromarray(layer[:,1:].reshape((height,width,3)))
        return np.array(surface.resize(size, Image.Resampling.BILINEAR), dtype=np.int16)
    out = scale(data[:9216],128,72,(710,319))
    out[35:295,91:414] = scale(data[9216:],324,261,(323,260))
    return out

def glyph_bounds(frame, rail, top):
    height = len(frame)-top
    result = []
    for i in range(5):
        start = top+i*height//5
        end = top+(i+1)*height//5
        mask = frame[start:end,5:rail-5].max(axis=2)>115
        y, x = np.where(mask)
        if not x.size:
            raise ValueError(f"Missing glyph {i+1}")
        result.append((int(x.min()+5),int(y.min()+start),int(x.max()+6),int(y.max()+start+1)))
    return result

def differences(label, ref, pixels):
    if ref.shape != pixels.shape:
        raise ValueError("Use a raw 710 x 319 viewport, without a phone frame")
    d = np.abs(pixels-ref)
    print(f"{label}    shell {d[SHELL].mean():.3f}    voice {d[VOICE].mean():.3f}")

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("primary", type=Path)
    parser.add_argument("layers", type=Path)
    parser.add_argument("--alternate", type=Path)
    parser.add_argument("--capture", type=Path)
    args = parser.parse_args()
    ref = crop(args.primary, REFERENCE, (0,609,710,928))
    print("Wide glyph bounds",glyph_bounds(ref,77,31))
    if args.alternate:
        second = crop(args.alternate, ALTERNATE, (2,570,705,965))
        print("Standard glyph bounds",glyph_bounds(second,84,0))
    print("Masked pixels", int(SHELL.sum()), int(VOICE.sum()))
    differences("Java layers",ref,render(args.layers))
    if args.capture:
        with Image.open(args.capture) as image:
            actual = np.array(image.convert("RGB"),dtype=np.int16)
        differences("Android capture",ref,actual)
        print("Capture glyph bounds",glyph_bounds(actual,77,31))

if __name__ == "__main__":
    main()
