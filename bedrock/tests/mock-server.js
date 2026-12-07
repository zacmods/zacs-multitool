// A small imitation of @minecraft/server, just enough to run Zac's Multitool's script in Node.
// It copies Bedrock's key behaviours: container.getItem returns a copy, dynamic properties only on
// non-stackable items, lore limited to 20 lines, enchantments through the enchantable component.

export const GameMode = { Survival: "Survival", Creative: "Creative", Adventure: "Adventure", Spectator: "Spectator" };
export const CommandPermissionLevel = { Any: 0, GameDirectors: 1, Admin: 2, Host: 3, Owner: 4 };
export const CustomCommandStatus = { Success: 0, Failure: 1 };
export const EnchantmentTypes = { get: (id) => ({ id }) };

const TOOL_TAGS = {
  pickaxe: "minecraft:is_pickaxe", axe: "minecraft:is_axe", shovel: "minecraft:is_shovel",
  hoe: "minecraft:is_hoe", sword: "minecraft:is_sword",
};
const MAX = { wooden: 59, stone: 131, iron: 250, golden: 32, diamond: 1561, netherite: 2031, copper: 190 };

function itemInfo(typeId) {
  const short = typeId.split(":")[1];
  if (typeId === "minecraft:shears") return { tags: ["minecraft:is_shears", "minecraft:is_tool"], max: 238, stackable: false };
  if (typeId === "minecraft:mace") return { tags: ["minecraft:is_sword"], max: 500, stackable: false };
  if (typeId === "zacs_multitool:multitool") return { tags: ["zacs_multitool:multitool"], max: 0, stackable: false };
  const m = /^([a-z]+)_(pickaxe|axe|shovel|hoe|sword)$/.exec(short);
  if (m) return { tags: [TOOL_TAGS[m[2]], "minecraft:is_tool"], max: MAX[m[1]], stackable: false };
  if (typeId === "minecraft:nope") throw new Error("unknown item");
  return { tags: [], max: 0, stackable: true };
}

export class ItemStack {
  constructor(typeId, amount = 1) {
    const info = itemInfo(typeId);
    this.typeId = typeId;
    this.amount = amount;
    this.nameTag = undefined;
    this.keepOnDeath = false;
    this._info = info;
    this._lore = [];
    this._props = new Map();
    this._damage = 0;
    this._ench = [];
  }
  get isStackable() { return this._info.stackable; }
  get localizationKey() { return `item.${this.typeId.split(":")[1]}.name`; }
  hasTag(t) { return this._info.tags.includes(t); }
  getComponent(id) {
    const self = this;
    if (id === "minecraft:durability" && this._info.max) {
      return {
        get damage() { return self._damage; },
        set damage(v) { if (v < 0 || v > self._info.max) throw new Error("damage out of range"); self._damage = v; },
        get maxDurability() { return self._info.max; },
      };
    }
    if (id === "minecraft:enchantable" && this._info.max) {
      return {
        getEnchantments: () => this._ench.map((e) => ({ type: { id: e.id }, level: e.level })),
        addEnchantment: ({ type, level }) => {
          if (this._ench.some((e) => e.id === type.id)) throw new Error("duplicate enchantment");
          this._ench.push({ id: type.id, level });
        },
      };
    }
    return undefined;
  }
  getRawLore() { return this._lore.map((l) => (typeof l === "string" ? { text: l } : l)); }
  getLore() { return this._lore.map((l) => (typeof l === "string" ? l : JSON.stringify(l))); }
  setLore(lines) {
    if (lines && lines.length > 20) throw new Error("ArgumentOutOfBounds: too many lore lines");
    for (const l of lines ?? []) if (typeof l === "string" && l.length > 50) throw new Error("lore line too long");
    this._lore = lines ? [...lines] : [];
  }
  getDynamicProperty(k) { return this._props.get(k); }
  setDynamicProperty(k, v) {
    if (this.isStackable) throw new Error("dynamic properties need a non-stackable item");
    if (v === undefined) this._props.delete(k); else this._props.set(k, v);
  }
  getDynamicPropertyIds() { return [...this._props.keys()]; }
  clone() {
    const c = new ItemStack(this.typeId, this.amount);
    c.nameTag = this.nameTag; c.keepOnDeath = this.keepOnDeath; c._lore = structuredClone(this._lore);
    c._props = new Map(this._props); c._damage = this._damage; c._ench = structuredClone(this._ench);
    return c;
  }
}

