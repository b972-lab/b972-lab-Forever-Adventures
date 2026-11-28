"""Focused regression tests for the chapter authoring checks."""
import unittest
from unittest.mock import patch
from tempfile import TemporaryDirectory
from pathlib import Path

from author_chapter import Layout
from validate_chapters import World, next_to, validate_media
from structure_import import palette_ids, rotate_state, sponge
from map_composer import Composer, Entrance, Terrain


class AuthoringChecks(unittest.TestCase):
    def test_door_changes_reachability(self):
        layout = Layout()
        layout.box((0, 0, 0), (7, 0, 7), 'stone')
        layout.box((0, 1, 3), (7, 3, 3), 'stone_bricks')
        world = World((8, 10, 8))
        for box in layout.boxes:
            world.apply(box)
        self.assertNotIn((4, 1, 6), world.reachable((4, 1, 1)))
        door = Layout()
        door.box((3, 1, 3), (5, 3, 3), 'air')
        world.apply(door.boxes[0])
        self.assertIn((4, 1, 6), world.reachable((4, 1, 1)))

    def test_gravity_blocks_fail_before_packaging(self):
        layout = Layout()
        layout.block((1, 1, 1), 'gravel')
        with self.assertRaisesRegex(ValueError, 'Unsafe layout block gravel'):
            World((8, 8, 8)).apply(layout.boxes[0])

    def test_out_of_bounds_layout_is_rejected(self):
        layout = Layout()
        layout.box((0, 0, 0), (8, 0, 8), 'stone')
        with self.assertRaisesRegex(ValueError, 'Invalid layout box'):
            World((8, 8, 8)).apply(layout.boxes[0])

    def test_interaction_can_be_reached_from_an_adjacent_square(self):
        self.assertTrue(next_to({(2, 2, 3)}, (2, 2, 4)))
        self.assertFalse(next_to({(2, 2, 3)}, (2, 2, 7)))

    def test_compaction_preserves_overlap_order_and_air(self):
        original = Layout()
        original.box((0, 0, 0), (7, 5, 7), 'stone')
        original.box((2, 1, 2), (6, 3, 6), 'air')
        original.block((4, 1, 3), 'forever_adventures:wardstone')
        expected = World((8, 8, 8))
        for placement in original.boxes:
            expected.apply(placement)
        original.compact()
        actual = World((8, 8, 8))
        for placement in original.boxes:
            actual.apply(placement)
        self.assertEqual(actual.blocks, expected.blocks)

    def test_schematic_palette_and_rotation(self):
        self.assertEqual(list(palette_ids([0, -84, 2])), [0, 300])
        with self.assertRaisesRegex(ValueError, 'Truncated'):
            list(palette_ids([-128]))
        states = {'minecraft:stone':0, 'minecraft:spruce_stairs[facing=north]':300}
        for version in (2,3):
            root = {'Version':version, 'Width':2, 'Height':1, 'Length':1}
            if version == 2:
                root.update(Palette=states, BlockData=[0,-84,2])
            else:
                root['Blocks'] = {'Palette':states,'Data':[0,-84,2]}
            self.assertEqual(list(sponge(root))[1], ((1,0,0),'minecraft:spruce_stairs[facing=north]'))
        self.assertEqual(rotate_state('minecraft:spruce_stairs[facing=north]',1), 'minecraft:spruce_stairs[facing=east]')
        self.assertEqual(rotate_state('minecraft:oak_fence[north=true,west=true]',1), 'minecraft:oak_fence[east=true,north=true]')

    def test_missing_artwork_fails_validation(self):
        with TemporaryDirectory() as temporary:
            with self.assertRaises(FileNotFoundError):
                validate_media(Path(temporary), {'id': 'missing'}, {})

    def test_anchor_placement_and_atomic_collision(self):
        layout=Layout()
        layout.box((0,0,0),(15,0,15),'stone')
        layout.block((8,1,7),'stone')
        world=Composer((16,14,16),layout)
        local=Entrance((1,1,1),'north')
        target=Entrance((7,2,7),'east')
        # This is the importer output after a clockwise quarter turn.
        rotated={(-1,0,1):'minecraft:quartz_block',(-1,0,2):'minecraft:quartz_block'}
        with patch('map_composer.load_structure',return_value=rotated):
            placed=world.place('airlock.schem',local,target,rotations=(90,))
            self.assertEqual(placed.origin,(8,1,6))
            route=world.road((10,1,7),target.feet)
            self.assertEqual(route[-1],target.feet)
            snapshot=layout.boxes.copy()
            with self.assertRaisesRegex(ValueError,'Collision'):
                world.place('airlock.schem',local,target,rotations=(90,))
            self.assertEqual(layout.boxes,snapshot)

    def test_generated_terrain_and_bridge(self):
        terrain=Terrain(9,6,127,island=True)
        a=Composer((32,30,32)); b=Composer((32,30,32))
        for world in (a,b): world.terrain(terrain,(1,1),(30,30))
        self.assertEqual(a.layout.boxes,b.layout.boxes)
        self.assertGreater(len({edit['to']['y'] for edit in a.layout.boxes}),5)
        self.assertNotIn((1,0,1),a.world.blocks)
        layout=Layout()
        layout.box((0,0,0),(15,0,15),'stone')
        layout.block((2,2,6),'stone');layout.block((12,2,6),'stone')
        bridge=Composer((16,12,16),layout)
        bridge.bridge((2,3,6),(12,3,6))
        self.assertIn((12,3,6),bridge.world.reachable((2,3,6)))


if __name__ == '__main__':
    unittest.main()
