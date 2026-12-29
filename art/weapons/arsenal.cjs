// Run after models.cjs. All weapon cuboids are axis-aligned and centered on Z = 8.
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');

const read = file => fs.readFileSync(path.resolve(__dirname, file), 'utf8');
const colors = [...read('alloy.svg').matchAll(/fill="(#[\da-f]{6})"/gi)].map(m => m[1]);
assert.equal(colors.length, 64);

function render(id, index) {
  const { elements, textures } = JSON.parse(read('../../src/main/resources/assets/ancient_relics/models/item/' + id + '.json'));
  assert.equal(textures.alloy, 'ancient_relics:item/alloy');
  const low = Math.min(...elements.map(e => e.from[1]));
  const high = Math.max(...elements.map(e => e.to[1]));
  const scale = 246 / (high - low);
  const midX = 140 + 280 * index;
  const paths = ['  <g id="' + id + '">'];

  // Oblique projection: show the bright tops and shaded sides, and lean the shafts to the right.
  function project(x, y, z) {
    const u = 0.94 * (x - 8) - 0.36 * (z - 8);
    const v = 0.98 * ((high + low) / 2 - y) + 0.22 * (z - 8) + 0.08 * (x - 8);
    const px = midX + scale * (0.966 * u - 0.259 * v);
    const py = 135 + scale * (0.259 * u + 0.966 * v);
    assert(Math.abs(px - midX) < 140 && py > 0 && py < 270);
    return px.toFixed(1) + ',' + py.toFixed(1);
  }

  for (const { from, to, faces, rotation } of elements.sort((a, b) => a.to[2] - b.to[2])) {
    const [x, y, back] = from, [X, Y, Z] = to;
    assert(!rotation && back + Z === 16);
    // shortcut: the central support hides an inlay's back; split faces if future inlays span gaps.
    const under = elements.filter(e => e.to[2] < Z && e.from[0] <= (x + X) / 2 && e.to[0] >= (x + X) / 2
      && e.from[1] <= (y + Y) / 2 && e.to[1] >= (y + Y) / 2);
    const z = Math.max(back, ...under.map(e => e.to[2]));
    const top = project(X, Y, Z), left = project(x, Y, Z), bottom = project(X, y, Z), far = project(X, Y, z);
    function paint(face, corners) {
      const [u, v] = face.uv;
      const color = colors[Math.floor(v / 2) * 8 + Math.floor(u / 2)];
      assert(color && face.texture === '#alloy');
      paths.push('    <path fill="' + color + '" stroke="' + color + '" d="M' + corners.join(' ') + 'Z"/>');
    }
    paint(faces.up, [left, project(x, Y, z), far, top]);
    paint(faces.east, [top, far, project(X, y, z), bottom]);
    paint(faces.south, [left, top, bottom, project(x, y, Z)]);
  }
  return paths.join('\n') + '\n  </g>';
}

const weapons = ['tideheart', 'emberblade', 'stormspear'].map(render);
fs.writeFileSync(path.join(__dirname, 'arsenal.svg'),
  '<svg xmlns="http://www.w3.org/2000/svg" width="840" height="270" viewBox="0 0 840 270" stroke-width=".45" stroke-linejoin="round">\n'
  + weapons.join('\n') + '\n</svg>\n');
