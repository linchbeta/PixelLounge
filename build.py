#!/usr/bin/env python3
"""Offline Android 35 build. Work files are never copied from the machine into assets."""
import argparse, hashlib, json, os, shutil, subprocess, tempfile, zipfile
from pathlib import Path
from contextlib import ExitStack

ROOT = Path(__file__).resolve().parent

def run(*cmd):
    subprocess.run([str(x) for x in cmd], check=True)

def main():
    p=argparse.ArgumentParser(description=__doc__)
    src=p.add_mutually_exclusive_group(required=True)
    src.add_argument('--native',type=Path,help='Directory containing lib/<ABI>/... as listed in native-lock.json')
    src.add_argument('--from-apk',type=Path,help='Reuse only the verified native libraries of this release')
    p.add_argument('--tools',type=Path,help='Flat tool directory, alternative to ANDROID_HOME')
    p.add_argument('--keystore',type=Path,required=True)
    p.add_argument('--alias',default='pixellounge')
    p.add_argument('-o','--out',type=Path,default=Path('dist/PixelLounge.apk'))
    args=p.parse_args()
    if not os.getenv('PIXEL_KEY_PASS'):
        p.error('Set PIXEL_KEY_PASS for this build only.')
    if not args.keystore.is_file():p.error('Missing keystore')
    exe='.exe' if os.name=='nt' else ''
    if args.tools:
        tools=args.tools; android=tools/'android.jar'
        signer=tools/'apksigner.jar';d8=tools/'r8.jar'
    else:
        sdk=Path(os.environ['ANDROID_HOME'])
        tools=sdk/'build-tools/35.0.0'
        android=sdk/'platforms/android-35/android.jar'
        signer=tools/'lib/apksigner.jar';d8=tools/'lib/d8.jar'
    aapt=tools/('aapt2'+exe);align=tools/('zipalign'+exe)
    lock=json.loads((ROOT/'native-lock.json').read_text())
    app=ROOT/'app'
    args.out.parent.mkdir(parents=True,exist_ok=True)
    with ExitStack() as stack:
        apk=stack.enter_context(zipfile.ZipFile(args.from_apk)) if args.from_apk else None
        work=Path(stack.enter_context(tempfile.TemporaryDirectory()))
        unsigned=work/'unsigned.apk'; aligned=work/'aligned.apk'
        classes=work/'classes'; dex=work/'dex';res=work/'res.zip'
        classes.mkdir();dex.mkdir()
        run(aapt,'compile','--dir',app/'res','-o',res)
        run(aapt,'link','-I',android,'--manifest',app/'AndroidManifest.xml',
            '--min-sdk-version','26','--target-sdk-version','35','-A',app/'assets','-o',unsigned,res)
        run('javac','-encoding','UTF-8','--release','8','-Xlint:-options','-classpath',android,
            '-d',classes,*sorted((app/'src').rglob('*.java')))
        run('jar','cf',work/'app.jar','-C',classes,'.')
        run('java','-cp',d8,'com.android.tools.r8.D8','--release','--min-api','26',
            '--lib',android,'--output',dex,work/'app.jar')
        # Normalize streaming ZIP headers before alignment.
        with zipfile.ZipFile(unsigned) as assets, zipfile.ZipFile(work/'packed.apk','w',zipfile.ZIP_DEFLATED,compresslevel=5) as z:
            for f in assets.infolist():
                z.writestr(f.filename,assets.read(f),compress_type=f.compress_type)
            for name,sha in lock.items():
                binary=apk.read(name) if apk else (args.native/name).read_bytes()
                if hashlib.sha256(binary).hexdigest()!=sha:raise ValueError('Native checksum mismatch: '+name)
                z.writestr(name,binary)
            for f in sorted(dex.glob('*.dex')):z.write(f,f.name,zipfile.ZIP_STORED)
            for f in sorted((ROOT/'licenses').glob('*.txt')):z.write(f,'assets/licenses/'+f.name)
            for n in ('NOTICE.md','LICENSE','native-lock.json'):z.write(ROOT/n,'assets/licenses/'+n)
        run(align,'-f','4',work/'packed.apk',aligned)
        run('java','-jar',signer,'sign','--ks',args.keystore,'--ks-key-alias',args.alias,
            '--ks-pass','env:PIXEL_KEY_PASS','--key-pass','env:PIXEL_KEY_PASS',
            '--v4-signing-enabled','false','--out',work/'signed.apk',aligned)
        run('java','-jar',signer,'verify','--verbose',work/'signed.apk')
        run(align,'-c','4',work/'signed.apk')
        shutil.copyfile(work/'signed.apk',args.out)
        print(hashlib.sha256(args.out.read_bytes()).hexdigest(),args.out.name)

if __name__=='__main__': main()
