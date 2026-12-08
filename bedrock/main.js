// Zac's Multitool for Bedrock, by ZacMods.
//
// One item that holds a pickaxe, axe, shovel, hoe, shears and sword, and turns into the right one.
// It has two forms, like the Java version:
//   * Folded: the Multitool item. Every stored tool is a record in its "contents" property.
//   * Tool form: the real tool in hand (say, a diamond pickaxe) carrying the other tools in its
//     "contents" property. The game handles mining, enchantments and durability for it.
// Only the selected hotbar slot may hold the tool form. Anywhere else it folds back up.
//
// Bedrock scripts only run on the server, so instead of switching at the moment you click, the
// Multitool switches to the right tool for whatever you aim at. It is already the right tool when
// your first swing lands. Right-click actions (tilling, stripping, shearing) cancel the first click,
// switch, and work from the next click.

import {
  world,
  system,
  ItemStack,
  Player,
  GameMode,
  EnchantmentTypes,
  CommandPermissionLevel,
  CustomCommandStatus,
} from "@minecraft/server";
import { ActionFormData, ModalFormData, FormCancelationReason } from "@minecraft/server-ui";

const NS = "zacs_multitool";
const MULTITOOL = `${NS}:multitool`;

// Item properties
const P_CONTENTS = `${NS}:contents`; // JSON list of tool records
const P_ACTIVE = `${NS}:active`; // tool form: position of the tool in hand among all tools
const P_LORE = `${NS}:lore`; // tool form: the tool's own lore (ours is shown below it)
const P_NAME = `${NS}:name`; // tool form: the folded Multitool's custom name, if it has one

// Player settings (each player chooses their own in the menu)
const P_PROTECT = `${NS}:protect_tools`;
const P_WEAPON = `${NS}:weapon_for_mobs`;

const TYPES = [
  { key: "pickaxe", label: "Pickaxe", itemTag: "minecraft:is_pickaxe" },
  { key: "axe", label: "Axe", itemTag: "minecraft:is_axe" },
  { key: "shovel", label: "Shovel", itemTag: "minecraft:is_shovel" },
  { key: "hoe", label: "Hoe", itemTag: "minecraft:is_hoe" },
  { key: "shears", label: "Shears", itemTag: "minecraft:is_shears" },
  { key: "sword", label: "Sword", itemTag: "minecraft:is_sword" },
];
const LABEL = Object.fromEntries(TYPES.map((t) => [t.key, t.label]));
// Bedrock tags the mace as a sword. The Java version doesn't count it, so neither does this one.
const NOT_TOOLS = new Set(["minecraft:mace"]);

// Reach used to decide what you're aiming at, in blocks.
const BLOCK_REACH = { survival: 6, creative: 10 };
const MOB_REACH = { survival: 3.5, creative: 5 };

// ------------------------------------------------------------------ block and mob lists

// Shears win on these even when another tool could also mine them (same list as the Java version).
const PREFER_SHEARS = new Set([
  "minecraft:web", "minecraft:short_grass", "minecraft:tall_grass", "minecraft:fern", "minecraft:large_fern",
  "minecraft:deadbush", "minecraft:bush", "minecraft:short_dry_grass", "minecraft:tall_dry_grass",
  "minecraft:seagrass", "minecraft:vine", "minecraft:glow_lichen", "minecraft:hanging_roots",
  "minecraft:nether_sprouts", "minecraft:twisting_vines", "minecraft:weeping_vines",
  "minecraft:pale_hanging_moss", "minecraft:trip_wire",
]);

// Order for mining when no shears rule applies. Blocks carry the matching
// "minecraft:is_<tool>_item_destructible" tag for every tool that is right for them.
const MINING_ORDER = ["pickaxe", "axe", "shovel", "hoe", "sword"];

