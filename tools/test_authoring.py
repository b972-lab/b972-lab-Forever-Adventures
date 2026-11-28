"""Focused regression tests for the chapter authoring checks."""
import unittest
from unittest.mock import patch
from tempfile import TemporaryDirectory
from pathlib import Path

from author_chapter import Layout, point
from validate_chapters import World, next_to, validate_media, validate_water
from structure_import import palette_ids, rotate_state, sponge
from map_composer import Composer, Entrance, Terrain
from construction import Occupancy, Volume, validate_architecture, water_feature


class AuthoringChecks(unittest.TestCase):
    def test_basin_rejects_a_breach_or_scripted_removal(self):
        layout = Layout()
        basins = []
        water_feature(layout, basins, [Volume((3, 2, 3), (4, 2, 4))], 'stone', [(3, 2, 3)])
        world = World((12, 12, 12))
        for box in layout.boxes:
            world.apply(box)
        validate_water(world, basins, {'goals': []})
        layout.block((3, 2, 2), 'air')
        world.apply(layout.boxes[-1])
        with self.assertRaisesRegex(ValueError, 'water boundary'):
            validate_water(world, basins, {'goals': []})

    def test_tree_checks_canopy_and_soil_before_placing(self):
        base = Layout()
        base.box((0, 0, 0), (19, 0, 19), 'moss_block')
        composer = Composer((20, 18, 20), base)
        planner = Occupancy(composer)
        planner.reserve('roof', Volume((6, 4, 6), (10, 8, 10)))
        self.assertFalse(planner.tree((5, 1, 6), 6, 'spruce'))
        self.assertTrue(planner.tree((15, 1, 15), 5, 'spruce'))

    def test_roof_validator_accepts_connected_eaves_and_detects_detached_slabs(self):
        from author_chapter import point
        layout = Layout()
        layout.column(3, 0, 4, 3, 'stone')
        layout.box((2, 4, 4), (4, 4, 4), 'stone_brick_slab')
        world = World((12, 12, 12))
        for box in layout.boxes:
            world.apply(box)
        checks = [{'id':'watch hut','roofs':[{'from':point((2,4,4)),'to':point((6,6,4))}]}]
        validate_architecture(world, checks)
        layout.block((6, 6, 4), 'stone_brick_slab')
        world.apply(layout.boxes[-1])
        with self.assertRaisesRegex(ValueError, 'detached roof'):
            validate_architecture(world, checks)

    def test_finished_rooms_and_fence_foundations_use_assembled_blocks(self):
        from construction import validate_architecture
        world=World((20,12,20))
        world.apply(dict(block="minecraft:stone", **{"from":point((2,2,2)), "to":point((8,2,8))}))
        plots=[{"id":"house","entries":[point((4,3,4))],
                "roomClearance":[{"from":point((3,3,3)),"to":point((5,4,5))}]}]
        validate_architecture(world,plots)
        world.apply(dict(block="minecraft:dirt", **{"from":point((4,4,4)), "to":point((4,4,4))}))
        with self.assertRaisesRegex(ValueError,"blocked entry|intrudes into room"):
            validate_architecture(world,plots)
        with self.assertRaisesRegex(ValueError,"unsupported block"):
            validate_architecture(world,[{"id":"pen","supports":[{
                "from":point((10,4,10)),"to":point((10,4,10))}]}])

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
        state='minecraft:spruce_stairs[facing=east,shape=inner_left]'
        self.assertEqual(rotate_state(state,0,True),'minecraft:spruce_stairs[facing=west,shape=inner_right]')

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
