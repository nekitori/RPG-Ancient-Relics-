// Run with Node.js. The columns in alloy.svg run from shadow to highlight.
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');

const root = path.resolve(__dirname, '../../src/main/resources/assets/ancient_relics');
const elements = [];
const round = value => Math.round(value * 1000) / 1000;

function face(color) {
  const x = color % 8 * 2;
  const y = Math.floor(color / 8) * 2;
  return { uv: [x + 0.125, y + 0.125, x + 1.875, y + 1.875], texture: '#alloy' };
}

// Offset X from the shaft; Y is absolute. Z is symmetric so inlays show in both hands.
function box(x, bottom, top, width, depth, color) {
  const col = color % 8;
  const side = face(color - Math.min(col, 2));
  const front = face(color);
  const up = face(color + Math.min(7 - col, 2));
  const element = {
    from: [8 + x - width / 2, bottom, 8 - depth / 2].map(round),
    to: [8 + x + width / 2, top, 8 + depth / 2].map(round),
    faces: { north: front, south: front, east: side, west: side, up, down: side }
  };
  if (color >= 20 && color <= 39 && col >= 4) element.shade = false;
  elements.push(element);
}

function pair(offset, ...rest) {
  box(-offset, ...rest);
  box(offset, ...rest);
}

function transform(rotation, translation, scale) {
  return { rotation, translation, scale: Array.isArray(scale) ? scale : [scale, scale, scale] };
}

function save(name, third, first, centerY, guiScale, fixedScale) {
  const shift = (8 - centerY) * guiScale;
  const gui = transform([0, 0, -45], [round(shift / Math.SQRT2), round(shift / Math.SQRT2), 0],
    [round(guiScale * 1.45), guiScale, guiScale]);
  const upright = (yaw, scale) => transform([0, yaw, 0], [0, round((8 - centerY) * scale), 0], scale);
  // Left-hand translation, yaw and roll are mirrored by the client.
  const display = {
    thirdperson_righthand: third, thirdperson_lefthand: third,
    firstperson_righthand: first, firstperson_lefthand: first,
    gui, ground: upright(0, 0.28), fixed: upright(180, fixedScale), head: upright(0, fixedScale)
  };
  for (const {from, to, faces} of elements) {
    assert(from.every((lo, i) => lo >= -16 && lo < to[i] && to[i] <= 32), name);
    for (const {uv} of Object.values(faces)) {
      assert(uv.every(v => v >= 0 && v <= 16) && uv[0] < uv[2] && uv[1] < uv[3], name);
    }
    for (const x of [from[0], to[0]]) for (const y of [from[1], to[1]]) {
      const extents = Math.abs((x - 8) * gui.scale[0]) + Math.abs((y - centerY) * guiScale);
      assert(extents < 8 * Math.SQRT2, name + ' exceeds its inventory slot');
    }
  }
  const lines = elements.map(element => '    ' + JSON.stringify(element));
  const headers = { gui_light: 'front', textures: { alloy: 'ancient_relics:item/alloy', particle: '#alloy' }, display };
  const json = JSON.stringify(headers, null, 2).slice(0, -2) + ',\n  "elements": [\n' + lines.join(',\n') + '\n  ]\n}\n';
  fs.writeFileSync(path.join(root, 'models/item', name + '.json'), json);
  console.log(name, elements.length, 'cuboids');
  elements.length = 0;
}