// Right-click: till with a hoe (sneak for a path with the shovel instead)
const USE_HOE = new Set([
  "minecraft:grass_block", "minecraft:dirt", "minecraft:coarse_dirt", "minecraft:dirt_with_roots", "minecraft:grass_path",
]);
// Right-click: shovel (path, put out campfires)
const USE_SHOVEL = new Set(["minecraft:podzol", "minecraft:mycelium", "minecraft:campfire", "minecraft:soul_campfire"]);
// Right-click: shears (carve pumpkins, collect honeycomb)
const USE_SHEARS = new Set(["minecraft:pumpkin", "minecraft:beehive", "minecraft:bee_nest"]);
// Right-click: axe (strip logs and wood, scrape or unwax copper)
const STRIPPABLE = /^minecraft:(?!stripped_)[a-z_]+_(log|wood)$|^minecraft:(crimson|warped)_(stem|hyphae)$|^minecraft:bamboo_block$/;
const SCRAPABLE_COPPER = /^minecraft:.*(exposed|weathered|oxidized|waxed).*copper|^minecraft:.*copper.*(exposed|weathered|oxidized|waxed)/;

// Mobs you can shear
const SHEARABLE = new Set(["minecraft:sheep", "minecraft:mooshroom", "minecraft:snow_golem", "minecraft:bogged"]);

// ------------------------------------------------------------------ tool records

/** The tool type of a loose stack ("pickaxe", ...), or undefined if it can't go in a Multitool. */
function typeOf(stack) {
  if (!stack || stack.amount !== 1 || stack.typeId === MULTITOOL || NOT_TOOLS.has(stack.typeId)) return undefined;
  for (const t of TYPES) {
    if (stack.hasTag(t.itemTag)) return t.key;
  }
  return undefined;
}

function parseJson(text, fallback) {
  if (typeof text !== "string") return fallback;
  try {
    return JSON.parse(text);
  } catch {
    return fallback;
  }
}

/**
 * Saves everything that matters about a tool: type, name, durability, enchantments, lore and other
 * add-ons' properties. `lore` overrides the stack's lore (the tool form shows our lines below its own).
 */
function toRecord(stack, type, lore) {
  const rec = { t: type, id: stack.typeId, lk: stack.localizationKey };
  if (stack.nameTag) rec.name = stack.nameTag;
  const durability = stack.getComponent("minecraft:durability");
  if (durability) {
    rec.max = durability.maxDurability;
    if (durability.damage > 0) rec.damage = durability.damage;
  }
  const enchantments = stack.getComponent("minecraft:enchantable")?.getEnchantments() ?? [];
  if (enchantments.length) rec.ench = enchantments.map((e) => [e.type.id, e.level]);
  const ownLore = lore ?? stack.getRawLore();
  if (ownLore.length) rec.lore = ownLore;
  if (stack.keepOnDeath) rec.keep = true;
  const props = {};
  for (const id of stack.getDynamicPropertyIds()) {
    if (!id.startsWith(`${NS}:`)) props[id] = stack.getDynamicProperty(id);
  }
  if (Object.keys(props).length) rec.props = props;
  return rec;
}

/** Turns a record back into the real tool, or undefined if that item no longer exists. */
function fromRecord(rec) {
  let stack;
  try {
    stack = new ItemStack(rec.id, 1);
  } catch {
    return undefined; // e.g. a tool from an add-on that was removed
  }
  if (rec.name) stack.nameTag = rec.name;
  const durability = stack.getComponent("minecraft:durability");
  if (durability && rec.damage) durability.damage = Math.min(rec.damage, durability.maxDurability);
  const enchantable = stack.getComponent("minecraft:enchantable");
  if (enchantable && rec.ench) {
    for (const [id, level] of rec.ench) {
      const type = EnchantmentTypes.get(id);
      if (!type) continue;
      try {
        enchantable.addEnchantment({ type, level });
      } catch {
        // An enchantment this item can't hold any more. Skip it rather than lose the tool.
      }
    }
  }
  if (rec.lore) setLoreSafe(stack, rec.lore);
  if (rec.keep) stack.keepOnDeath = true;
  for (const [key, value] of Object.entries(rec.props ?? {})) {
    try {
      stack.setDynamicProperty(key, value);
    } catch {
      // ignore a property the game refuses
    }
  }
  return stack;
}

function durabilityLeft(rec) {
  return rec.max ? rec.max - (rec.damage ?? 0) : Infinity;
}

/** True when one more use would break the tool. */
function isWornOut(rec) {
  return durabilityLeft(rec) <= 1;
}

