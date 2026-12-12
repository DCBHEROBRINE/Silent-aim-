import base64, io, json, unittest, zipfile
from pathlib import Path

class ResourcePackTests(unittest.TestCase):
    def test_models_skin_and_vanilla_fallback(self):
        path=Path(__file__).resolve().parents[1]/'resource-pack'/'frontier-arsenal.zip.base64'
        with zipfile.ZipFile(io.BytesIO(base64.b64decode(path.read_bytes()))) as z:
            self.assertIsNone(z.testzip())
            self.assertIn('pack.mcmeta',z.namelist())
            stick=json.loads(z.read('assets/minecraft/items/stick.json'))['model']
            self.assertEqual(stick['fallback']['model'],'minecraft:item/stick')
            cases={c['when']:c['model']['model'] for c in stick['cases']}
            for gun in ['ak47','mp5','shotgun','sniper','revolver','assault_rifle','minigun']:
                self.assertEqual(cases['brineland:'+gun], 'brineland:item/'+gun)
                model=json.loads(z.read('assets/brineland/models/item/'+gun+'.json'))
                self.assertGreater(len(model['elements']),4)
                self.assertIn('firstperson_righthand',model['display'])
                self.assertIn('thirdperson_righthand',model['display'])
                for element in model['elements']:
                    self.assertTrue(all(-16<=v<=32 for v in element['from']+element['to']))
            self.assertTrue(z.read('assets/minecraft/textures/entity/zombie/zombie.png').startswith(b'\x89PNG\r\n\x1a\n'))
            self.assertTrue(z.read('assets/minecraft/textures/entity/zombie/husk.png').startswith(b'\x89PNG\r\n\x1a\n'))
            self.assertTrue(z.read('assets/minecraft/textures/entity/skeleton/skeleton.png').startswith(b'\x89PNG\r\n\x1a\n'))
            self.assertTrue(z.read('assets/minecraft/textures/entity/piglin/piglin.png').startswith(b'\x89PNG\r\n\x1a\n'))
            self.assertTrue(z.read('assets/minecraft/textures/entity/piglin/zombified_piglin.png').startswith(b'\x89PNG\r\n\x1a\n'))
            self.assertTrue(z.read('assets/brineland/textures/item/gun_materials.png').startswith(b'\x89PNG\r\n\x1a\n'))
            button=json.loads(z.read('assets/minecraft/items/stone_button.json'))['model']
            self.assertEqual(button['fallback']['model'],'minecraft:block/stone_button_inventory')
