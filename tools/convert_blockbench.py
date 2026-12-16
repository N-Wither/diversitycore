#!/usr/bin/env python3
"""Convert Blockbench Bedrock box-UV geometry and linear numeric animations."""
import argparse
import json
import math
from pathlib import Path

STATES = set("idle walk run attack hurt death jump swim fly".split())


def fields(value, allowed):
    if not isinstance(value, dict):
        raise ValueError("Expected a JSON object")
    unsupported = sorted(value.keys() - set(allowed.split()))
    if unsupported:
        raise ValueError("Unsupported fields: " + ", ".join(unsupported))


def vec(value, size=3):
    if not isinstance(value, list) or len(value) != size or any(
        type(n) not in (int, float) or not math.isfinite(n) for n in value
    ):
        raise ValueError(f"Expected {size} finite numeric values: {value!r}")
    return value


def point(v):
    x, y, z = vec(v)
    return [-x, -y, z]


def relative(a, b):
    return [x - y for x, y in zip(a, b)]


def geometry(source):
    fields(source, "format_version minecraft:geometry")
    if source["format_version"] not in {"1.12.0", "1.14.0", "1.16.0", "1.21.0"}:
        raise ValueError("Expected modern Bedrock geometry format 1.12.0–1.21.0")
    models = source["minecraft:geometry"]
    if len(models) != 1:
        raise ValueError("Export exactly one model per geometry file")
    model = models[0]
    fields(model, "description bones")
    description = model["description"]
    fields(description, "identifier texture_width texture_height visible_bounds_width visible_bounds_height visible_bounds_offset")
    width, height = (description[key] for key in ("texture_width", "texture_height"))
    if any(type(n) is not int or not 1 <= n <= 4096 for n in (width, height)):
        raise ValueError("Texture size must use integers between 1 and 4096")

    bones = model["bones"]
    by_name = {}
    for bone in bones:
        fields(bone, "name parent pivot rotation cubes")
        name = bone["name"]
        if name in by_name or not name or any(c not in "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_.-" for c in name):
            raise ValueError(f"Invalid or duplicate bone name: {name}")
        by_name[name] = bone

    def pivot(bone):
        return point(bone.get("pivot", [0, 0, 0]))

    def cube_data(cube, owner_pivot):
        size = vec(cube["size"])
        x, y, z = vec(cube["origin"])
        u, v = vec(cube["uv"], 2)
        if any(n <= 0 for n in size) or any(type(n) is not int or n < 0 for n in (u, v)):
            raise ValueError("Expected positive cube dimensions and nonnegative integer box UV")
        if u + 2 * (size[0] + size[2]) > width or v + size[1] + size[2] > height:
            raise ValueError("Cube UV exceeds texture dimensions")
        return {"origin": relative([-x - size[0], -y - size[1], z], owner_pivot),
                "size": size, "u": u, "v": v}

    output = []
    for name, bone in by_name.items():
        parent = bone.get("parent")
        seen = {name}
        cursor = parent
        while cursor is not None:
            if cursor not in by_name or cursor in seen:
                raise ValueError(f"Missing parent or cyclic hierarchy in bone {name}: {cursor}")
            seen.add(cursor)
            cursor = by_name[cursor].get("parent")
        absolute = pivot(bone)
        offset = relative(absolute, pivot(by_name[parent]) if parent else [0, -24, 0])
        converted = {"name": name, "pivot": offset}
        if parent:
            converted["parent"] = parent
        if "rotation" in bone:
            converted["rotation"] = point(bone["rotation"])
        direct = []
        output.append(converted)
        for index, cube in enumerate(bone.get("cubes", [])):
            fields(cube, "origin size uv rotation pivot")
            rotation = point(cube.get("rotation", [0, 0, 0]))
            if any(rotation):
                if "pivot" not in cube:
                    raise ValueError(f"Rotated cube in {name} requires an explicit pivot")
                cube_pivot = point(cube["pivot"])
                generated = f"_cube_{len(output)}_{index}"
                if generated in by_name:
                    raise ValueError(f"Reserved generated bone name {generated}")
                output.append({"name": generated, "parent": name, "pivot": relative(cube_pivot, absolute),
                               "rotation": rotation, "cubes": [cube_data(cube, cube_pivot)]})
            else:
                direct.append(cube_data(cube, absolute))
        if direct:
            converted["cubes"] = direct
        if len(direct) > 64:
            raise ValueError(f"Too many cubes in bone {name}")
    if not 1 <= len(output) <= 128:
        raise ValueError("Converted geometry must contain 1–128 bones")
    return {"schema": 1, "texture_width": width, "texture_height": height, "bones": output}