function nameOf(rec) {
  return rec.name ? { text: rec.name } : { translate: rec.lk ?? rec.id };
}

function prettyName(rec) {
  if (rec.name) return rec.name;
  const short = rec.id.split(":")[1] ?? rec.id;
  return short.split("_").map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(" ");
}

// ------------------------------------------------------------------ the two forms

function isToolForm(stack) {
  return !!stack && stack.typeId !== MULTITOOL && !stack.isStackable
    && typeof stack.getDynamicProperty(P_CONTENTS) === "string";
}

/**
 * Reads a Multitool in either form: every tool (the one in hand included) and which one is in hand
 * (-1 when folded). Returns undefined for anything that isn't a Multitool. Only reads, so it's safe
 * in "before" events.
 */
function readMultitool(stack) {
  if (!stack) return undefined;
  if (stack.typeId === MULTITOOL) {
    return { tools: parseJson(stack.getDynamicProperty(P_CONTENTS), []), active: -1, name: stack.nameTag };
  }
  if (!isToolForm(stack)) return undefined;
  const others = parseJson(stack.getDynamicProperty(P_CONTENTS), []);
  const lore = parseJson(stack.getDynamicProperty(P_LORE), []);
  const inHand = toRecord(stack, typeOf(stack) ?? "?", lore);
  const stored = stack.getDynamicProperty(P_ACTIVE);
  const active = Math.max(0, Math.min(typeof stored === "number" ? stored : 0, others.length));
  others.splice(active, 0, inHand);
  const name = stack.getDynamicProperty(P_NAME);
  return { tools: others, active, name: typeof name === "string" ? name : undefined };
}

/** Builds the stack for a tool list with tool `active` in hand, or the folded Multitool for -1. */
function buildStack(mt, active) {
  const { tools } = mt;
  if (active >= 0 && active < tools.length) {
    const rec = tools[active];
    const stack = fromRecord(rec);
    if (stack) {
      stack.setDynamicProperty(P_CONTENTS, JSON.stringify(tools.filter((_, i) => i !== active)));
      stack.setDynamicProperty(P_ACTIVE, active);
      stack.setDynamicProperty(P_LORE, JSON.stringify(rec.lore ?? []));
      if (mt.name) stack.setDynamicProperty(P_NAME, mt.name);
      const own = (rec.lore ?? []).slice(0, 20 - (tools.length + 1));
      setLoreSafe(stack, [...own, ...contentsLore(tools, active)], tools, active);
      return stack;
    }
  }
  const folded = new ItemStack(MULTITOOL, 1);
  folded.setDynamicProperty(P_CONTENTS, JSON.stringify(tools));
  if (mt.name) folded.nameTag = mt.name;
  setLoreSafe(folded, contentsLore(tools, -1), tools, -1);
  return folded;
}

function toolLine(rec, inHand) {
  const marker = inHand ? "§e> " : "§7- ";
  let tail = "";
  if (rec.max) tail = isWornOut(rec) ? " §c(worn out)" : ` §8${durabilityLeft(rec)}/${rec.max}`;
  return { rawtext: [{ text: marker }, nameOf(rec), { text: `§r${tail}` }] };
}

function contentsLore(tools, active) {
  const header = active >= 0 ? "§6Multitool" : tools.length ? "§7Contains:" : "§7Empty. Use it to load tools.";
  return [{ text: header }, ...tools.map((rec, i) => toolLine(rec, i === active))];
}

/** setLore with a plain-text fallback in case a line is refused (each line has a length limit). */
function setLoreSafe(stack, lines, tools, active) {
  try {
    stack.setLore(lines);
    return;
  } catch {
    // fall through
  }
  if (!tools) return;
  try {
    stack.setLore([
      active >= 0 ? "§6Multitool" : "§7Contains:",
      ...tools.map((rec, i) => `${i === active ? "§e> " : "§7- "}${prettyName(rec)}`.slice(0, 48)),
    ]);
  } catch {
    // lore is only decoration
  }
}

// ------------------------------------------------------------------ choosing a tool