export class Container {
  constructor(size = 36) { this.size = size; this.slots = new Array(size).fill(undefined); }
  getItem(i) { return this.slots[i]?.clone(); }
  setItem(i, s) { this.slots[i] = s ? s.clone() : undefined; }
  addItem(s) {
    const i = this.slots.findIndex((x) => !x);
    if (i < 0) return s;
    this.slots[i] = s.clone();
    return undefined;
  }
}

export class Entity {
  constructor(typeId, opts = {}) {
    this.typeId = typeId; this.id = opts.id ?? String(Math.random()); this.isValid = true;
    this.components = opts.components ?? {};
  }
  getComponent(id) { return this.components[id]; }
}

export class Player extends Entity {
  constructor(name) {
    super("minecraft:player", { id: name });
    this.name = name;
    this.container = new Container();
    this.selectedSlotIndex = 0;
    this.isSneaking = false;
    this.messages = [];
    this.props = new Map();
    this.mode = GameMode.Survival;
    this.lookBlock = undefined; // { block }
    this.lookEntities = []; // [{ entity, distance }]
    this.dimension = {
      id: "minecraft:overworld",
      items: [],
      getEntities: () => this.dimension.items,
      spawnItem: (s) => { this.dimension.items.push(itemEntity(s)); },
    };
    this.location = { x: 0, y: 64, z: 0 };
    this.components = {
      "minecraft:inventory": { container: this.container },
      "minecraft:health": { currentValue: 20 },
    };
  }
  getHeadLocation() { return { x: 0, y: 65.6, z: 0 }; }
  getGameMode() { return this.mode; }
  getEntitiesFromViewDirection() { return this.lookEntities; }
  getBlockFromViewDirection() { return this.lookBlock; }
  getDynamicProperty(k) { return this.props.get(k); }
  setDynamicProperty(k, v) { this.props.set(k, v); }
  sendMessage(m) { this.messages.push(typeof m === "string" ? m : JSON.stringify(m)); }
}

export function itemEntity(stack) {
  return new Entity("minecraft:item", { components: { "minecraft:item": { itemStack: stack.clone() } } });
}

export function block(typeId, tags = [], pos = [1, 64, 1]) {
  return {
    typeId, x: pos[0], y: pos[1], z: pos[2], dimension: { id: "minecraft:overworld" },
    hasTag: (t) => tags.includes(t),
  };
}

// ---- event plumbing
function signal() {
  const handlers = [];
  return { subscribe: (h) => { handlers.push(h); return h; }, fire: (e) => handlers.forEach((h) => h(e)), handlers };
}

export const players = [];
export const world = {
  afterEvents: {
    playerLeave: signal(), entityHitBlock: signal(), itemUse: signal(),
  },
  beforeEvents: { playerInteractWithBlock: signal(), playerInteractWithEntity: signal() },
  getAllPlayers: () => players,
};

const queue = [];
export const intervals = [];
export const system = {
  runInterval: (fn) => { intervals.push(fn); return intervals.length; },
  run: (fn) => { queue.push(fn); return queue.length; },
  runTimeout: (fn) => { queue.push(fn); return queue.length; },
  beforeEvents: { startup: signal() },
};

/** Runs one game tick: queued system.run callbacks, then interval callbacks. */
export function step(n = 1) {
  for (let i = 0; i < n; i++) {
    while (queue.length) queue.shift()();
    intervals.forEach((fn) => fn());
  }
}
export function flush() { while (queue.length) queue.shift()(); }
