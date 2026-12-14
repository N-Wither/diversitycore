import copy
import json
from pathlib import Path
import unittest

from convert_blockbench import animations, geometry

EXAMPLE = Path(__file__).resolve().parent.parent / "examples"
SOURCE = EXAMPLE / "blockbench"


class ConversionTest(unittest.TestCase):
    def setUp(self):
        self.geometry = json.loads((SOURCE / "forest_spirit.geo.json").read_text())
        self.motion = json.loads((SOURCE / "forest_spirit.animation.json").read_text())

    def test_example_is_reproducible(self):
        model = geometry(self.geometry)
        motion = animations(self.motion, model, "animation.forest_spirit.")
        assets = EXAMPLE / "resourcepack/assets/diversitycore_example/diversitycore"
        for kind, value in (("models", model), ("animations", motion)):
            self.assertEqual(value, json.loads((assets / f"entity_{kind}/forest_spirit.json").read_text()))

    def test_lantern_ray_is_reproducible_and_distinct(self):
        name = "lantern_ray"
        model = geometry(json.loads((SOURCE / f"{name}.geo.json").read_text()))
        motion = animations(json.loads((SOURCE / f"{name}.animation.json").read_text()), model, f"animation.{name}.")
        assets = EXAMPLE / "resourcepack/assets/diversitycore_example/diversitycore"
        self.assertEqual(model, json.loads((assets / f"entity_models/{name}.json").read_text()))
        self.assertEqual(motion, json.loads((assets / f"entity_animations/{name}.json").read_text()))
        self.assertNotEqual({bone["name"] for bone in model["bones"]},
                            {bone["name"] for bone in geometry(self.geometry)["bones"]})

    def test_nested_pivots_rotation_and_uv(self):
        bones = self.geometry["minecraft:geometry"][0]["bones"]
        bones.append({"name": "nested", "parent": "crown", "pivot": [-1, 19, 2], "cubes": [
            {"origin": [-2, 19, 2], "size": [1, 2, 1], "uv": [48, 48], "pivot": [-1, 19, 2], "rotation": [0, 25, 0]}
        ]})
        converted = geometry(self.geometry)["bones"]
        self.assertEqual(converted[-2]["pivot"], [1, -2, 2])
        self.assertEqual(converted[-1]["parent"], "nested")
        self.assertEqual(converted[-1]["rotation"], [0, -25, 0])
        self.assertEqual(converted[-1]["cubes"][0], {"origin": [0, -2, 0], "size": [1, 2, 1], "u": 48, "v": 48})

    def test_multiple_channels_are_resampled(self):
        idle = self.motion["animations"]["animation.forest_spirit.idle"]
        idle["bones"]["core"] = {"position": {"0": [0, 0, 0], "2": [2, 4, 6]},
                                 "rotation": {"1": [15, 30, 45]}, "scale": [2, 1, 1]}
        result = animations(self.motion, geometry(self.geometry), "animation.forest_spirit.")
        self.assertEqual(result["states"]["idle"]["tracks"]["core"][1], {
            "time": 1, "translation": [-1, -2, 3], "rotation": [-15, -30, 45], "scale": [2, 1, 1]
        })

    def test_rejects_invalid_and_unsupported_input(self):
        cases = [("parent", "missing", "Missing parent"), ("parent", "crown", "cyclic"),
                 ("mirror", True, "Unsupported fields")]
        for key, value, error in cases:
            with self.subTest(value=value):
                invalid = copy.deepcopy(self.geometry)
                invalid["minecraft:geometry"][0]["bones"][1][key] = value
                with self.assertRaisesRegex(ValueError, error):
                    geometry(invalid)
        model = geometry(self.geometry)
        idle = self.motion["animations"]["animation.forest_spirit.idle"]
        idle["bones"]["ghost"] = {"rotation": [0, 0, 0]}
        with self.assertRaisesRegex(ValueError, "Unknown animation bone"):
            animations(self.motion, model, "animation.forest_spirit.")
        del idle["bones"]["ghost"]
        idle["bones"]["crown"]["rotation"] = {"0": {"post": [0, 0, 0], "lerp_mode": "catmullrom"}}
        with self.assertRaisesRegex(ValueError, "linear interpolation"):
            animations(self.motion, model, "animation.forest_spirit.")


if __name__ == "__main__":
    unittest.main()