function setting(player, id) {
  const v = player.getDynamicProperty(id);
  return v === undefined ? true : v === true;
}

/** Index of the first stored tool of the listed types (in order), skipping worn-out tools if protected. */
function firstAvailable(mt, types, protect) {
  for (const type of types) {
    const index = mt.tools.findIndex((rec) => rec.t === type && !(protect && isWornOut(rec)));
    if (index >= 0) return index;
  }
  return -1;
}

function bestForBlock(mt, block, protect) {
  const id = block.typeId;
  const order = [];
  if (PREFER_SHEARS.has(id) || id.endsWith("_leaves") || id.endsWith("_wool")
      || block.hasTag("minecraft:is_shears_item_destructible")) {
    order.push("shears");
  }
  for (const type of MINING_ORDER) {
    if (block.hasTag(`minecraft:is_${type}_item_destructible`)) order.push(type);
  }
  return firstAvailable(mt, order, protect);
}

function bestForUse(mt, block, sneaking, protect) {
  const id = block.typeId;
  if (USE_HOE.has(id)) return firstAvailable(mt, sneaking ? ["shovel", "hoe"] : ["hoe", "shovel"], protect);
  if (USE_SHOVEL.has(id)) return firstAvailable(mt, ["shovel"], protect);
  if (USE_SHEARS.has(id)) return firstAvailable(mt, ["shears"], protect);
  if (STRIPPABLE.test(id) || SCRAPABLE_COPPER.test(id)) return firstAvailable(mt, ["axe"], protect);
  return -1;
}

function isMobTarget(player, entity) {
  if (!entity?.isValid || entity.id === player.id) return false;
  if (!entity.getComponent("minecraft:health")) return false;
  const mount = player.getComponent("minecraft:riding")?.entityRidingOn;
  return !mount || mount.id !== entity.id;
}

// ------------------------------------------------------------------ inventory helpers

function inventory(player) {
  return player.getComponent("minecraft:inventory")?.container;
}

function giveOrDrop(player, stack) {
  // addItem returns what didn't fit, or undefined when everything did (so no "?? stack": that dropped a copy).
  const container = inventory(player);
  const leftover = container ? container.addItem(stack) : stack;
  if (leftover) player.dimension.spawnItem(leftover, player.location);
}

/** Puts tool `index` in hand (or folds for -1). Does nothing if that's already the case. */
function switchTo(player, slot, index) {
  const container = inventory(player);
  if (!container) return;
  const mt = readMultitool(container.getItem(slot));
  if (!mt || index === mt.active || index >= mt.tools.length) return;
  container.setItem(slot, buildStack(mt, index));
}

// ------------------------------------------------------------------ per-player state

/**
 * hold: after a right-click switch, what the player was aiming at. Aim-based switching leaves the
 *       Multitool alone until they aim at something else, so the switch isn't undone right away.
 * last: what was in hand last tick, to notice a tool that just broke.
 */
const states = new Map();

function stateOf(player) {
  let st = states.get(player.id);
  if (!st) {
    st = { hold: undefined, last: undefined, warned: new Set() };
    states.set(player.id, st);
  }
  return st;
}

world.afterEvents.playerLeave.subscribe(({ playerId }) => states.delete(playerId));

function blockKey(block) {
  return `b:${block.dimension.id}:${block.x},${block.y},${block.z}`;
}

function distance(a, b) {
  return Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);
}

// ------------------------------------------------------------------ every tick

let tick = 0;

system.runInterval(() => {
  tick++;
  for (const player of world.getAllPlayers()) {
    try {
      updatePlayer(player, tick % 10 === 0);
    } catch (e) {
      console.warn(`[Multitool] ${e}`);
    }
  }
}, 1);

