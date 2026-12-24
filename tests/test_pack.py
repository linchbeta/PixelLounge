import hashlib, tempfile, unittest, zipfile, sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import pack

class PackTest(unittest.TestCase):
    def test_library(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d); target=root/'out.zip'
            with self.assertRaises(ValueError): pack.build(root,target)
            for platform,ext in pack.EXT.items():
                src=root/platform/'分类'
                src.mkdir(parents=True)
                (src/('示例'+ext)).write_bytes(b'fixture')
                (src/'ignored.txt').write_text('unrelated')
            self.assertEqual(pack.build(root,target),5)
            sha=hashlib.sha256(b'fixture').hexdigest()
            with zipfile.ZipFile(target) as z:
                self.assertEqual(z.namelist()[0],'library.tsv')
                self.assertEqual(len(z.namelist()),6)
                self.assertIn('games/FC/'+sha+'.nes',z.namelist())
                self.assertIn('FC\t'+sha+'\t7\t示例\t分类\n',z.read('library.tsv').decode())
            prev=target.read_bytes()
            (root/'FC'/'other.nes').write_bytes(b'fixture')
            with self.assertRaises(ValueError): pack.build(root,target)
            self.assertEqual(prev,target.read_bytes())

if __name__=='__main__': unittest.main()