def track(value):
    if isinstance(value, list):
        return {0.0: vec(value)}
    if not isinstance(value, dict) or not value:
        raise ValueError("Expected a numeric vector or a map of timed vectors")
    result = {}
    for key, frame in value.items():
        time = float(key)
        if not math.isfinite(time) or time < 0 or time in result:
            raise ValueError(f"Invalid or duplicate timestamp {key}")
        if isinstance(frame, dict):
            fields(frame, "lerp_mode pre post")
            if frame.get("lerp_mode", "linear") != "linear" or (
                "pre" in frame and "post" in frame and frame["pre"] != frame["post"]
            ):
                raise ValueError("Use linear interpolation with continuous keyframes")
            frame = frame.get("post", frame.get("pre"))
        result[time] = vec(frame)
    return dict(sorted(result.items()))


def sample(track, time):
    previous_time, previous = next(iter(track.items()))
    for next_time, value in track.items():
        if time <= previous_time:
            return previous
        if time <= next_time:
            fraction = (time - previous_time) / (next_time - previous_time)
            return [a + (b - a) * fraction for a, b in zip(previous, value)]
        previous_time, previous = next_time, value
    return previous


def animations(source, model, prefix):
    fields(source, "format_version animations")
    if source["format_version"] != "1.8.0":
        raise ValueError("Expected Bedrock animation format 1.8.0")
    names = {bone["name"] for bone in model["bones"]}
    states = {}
    for name, clip in source["animations"].items():
        state = name.removeprefix(prefix)
        if not name.startswith(prefix) or state not in STATES or state in states:
            raise ValueError(f"Unexpected animation {name}; expected {prefix}<state>")
        fields(clip, "animation_length loop bones")
        duration = clip["animation_length"]
        loop = clip.get("loop", False)
        if type(duration) not in (int, float) or not 0.01 <= duration <= 120 or type(loop) is not bool:
            raise ValueError(f"Invalid duration or loop mode in {name}")
        if loop and state in {"attack", "hurt", "death"}:
            raise ValueError(f"{state} must be a one-shot animation")
        tracks = {}
        for bone, channels in clip["bones"].items():
            if bone not in names:
                raise ValueError(f"Unknown animation bone {bone} in {name}")
            fields(channels, "position rotation scale")
            curves = {channel: track(value) for channel, value in channels.items()}
            times = sorted({time for curve in curves.values() for time in curve})
            if not times or len(times) > 256 or times[-1] > duration:
                raise ValueError(f"Invalid keyframe count or time beyond duration in {name}/{bone}")
            frames = []
            for time in times:
                frame = {"time": time}
                for channel, curve in curves.items():
                    value = sample(curve, time)
                    if channel == "scale":
                        if any(n <= 0 for n in value):
                            raise ValueError(f"Nonpositive scale in {name}/{bone}")
                        frame[channel] = value
                    else:
                        frame["translation" if channel == "position" else channel] = point(value)
                frames.append(frame)
            tracks[bone] = frames
        states[state] = {"duration": duration, "loop": loop, "tracks": tracks}
    return {"schema": 1, "states": states}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("geometry", type=Path)
    parser.add_argument("animations", type=Path)
    parser.add_argument("assets", type=Path, help="Resource-pack assets/<namespace> directory")
    parser.add_argument("name", help="Simple entity asset name")
    args = parser.parse_args()
    if not args.name or any(c not in "abcdefghijklmnopqrstuvwxyz0123456789_-" for c in args.name):
        parser.error("name must consist of lowercase ASCII letters, numbers, hyphens or underscores")
    try:
        model = geometry(json.loads(args.geometry.read_text(encoding="utf-8")))
        motion = animations(json.loads(args.animations.read_text(encoding="utf-8")), model,
                            f"animation.{args.name}.")
        for kind, value in (("models", model), ("animations", motion)):
            output = args.assets / "diversitycore" / f"entity_{kind}" / f"{args.name}.json"
            output.parent.mkdir(parents=True, exist_ok=True)
            output.write_text(json.dumps(value, indent=2, allow_nan=False) + "\n", encoding="utf-8")
    except (OSError, ValueError, KeyError, TypeError) as exc:
        parser.exit(2, f"{parser.prog}: {exc}\n")


if __name__ == "__main__":
    main()