function updatePlayer(player, fullScan) {
  const container = inventory(player);
  if (!container) return;
  const slot = player.selectedSlotIndex;
  const st = stateOf(player);

  // 1. A tool form anywhere but the selected slot folds back up (hotbar every tick, the rest every 10).
  const end = fullScan ? container.size : 9;
  for (let i = 0; i < end; i++) {
    if (i === slot) continue;
    const stack = container.getItem(i);
    if (isToolForm(stack)) container.setItem(i, buildStack(readMultitool(stack), -1));
  }

  let held = container.getItem(slot);

  // 2. The tool in hand broke: keep the other tools.
  if (!held && st.last && st.last.slot === slot) restoreAfterBreak(player, container, slot, st.last);
  st.last = undefined;
  held = container.getItem(slot);

  let mt = readMultitool(held);
  if (!mt) {
    st.hold = undefined;
    return;
  }
  const protect = setting(player, P_PROTECT);

  // 3. Protection: a tool one use from breaking is put away.
  if (protect && mt.active >= 0 && isWornOut(mt.tools[mt.active])) {
    const rec = mt.tools[mt.active];
    container.setItem(slot, buildStack(mt, -1));
    player.sendMessage({
      rawtext: [{ text: "§e" }, nameOf(rec), { text: " is nearly broken, so the Multitool put it away. Repair it to use it again." }],
    });
    held = container.getItem(slot);
    mt = readMultitool(held);
  }

  // 4. Switch to the right tool for what the player is aiming at.
  if (mt && player.getGameMode() !== GameMode.Spectator) {
    const target = aimedTool(player, mt, protect, st);
    if (target >= 0 && target !== mt.active) {
      container.setItem(slot, buildStack(mt, target));
      held = container.getItem(slot);
      mt = readMultitool(held);
    }
  }

  // 5. Remember the tool in hand, in case it breaks before next tick.
  if (mt && mt.active >= 0) {
    const rec = mt.tools[mt.active];
    st.last = { slot, left: durabilityLeft(rec), contents: held.getDynamicProperty(P_CONTENTS), rec, mt };
  }
}

/** Which tool fits what the player aims at: -1 to leave the Multitool as it is. */
function aimedTool(player, mt, protect, st) {
  const creative = player.getGameMode() === GameMode.Creative;
  const head = player.getHeadLocation();

  // The mob is always noticed (so a right-click hold on it works); the weapon setting only decides
  // whether aiming at it brings out the sword.
  const hits = player.getEntitiesFromViewDirection({ maxDistance: creative ? MOB_REACH.creative : MOB_REACH.survival });
  const mobHit = hits.find((h) => isMobTarget(player, h.entity));
  const weapon = setting(player, P_WEAPON);
  const blockHit = player.getBlockFromViewDirection({
    maxDistance: creative ? BLOCK_REACH.creative : BLOCK_REACH.survival,
    includePassableBlocks: true,
    includeLiquidBlocks: false,
  });
  const blockDistance = blockHit
    ? distance(head, { x: blockHit.block.x + 0.5, y: blockHit.block.y + 0.5, z: blockHit.block.z + 0.5 })
    : Infinity;

  let key;
  let pick = () => -1;
  if (mobHit && mobHit.distance <= blockDistance) {
    key = `e:${mobHit.entity.id}`;
    if (weapon) pick = () => firstAvailable(mt, ["sword", "axe"], protect);
  } else if (blockHit) {
    key = blockKey(blockHit.block);
    pick = () => bestForBlock(mt, blockHit.block, protect);
  }

  if (st.hold !== undefined && st.hold !== key) st.hold = undefined;
  if (st.hold !== undefined) return -1;
  return pick();
}

/** The tool in hand vanished from its slot. If it broke (rather than being dropped), keep the rest. */
function restoreAfterBreak(player, container, slot, last) {
  if (last.left > 2) return; // it was nowhere near breaking: moved or dropped, not broken
  const health = player.getComponent("minecraft:health");
  if (health && health.currentValue <= 0) return; // died: everything dropped, the Multitool included

  // Dropped on purpose? A nearby item still carrying the same contents means it's on the ground.
  const nearby = player.dimension.getEntities({ type: "minecraft:item", location: player.location, maxDistance: 8 });
  for (const entity of nearby) {
    const stack = entity.getComponent("minecraft:item")?.itemStack;
    if (stack && !stack.isStackable && stack.getDynamicProperty(P_CONTENTS) === last.contents) return;
  }

  const others = last.mt.tools.filter((_, i) => i !== last.mt.active);
  container.setItem(slot, buildStack({ tools: others, name: last.mt.name }, -1));
  player.sendMessage({ rawtext: [{ text: "§e" }, nameOf(last.rec), { text: " broke. The Multitool kept your other tools." }] });
}

