import tempfile
import unittest
import zipfile
from pathlib import Path
from verify_artifact import verify

class ArtifactTests(unittest.TestCase):
    def test_missing_main_fails(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'bad.jar'
            with zipfile.ZipFile(p,'w') as z:
                z.writestr('plugin.yml','name: BrinelandWildWest\nmain: example.Missing\n')
            with self.assertRaises(KeyError): verify(p)
    def test_wrong_plugin_fails(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'wrong.jar'
            with zipfile.ZipFile(p,'w') as z:
                z.writestr('plugin.yml','name: Brineland\nmain: me.brineland.Brineland\n')
            with self.assertRaises(ValueError): verify(p)
    def test_valid_main_passes(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'good.jar'
            with zipfile.ZipFile(p,'w') as z:
                z.writestr('plugin.yml','name: BrinelandWildWest\nmain: example.Main\n')
                z.writestr('example/Main.class',b'\xca\xfe\xba\xbe')
            verify(p)
if __name__ == '__main__': unittest.main()
