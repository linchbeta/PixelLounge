#!/usr/bin/env python3
"""Build an offline Pixel Lounge library from user-provided files. Python 3.10+."""
from pathlib import Path
import argparse, hashlib, os, tempfile, unicodedata, zipfile

EXT = dict(FC='.nes', GB='.gb', GBC='.gbc', GBA='.gba', PCE='.pce')


def clean(value, limit):
    value = value.strip()
    if len(value) > limit or any(unicodedata.category(c) in ('Cc', 'Cf') for c in value):
        raise ValueError('Invalid or excessively long title / group')
    return value


def build(source, output):
    entries, lines = {}, ['PixelLounge-v1\n']
    size = 0
    for system, suffix in EXT.items():
        folder = source / system
        if not folder.is_dir() or folder.is_symlink():
            continue
        for path in sorted(folder.rglob('*')):
            if path.suffix.lower() != suffix or path.is_symlink() or not path.is_file():
                continue
            if not path.resolve().is_relative_to(folder.resolve()):
                raise ValueError('Source must remain inside a platform folder')
            length = path.stat().st_size
            size += length
            if not 0 < length <= 64 << 20 or size > 8 << 30 or len(entries) >= 3000:
                raise ValueError('Library exceeds documented limits or contains an empty file')
            title = clean(path.stem, 100)
            tag = clean(path.relative_to(folder).parts[0], 40) if path.parent != folder else ''
            if not title:
                raise ValueError('Game title is empty')
            digest = hashlib.sha256(path.read_bytes()).hexdigest()
            name = f'games/{system}/{digest}{suffix}'
            if name in entries:
                raise ValueError('Duplicate game in ' + system + ' / ' + title)
            entries[name] = path
            lines.append(f'{system}\t{digest}\t{length}\t{title}\t{tag}\n')
    if not entries:
        raise ValueError('No games found. Expected ' + ', '.join(EXT))
    manifest = ''.join(lines).encode('utf-8')
    if len(manifest) > 1 << 20:
        raise ValueError('Manifest exceeds 1 MiB')
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        stage = Path(tmp) / 'library.zip'
        with zipfile.ZipFile(stage, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=3) as z:
            z.writestr('library.tsv', manifest)
            for name, path in entries.items():
                # Fresh headers avoid exporting source paths, mode bits and timestamps.
                z.writestr(zipfile.ZipInfo(name), path.read_bytes(), compress_type=zipfile.ZIP_DEFLATED)
        os.replace(stage, output)
    return len(entries)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path)
    parser.add_argument('-o', '--output', type=Path, default=Path('PixelLounge.zip'))
    args = parser.parse_args()
    if args.output.exists():
        parser.error('Choose a new output name with -o to avoid overwriting a library.')
    print('Packed', build(args.source, args.output), 'games.')