// Tideheart — bronze tines curl around a suspended drop of seawater.
box(0, -8.8, 19, 1.85, 1.8, 2);
box(0, -10.5, -8.5, 1.4, 1.4, 20);
box(0, -9, -7.5, 2.45, 2.35, 12);
box(0, -7.5, -7, 2, 1.95, 10);
box(0, -6.6, -6, 2, 1.95, 21);
box(0, -5.9, 3.8, 0.45, 1.88, 18);
box(0, 4.2, 11.9, 2.1, 2.05, 49);
for (const y of [4, 11.5, 16.8]) box(0, y, y + 0.65, 2.45, 2.4, 13);
for (const y of [5.4, 7, 8.6, 10.2]) box(0, y, y + 0.35, 2.2, 2.15, 51);
box(0, 12.2, 16.8, 0.55, 1.96, 20);
box(0, 17.45, 18.1, 2.5, 2.3, 10);
box(0, 18.1, 19.5, 3.1, 2.7, 11);
box(0, 19.5, 21, 5.2, 3.2, 12);
box(0, 21, 22.25, 7.7, 2.8, 13);
box(0, 19.2, 21.7, 2.6, 3.5, 17);
box(0, 19.7, 21.2, 1.5, 3.75, 21);
box(0, 20.25, 21.15, 0.65, 3.95, 23);
pair(3.25, 20.55, 21.1, 1.45, 2.25, 10);
pair(4.35, 21.25, 23, 1.85, 2.45, 11);
pair(5, 22.95, 24.55, 2.1, 2.25, 12);
pair(5.85, 24.5, 26.55, 1.9, 1.95, 13);
pair(6.3, 26.55, 28.9, 1, 1.45, 14);
pair(6.55, 28.9, 30, 0.5, 0.85, 15);
pair(3.9, 21.95, 23.65, 0.9, 2.6, 14);
pair(4.3, 23.65, 24.9, 0.8, 2.4, 15);
pair(5.5, 24.8, 26, 0.7, 2.25, 15);
pair(4.8, 20, 21.5, 0.75, 1.1, 9);
pair(4.8, 18.9, 20.05, 1.25, 1.35, 21);
box(0, 22.4, 23.45, 2.5, 2.5, 17);
box(0, 23.45, 24.5, 4.65, 3.4, 18);
box(0, 24.5, 26.65, 5.55, 4.1, 19);
box(0, 26.65, 28.1, 4, 3.45, 20);
box(0, 28.1, 29.7, 2.5, 2.7, 21);
box(0, 29.7, 31.25, 1.1, 1.55, 22);
box(0, 23.95, 27.1, 2.55, 4.25, 21);
box(0, 24.95, 26.1, 4.2, 4.42, 22);
box(0, 24.15, 27.25, 1.15, 4.6, 23);
box(-1, 27.05, 28.35, 0.85, 3.75, 23);
save('tideheart', transform([44, -26, -4], [0, -1.65, 1.7], 0.84),
  transform([-18, -21, -8], [0.1, -0.8, -2.5], 0.62), 11.7, 0.397, 0.36);

// Emberblade — a weighty, staggered obsidian spine with a molten edge.
box(0, -1.5, 8.7, 1.85, 1.75, 49);
box(0, -2.25, -0.3, 3.3, 2.75, 10);
box(0, -1.9, -0.65, 1.75, 3, 29);
box(0, -0.4, 0.35, 2.5, 2.45, 13);
for (const y of [1, 2.45, 3.9, 5.35, 6.8]) box(0, y, y + 0.55, 2, 2, 58);
box(0, 7.35, 8.5, 2.5, 2.5, 12);
box(0, 8.5, 10, 8.5, 3.05, 9);
box(0, 10, 10.55, 7.5, 3.2, 13);
box(-4.75, 7.6, 9.5, 2.3, 2.6, 11);
box(-5.4, 6.4, 7.6, 1.65, 2, 13);
box(-5.85, 5.2, 6.4, 0.8, 1.3, 14);
box(4.5, 9, 11, 2.1, 2.65, 11);
box(5.2, 11, 12.7, 1.65, 2, 13);
box(5.65, 12.7, 14.5, 0.75, 1.5, 14);
box(0, 8.05, 10.9, 3.75, 3.6, 11);
box(0, 7.65, 11.55, 2.25, 3.8, 14);
box(0, 8.4, 10.75, 2.45, 4.05, 56);
box(0, 8.75, 10.4, 1.6, 4.3, 28);
box(0, 9.05, 10.1, 0.85, 4.5, 31);
box(0, 10.55, 24, 5.15, 2.25, 0);
box(0.5, 24, 26.5, 4.15, 2, 56);
box(1.05, 26.5, 28.5, 3.05, 1.55, 26);
box(1.6, 28.5, 30, 1.95, 1.3, 28);
box(2.1, 30, 31.3, 0.95, 0.85, 30);
box(2.6, 11.1, 26.1, 1.45, 1.4, 27);
box(3.2, 13, 24, 0.85, 0.85, 29);
box(2, 11.7, 25.55, 0.7, 2.45, 29);
box(1.75, 14, 21.5, 0.45, 2.55, 31);
box(1.3, 23.75, 27.5, 0.9, 2.35, 30);
box(1.25, 27.5, 29.25, 0.7, 1.85, 31);
box(-1.85, 11, 23.5, 1.15, 2.5, 58);
box(-2.8, 12, 14, 1.2, 2, 2);
box(-3.2, 14, 15, 0.65, 1.35, 27);
box(-2.75, 17, 20, 1.1, 1.85, 2);
box(-3, 20, 21.8, 0.65, 1.3, 28);
box(-0.15, 11.55, 14.5, 0.85, 2.75, 27);
box(0.35, 14.5, 17.15, 0.8, 2.7, 28);
box(-0.55, 16.6, 18.1, 1.1, 2.65, 29);
box(-0.9, 18.1, 20.2, 0.7, 2.6, 28);
box(0.1, 20.2, 22.05, 1.6, 2.75, 27);
box(0.7, 22.05, 23.4, 0.65, 2.6, 29);
save('emberblade', transform([10, -60, 0], [0, 1.1, 2.15], 0.79),
  transform([-24, -27, -3], [0, 0.5, -2.75], 0.68), 15.1, 0.54, 0.45);

