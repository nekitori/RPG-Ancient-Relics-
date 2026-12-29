"""Build the 1.21.1 Tide Beacon. Coordinates below are relative to the centre of its buried base."""
import gzip
import hashlib
import io
import struct
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/data/ancient_relics/structure/tide_beacon.nbt"
SIZE = [13, 23, 13]
CHEST = (6, 2, 5)
LOOT = "ancient_relics:chests/tide_beacon"
BRICK, DARK, LIGHT = "prismarine_bricks", "dark_prismarine", "sea_lantern"
COPPER, JADE = "waxed_cut_copper", "waxed_oxidized_cut_copper"
CUT, CARVED = "cut_sandstone", "chiseled_sandstone"
STONE = ("tuff_bricks", "stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks")
SAND = (CUT, "sandstone", "smooth_sandstone", CUT, CUT)
AIR = "air"


def octagon(radius, corner):
    for x in range(-radius, radius + 1):
        for z in range(-radius, radius + 1):
            outer, inner = sorted((abs(x), abs(z)), reverse=True)
            if outer + inner <= radius + corner:
                yield x, z, outer, inner, outer == radius or outer + inner == radius + corner


def build():
    blocks = {}

    def put(x, y, z, block, **props):
        pos = x + 6, y, z + 6
        assert all(0 <= p < n for p, n in zip(pos, SIZE)), pos
        blocks[pos] = block, tuple(sorted(props.items()))

    # Two courses of buried masonry and a compass rose, flush with the beach.
    for x, z, r, s, rim in octagon(6, 3):
        put(x, 0, z, STONE[(x + 3 * z) % 4])
        floor = STONE[(x * z + z) % 4] if rim else "polished_tuff"
        if r <= 4:
            floor = DARK if r + s == 3 else BRICK
            if s == 0:
                floor = COPPER if r == 3 else CUT
            if r == s == 2:
                floor = LIGHT
        put(x, 1, z, floor)
        if not rim or (z == 6 and abs(x) <= 1):
            for y in range(2, 6):
                put(x, y, z, AIR)

    # Thick octagonal vault, shell windows, and a three-wide arch facing +Z.
    for x, z, r, s, rim in octagon(4, 2):
        for y in range(2, 7):
            block = AIR
            if rim:
                block = STONE[(x * z + y + x) % 4] if y == 2 else SAND[(x + y * z) % 5]
                if s >= 2:
                    block = BRICK if y in (2, 5) else DARK
                elif z == 4:
                    block = AIR if y <= 4 else (LIGHT if x == 0 and y == 5 else CUT)
                elif y in (3, 4):
                    block = "cyan_stained_glass" if s == 0 else "waxed_weathered_copper_grate"
                elif y == 5 and s == 0:
                    block = CARVED
                if y == 6:
                    block = JADE if s == 0 else DARK
            put(x, y, z, block)
        if rim:
            put(x, 7, z, "waxed_weathered_cut_copper_slab", type="bottom", waterlogged="false")
    for side in (-1, 1):
        put(side, 4, 4, "smooth_sandstone_stairs", facing="west" if side < 0 else "east",
            half="top", shape="straight", waterlogged="false")
        for y, block in enumerate((DARK, BRICK, LIGHT, COPPER), 2):
            put(2 * side, y, 5, block)
        for end in (-1, 1):
            for y, block in enumerate(("tuff_bricks", "polished_tuff", BRICK, CARVED), 2):
                put(4 * side, y, 3 * end, block)
                put(3 * side, y, 4 * end, block)
            # Uneven remains of the outer quay.
            for y in range(2, 4 + end * side):
                put(5 * side, y, 3 * end, STONE[(y + end) % 4])
            put(5 * side, 4 + end * side, 3 * end, "prismarine_brick_slab", type="bottom", waterlogged="false")
    put(0, 5, 5, "waxed_cut_copper_slab", type="top", waterlogged="false")
    put(0, 6, 5, BRICK)
    put(0, 5, 4, LIGHT)
    put(0, 4, -4, LIGHT)
    put(0, 4, -3, "cyan_stained_glass")
    put(0, 3, -3, CARVED)
    put(0, 2, -1, "chest", facing="south", type="single", waterlogged="false")

    # Narrow shaft. Three tall windows face the horizon; the rear pier carries the ladder.
    for x, z, r, s, rim in octagon(3, 1):
        put(x, 7, z, BRICK if rim else "polished_tuff")
        for y in range(8, 14):
            block = AIR
            if rim:
                if r == 2:
                    block = DARK if y in (8, 13) else BRICK
                elif s == 0 and 9 <= y <= 12:
                    block = LIGHT if y == 9 else "cyan_stained_glass"
                elif y in (8, 13):
                    block = COPPER if s == 0 else JADE
                else:
                    block = CARVED if y == 11 else SAND[(x * y + z) % 5]
            put(x, y, z, block)
    for side in (-1, 1):
        for end in (-1, 1):
            put(2 * side, 13, 3 * end, "chiseled_tuff_bricks")
            put(3 * side, 13, 2 * end, "chiseled_tuff_bricks")

    # A walkable gallery with an open lantern room. The glass filters the lamp on all four sides.
    for x, z, r, s, rim in octagon(4, 2):
        put(x, 14, z, DARK if rim else BRICK)
        for y in range(15, 19):
            block = AIR
            if rim and y == 15:
                block = COPPER if s == 2 else "waxed_oxidized_copper_grate"
            if r == s == 2:
                block = COPPER if y in (15, 18) else DARK
            if r == 0:
                block = LIGHT
            elif r == 1 and s == 0:
                block = "cyan_stained_glass" if y in (16, 17) else JADE
            put(x, y, z, block)
        put(x, 19, z, COPPER if rim else DARK)
    for x, z, r, s, rim in octagon(3, 1):
        put(x, 20, z, JADE if rim else "waxed_weathered_cut_copper")
    for x, z, r, s, rim in octagon(1, 1):
        put(x, 21, z, COPPER if s else DARK)
    put(0, 22, 0, "lightning_rod", facing="up", powered="false", waterlogged="false")

    # Preserve the ladder opening through both floors. The clear rear landing is at y=15.
    for y in range(2, 15):
        put(-1, y, -3, DARK)
        put(-1, y, -2, "ladder", facing="south", waterlogged="false")

    def block_at(x, y, z):
        return blocks[x, y, z][0]

    assert [pos for pos, (block, _) in blocks.items() if block == "chest"] == [CHEST]
    assert block_at(6, 3, 5) == AIR and block_at(6, 1, 5) != AIR
    for z in range(6, 13):
        assert block_at(6, 1, z) != AIR and block_at(6, 2, z) == block_at(6, 3, z) == AIR
    assert all(block_at(5, y, z) == AIR for y in (2, 3) for z in (5, 6))
    assert all(block_at(5, y, 4) == "ladder" and block_at(5, y, 3) == DARK for y in range(2, 15))
    assert all(block_at(5, y, z) == AIR for y in (15, 16) for z in (3, 4))
    assert all(block_at(6, y, 6) == LIGHT for y in range(15, 19))

    palette = {}
    entries = []
    for pos, state in sorted(blocks.items(), key=lambda b: (b[0][1], b[0][0], b[0][2])):
        entry = {"pos": list(pos), "state": palette.setdefault(state, len(palette))}
        if pos == CHEST:
            entry["nbt"] = {"id": "minecraft:chest", "LootTable": LOOT}
        entries.append(entry)
    states = []
    for name, props in palette:
        state = {"Name": "minecraft:" + name}
        if props:
            state["Properties"] = dict(props)
        states.append(state)
    return {"DataVersion": 3955, "size": SIZE, "palette": states, "blocks": entries, "entities": []}


# Only the four NBT payload types used by this template. All names and values are ASCII.
TAGS = {int: 3, str: 8, list: 9, dict: 10}


def encode(value):
    if isinstance(value, int):
        return struct.pack(">i", value)
    if isinstance(value, str):
        return struct.pack(">H", len(value)) + value.encode("ascii")
    if isinstance(value, list):
        kind = type(value[0]) if value else dict
        assert all(type(item) is kind for item in value)
        return struct.pack(">Bi", TAGS[kind], len(value)) + b"".join(map(encode, value))
    return b"".join(bytes([TAGS[type(v)]]) + encode(k) + encode(v) for k, v in value.items()) + b"\0"


def compress(root):
    buffer = io.BytesIO()
    with gzip.GzipFile(fileobj=buffer, mode="wb", mtime=0) as stream:
        stream.write(b"\x0a\0\0" + encode(root))
    return buffer.getvalue()


if __name__ == "__main__":
    template = build()
    data = compress(template)
    assert data == compress(build())
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_bytes(data)
    print(f"{OUT.name}: {len(template['blocks'])} blocks, {len(template['palette'])} states, "
          f"{len(data)} bytes, SHA-256 {hashlib.sha256(data).hexdigest()}")
