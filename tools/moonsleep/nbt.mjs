// nbt.mjs — 最小大端 NBT 读写（gzip），只服务结构方块 .nbt（StructureTemplate）。
// 只依赖 node:zlib / node:fs，不需要安装任何包。
import zlib from 'node:zlib';
import fs from 'node:fs';

const TAG_END = 0, TAG_BYTE = 1, TAG_SHORT = 2, TAG_INT = 3, TAG_LONG = 4, TAG_FLOAT = 5,
  TAG_DOUBLE = 6, TAG_BYTE_ARRAY = 7, TAG_STRING = 8, TAG_LIST = 9, TAG_COMPOUND = 10,
  TAG_INT_ARRAY = 11, TAG_LONG_ARRAY = 12;

/* ---------------- 写 ---------------- */

class Writer {
  constructor() { this.parts = []; }
  raw(buf) { this.parts.push(buf); }
  u1(v) { const b = Buffer.alloc(1); b.writeUInt8(v & 0xff); this.raw(b); }
  i2(v) { const b = Buffer.alloc(2); b.writeInt16BE(v); this.raw(b); }
  i4(v) { const b = Buffer.alloc(4); b.writeInt32BE(v); this.raw(b); }
  str(s) {
    const b = Buffer.from(s, 'utf8');
    const h = Buffer.alloc(2); h.writeUInt16BE(b.length);
    this.raw(h); this.raw(b);
  }
  buf() { return Buffer.concat(this.parts); }
}

// 值 -> {t:类型, v:值}
export const I = (v) => ({ t: TAG_INT, v });
export const S = (v) => ({ t: TAG_STRING, v });
export const C = (obj) => ({ t: TAG_COMPOUND, v: obj });
export const L = (list) => ({ t: TAG_LIST, v: list });       // 元素自动取类型，必须同型
export const I3 = (a) => ({ t: TAG_LIST, v: a.map(I), elem: TAG_INT });

function payload(w, tag) {
  switch (tag.t) {
    case TAG_BYTE: return w.u1(tag.v);
    case TAG_SHORT: return w.i2(tag.v);
    case TAG_INT: return w.i4(tag.v);
    case TAG_STRING: return w.str(tag.v);
    case TAG_LIST: {
      const list = tag.v;
      const elem = tag.elem ?? (list.length ? list[0].t : TAG_END);
      w.u1(elem); w.i4(list.length);
      for (const e of list) payload(w, e);
      return;
    }
    case TAG_COMPOUND: {
      for (const [k, v] of Object.entries(tag.v)) {
        w.u1(v.t); w.str(k); payload(w, v);
      }
      w.u1(TAG_END);
      return;
    }
    default: throw new Error('write: unsupported tag ' + tag.t);
  }
}

export function writeNbtFile(path, rootTag) {
  const w = new Writer();
  w.u1(TAG_COMPOUND);
  w.str('');            // 根名字为空，和原版结构文件一致
  payload(w, rootTag);
  fs.mkdirSync(path.replace(/[\\/][^\\/]+$/, ''), { recursive: true });
  fs.writeFileSync(path, zlib.gzipSync(w.buf(), { level: 9 }));
}

/* ---------------- 读 ---------------- */

class Reader {
  constructor(b) { this.b = b; this.i = 0; }
  u1() { const v = this.b.readUInt8(this.i); this.i += 1; return v; }
  i2() { const v = this.b.readInt16BE(this.i); this.i += 2; return v; }
  i4() { const v = this.b.readInt32BE(this.i); this.i += 4; return v; }
  str() { const n = this.b.readUInt16BE(this.i); this.i += 2; const s = this.b.toString('utf8', this.i, this.i + n); this.i += n; return s; }
}

function readPayload(r, t) {
  switch (t) {
    case TAG_BYTE: { const v = r.u1(); return { t, v }; }
    case TAG_SHORT: return { t, v: r.i2() };
    case TAG_INT: return { t, v: r.i4() };
    case TAG_STRING: return { t, v: r.str() };
    case TAG_LIST: {
      const et = r.u1(); const n = r.i4(); const v = [];
      for (let k = 0; k < n; k++) v.push(readPayload(r, et));
      return { t, v, elem: et };
    }
    case TAG_COMPOUND: {
      const v = {};
      for (;;) {
        const tt = r.u1(); if (tt === TAG_END) break;
        const name = r.str();
        v[name] = readPayload(r, tt);
      }
      return { t, v };
    }
    default: throw new Error('read: unsupported tag ' + t);
  }
}

export function readNbtFile(path) {
  const raw = fs.readFileSync(path);
  const buf = raw[0] === 0x1f && raw[1] === 0x8b ? zlib.gunzipSync(raw) : raw;
  const r = new Reader(buf);
  const t = r.u1();
  if (t !== TAG_COMPOUND) throw new Error('root not compound');
  r.str();
  return readPayload(r, TAG_COMPOUND);
}

/* ---------------- 结构便捷层 ---------------- */

/**
 * 写一个结构方块 nbt。
 * @param {string} path 输出路径（.nbt）
 * @param {{size:[number,number,number], palette:string[], cells:Map<string,number>, dataVersion:number, entities?:any[], blockEntities?:Map<string,object>}} s
 *        cells 的 key 是 "x,y,z"，value 是 palette 下标。
 *        blockEntities 可选：key 同样是 "x,y,z"，value 是方块实体的 NBT 复合标签（用 C/S/I 包装）。
 *        结构格式里方块实体的数据就挂在对应 block 条目的 `nbt` 字段上，所以这里只是把它并进同一个条目，
 *        而不是新增一份列表 —— 悬空的 nbt 会被结构模板忽略。
 */
export function writeStructure(path, s) {
  const blockEntities = s.blockEntities ?? new Map();
  const blocks = [];
  for (const [key, state] of s.cells) {
    const [x, y, z] = key.split(',').map(Number);
    const entry = { pos: I3([x, y, z]), state: I(state) };
    const nbt = blockEntities.get(key);
    if (nbt) entry.nbt = C(nbt);
    blocks.push(C(entry));
  }
  blocks.sort((a, b) => {
    const pa = a.v.pos.v.map((e) => e.v), pb = b.v.pos.v.map((e) => e.v);
    return pa[1] - pb[1] || pa[2] - pb[2] || pa[0] - pb[0];
  });
  const root = C({
    DataVersion: I(s.dataVersion),
    size: I3(s.size),
    palette: L(s.palette.map((name) => parseState(name))),
    blocks: L(blocks),
    entities: L(s.entities ?? []),
  });
  writeNbtFile(path, root);
  return { blocks: blocks.length, palette: s.palette.length, blockEntities: blockEntities.size };
}

const ROT = {
  north: 'north', south: 'south', east: 'east', west: 'west',
  up: 'up', down: 'down',
};

/** "minecraft:oak_stairs[facing=north,half=bottom]" -> NBT 复合标签 */
export function parseState(state) {
  const m = /^([a-z0-9_.\-]+:[a-z0-9_./\-]+)(?:\[(.*)\])?$/.exec(state);
  if (!m) throw new Error('bad block state: ' + state);
  const out = { Name: S(m[1]) };
  if (m[2]) {
    const props = {};
    for (const kv of m[2].split(',')) {
      const [k, v] = kv.split('=');
      if (!(k in ROT || true)) throw new Error('bad prop ' + kv);
      props[k] = S(v);
    }
    out.Properties = C(props);
  }
  return C(out);
}
