"""Focused regression tests for the chapter authoring checks."""
import unittest
from tempfile import TemporaryDirectory
from pathlib import Path

from author_chapter import Layout
from validate_chapters import World, next_to, validate_media
from structure_import import palette_ids, rotate_state, sponge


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


if __name__ == '__main__':
    unittest.main()