// ------------------------------------------------------------------ events

// Starting to mine a block: make sure the right tool is out, even if aiming was on hold.
world.afterEvents.entityHitBlock.subscribe(({ damagingEntity: player, hitBlock }) => {
  if (!(player instanceof Player)) return;
  const container = inventory(player);
  if (!container) return;
  const slot = player.selectedSlotIndex;
  const mt = readMultitool(container.getItem(slot));
  if (!mt) return;
  stateOf(player).hold = undefined;
  const index = bestForBlock(mt, hitBlock, setting(player, P_PROTECT));
  if (index >= 0 && index !== mt.active) container.setItem(slot, buildStack(mt, index));
});

// Right-click a block: hoe for tilling, axe for stripping, and so on. The first click switches.
world.beforeEvents.playerInteractWithBlock.subscribe((event) => {
  if (!event.isFirstEvent) return;
  const { player, block, itemStack } = event;
  const mt = readMultitool(itemStack);
  if (!mt) return;
  const index = bestForUse(mt, block, player.isSneaking, setting(player, P_PROTECT));
  if (index < 0 || index === mt.active) return;
  event.cancel = true;
  const slot = player.selectedSlotIndex;
  const key = blockKey(block);
  system.run(() => {
    switchTo(player, slot, index);
    stateOf(player).hold = key;
  });
});

// Right-click a sheep, mooshroom, snow golem or bogged: shears.
world.beforeEvents.playerInteractWithEntity.subscribe((event) => {
  const { player, target, itemStack } = event;
  if (!SHEARABLE.has(target.typeId)) return;
  if (target.getComponent("minecraft:is_sheared") || target.getComponent("minecraft:is_baby")) return;
  const mt = readMultitool(itemStack);
  if (!mt) return;
  const index = firstAvailable(mt, ["shears"], setting(player, P_PROTECT));
  if (index < 0 || index === mt.active) return;
  event.cancel = true;
  const slot = player.selectedSlotIndex;
  const key = `e:${target.id}`;
  system.run(() => {
    switchTo(player, slot, index);
    stateOf(player).hold = key;
  });
});

// Use the folded Multitool, or sneak and use it in tool form, to open the menu.
world.afterEvents.itemUse.subscribe(({ source: player, itemStack }) => {
  const mt = readMultitool(itemStack);
  if (!mt) return;
  if (mt.active >= 0 && !player.isSneaking) return;
  openMenu(player);
});

// /zacs_multitool:multitool opens the menu too (handy on touch screens). No cheats needed.
system.beforeEvents.startup.subscribe(({ customCommandRegistry }) => {
  customCommandRegistry.registerCommand(
    {
      name: `${NS}:multitool`,
      description: "Opens the menu of the Multitool in your hand.",
      permissionLevel: CommandPermissionLevel.Any,
      cheatsRequired: false,
    },
    (origin) => {
      const player = origin.sourceEntity;
      if (!(player instanceof Player)) {
        return { status: CustomCommandStatus.Failure, message: "Only players can use this." };
      }
      system.run(() => openMenu(player));
      return { status: CustomCommandStatus.Success };
    },
  );
});

// ------------------------------------------------------------------ menu

/** Shows a form, waiting while the player is busy (for example while the chat closes). */
async function show(player, form) {
  for (let attempt = 0; attempt < 20; attempt++) {
    const response = await form.show(player);
    if (response.cancelationReason !== FormCancelationReason.UserBusy) return response;
    await new Promise((resolve) => system.runTimeout(() => resolve(undefined), 5));
  }
  return undefined;
}

function toolButton(prefix, rec) {
  let tail = "";
  if (rec.max) tail = isWornOut(rec) ? " (worn out)" : ` (${durabilityLeft(rec)}/${rec.max})`;
  return { rawtext: [{ text: prefix }, nameOf(rec), { text: tail }] };
}