// Stormspear — silver split fins, a long violet conductor and a lightning channel.
box(0, -10, 19, 1.7, 1.65, 40);
box(0, -11.2, -9.4, 1.4, 1.25, 37);
box(0, -9.45, -8.25, 2.5, 2.3, 45);
box(0, -8.25, -6.5, 2, 1.95, 34);
box(0, -6.5, 4.4, 0.55, 1.76, 35);
box(0, 4.35, 11.35, 2, 1.95, 1);
for (const y of [4, 10.9, 15.9, 17.4]) box(0, y, y + 0.7, 2.35, 2.2, 44);
for (const y of [5.25, 6.9, 8.55, 10.2]) box(0, y, y + 0.3, 2.2, 2.1, 34);
box(0, 11.65, 15.9, 0.65, 1.83, 36);
box(0, 16.55, 17.4, 2.1, 2.05, 38);
box(0, 18.1, 19.25, 3.2, 2.45, 41);
box(0, 19.25, 20.25, 4.9, 2.7, 44);
pair(2.8, 19.6, 21.7, 1.85, 2.25, 43);
pair(3.75, 21.7, 23.5, 1.5, 1.85, 45);
pair(4.15, 23.5, 25.45, 0.8, 1.3, 47);
pair(2.55, 18.5, 19.7, 0.85, 1.7, 35);
pair(3.1, 17.25, 18.55, 0.65, 1, 37);
pair(2.75, 20.7, 22, 0.85, 2.32, 36);
pair(3.5, 22, 23, 0.65, 2.05, 38);
box(0, 20.25, 21.9, 3.3, 2.4, 33);
box(0, 21.9, 24, 4.25, 2.55, 34);
box(0, 24, 26.65, 3.25, 2.1, 35);
box(0, 26.65, 29, 2.25, 1.75, 36);
box(0, 29, 31.95, 1, 1.25, 38);
pair(1.85, 22.25, 24.05, 0.6, 2.65, 45);
pair(1.35, 24.05, 26.4, 0.65, 2.3, 46);
pair(0.9, 26.55, 28.8, 0.5, 1.9, 47);
box(0, 18.75, 20.4, 1.85, 2.95, 36);
box(0, 19.15, 20, 0.85, 3.15, 39);
box(-0.45, 20.5, 22.9, 0.65, 2.8, 38);
box(0, 22.85, 23.6, 1.75, 3, 39);
box(0.55, 23.6, 25.1, 0.65, 2.9, 39);
box(0.2, 25, 25.85, 1.5, 2.75, 38);
box(-0.3, 25.85, 27.65, 0.65, 2.5, 39);
box(0, 27.65, 30.2, 0.45, 2.1, 39);
save('stormspear', transform([24, -47, 0], [0, -1.65, 1.7], 0.87),
  transform([-28, -20, -6], [0.25, -0.2, -2.25], 0.66), 10.45, 0.455, 0.35);