async function openMenu(player) {
  const container = inventory(player);
  if (!container) return;
  const slot = player.selectedSlotIndex;
  const held = container.getItem(slot);
  const mt = readMultitool(held);
  if (!mt) {
    player.sendMessage("§eHold your Multitool first.");
    return;
  }
  const snapshot = JSON.stringify(mt.tools);

  // Tools in the inventory that can be loaded
  const loadable = [];
  for (let i = 0; i < container.size; i++) {
    if (i === slot) continue;
    const stack = container.getItem(i);
    const type = typeOf(stack);
    if (!type || isToolForm(stack)) continue;
    loadable.push({ slot: i, rec: toRecord(stack, type) });
  }

  const form = new ActionFormData().title("Multitool");
  const body = [];
  body.push(mt.tools.length ? "Inside:" : "Empty. Load tools from your inventory below.");
  for (const rec of mt.tools) body.push(`- ${LABEL[rec.t] ?? "Tool"}`);
  body.push("", "It holds one of each: pickaxe, axe, shovel, hoe, shears and sword. Loading a type it already holds swaps them.");
  form.body(body.join("\n"));

  /** @type {{ kind: "load" | "take" | "settings", item?: any, index?: number }[]} */
  const actions = [];
  for (const item of loadable) {
    form.button(toolButton("Load: ", item.rec));
    actions.push({ kind: "load", item });
  }
  mt.tools.forEach((rec, index) => {
    form.button(toolButton("Take out: ", rec));
    actions.push({ kind: "take", index });
  });
  form.button("Settings");
  actions.push({ kind: "settings" });

  const response = await show(player, form);
  if (!response || response.canceled || response.selection === undefined) return;
  const action = actions[response.selection];

  if (action.kind === "settings") {
    await openSettings(player);
    return;
  }

  // Re-check: the Multitool and the tool must still be where they were when the menu opened.
  const nowMt = readMultitool(container.getItem(slot));
  if (!nowMt || JSON.stringify(nowMt.tools) !== snapshot || player.selectedSlotIndex !== slot) {
    player.sendMessage("§eThe Multitool changed while the menu was open. Try again.");
    return;
  }

  if (action.kind === "load") {
    const { item } = action;
    const stack = container.getItem(item.slot);
    if (!stack || typeOf(stack) !== item.rec.t || JSON.stringify(toRecord(stack, item.rec.t)) !== JSON.stringify(item.rec)) {
      player.sendMessage("§eThat tool moved. Try again.");
      return;
    }
    const tools = [...nowMt.tools];
    const same = tools.findIndex((rec) => rec.t === item.rec.t);
    let replaced;
    if (same >= 0) {
      replaced = fromRecord(tools[same]);
      if (!replaced) {
        player.sendMessage("§eThe tool already in that place can't be taken out, so nothing was swapped.");
        return;
      }
      tools[same] = item.rec;
    } else {
      tools.push(item.rec);
    }
    container.setItem(item.slot, replaced); // the swapped-out tool lands where the new one was
    container.setItem(slot, buildStack({ tools, name: nowMt.name }, -1));
  } else if (action.kind === "take") {
    const tools = [...nowMt.tools];
    const stack = fromRecord(tools[action.index]);
    if (!stack) {
      player.sendMessage("§eThis tool comes from an add-on that isn't active, so it stays inside for now.");
      return;
    }
    tools.splice(action.index, 1);
    container.setItem(slot, buildStack({ tools, name: nowMt.name }, -1));
    giveOrDrop(player, stack);
  }

  system.run(() => openMenu(player)); // back to the menu, to load or take out more
}

async function openSettings(player) {
  const form = new ModalFormData()
    .title("Multitool Settings")
    .toggle("Keep tools from breaking (puts a tool away at 1 durability left)", {
      defaultValue: setting(player, P_PROTECT),
    })
    .toggle("Switch to the sword (or axe) when aiming at a mob", { defaultValue: setting(player, P_WEAPON) })
    .submitButton("Save");
  const response = await show(player, form);
  if (!response || response.canceled || !response.formValues) return;
  player.setDynamicProperty(P_PROTECT, response.formValues[0] === true);
  player.setDynamicProperty(P_WEAPON, response.formValues[1] === true);
  player.sendMessage("§eMultitool settings saved.");
}
