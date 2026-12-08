// Plays through Zac's Multitool scenarios against a mock of the game: node bedrock/tests/test.mjs
// The mock (mock-server.js, mock-ui.js) imitates just enough of Bedrock's Script API to run main.js.
import assert from "node:assert/strict";
import { readFileSync, writeFileSync, rmSync } from "node:fs";
import { ItemStack, Player, Entity, players, block, world, step, flush, itemEntity } from "./mock-server.js";
import { answers, shown } from "./mock-ui.js";

// Load ../main.js with its imports pointed at the mock.
const here = new URL(".", import.meta.url);
const script = readFileSync(new URL("../main.js", here), "utf8")
  .replace('"@minecraft/server-ui"', '"./mock-ui.js"')
  .replace('"@minecraft/server"', '"./mock-server.js"');
const loaded = new URL("./main.under-test.js", here);
writeFileSync(loaded, script);
try {
  await import(loaded.href);
} finally {
  rmSync(loaded);
}

const P = "zacs_multitool:contents";
const STONE = block("minecraft:stone", ["minecraft:is_pickaxe_item_destructible", "stone"], [3, 64, 0]);
const DIRT = block("minecraft:dirt", ["minecraft:is_shovel_item_destructible", "dirt"], [2, 63, 0]);
const LEAVES = block("minecraft:oak_leaves", ["minecraft:is_hoe_item_destructible", "minecraft:is_shears_item_destructible"], [4, 66, 0]);
const LOG = block("minecraft:oak_log", ["minecraft:is_axe_item_destructible", "log"], [5, 64, 0]);
const GLASS = block("minecraft:glass", [], [6, 64, 0]);
const WEB = block("minecraft:web", ["minecraft:is_sword_item_destructible", "minecraft:is_shears_item_destructible"], [7, 64, 0]);

let passed = 0;
async function test(name, fn) {
  await fn();
  passed++;
  console.log(`ok - ${name}`);
}
const held = (p) => p.container.getItem(p.selectedSlotIndex);
const contents = (s) => JSON.parse(s.getDynamicProperty(P));
const settle = async () => { for (let i = 0; i < 5; i++) { flush(); await new Promise((r) => setTimeout(r, 0)); } };

function tool(id, { damage = 0, ench = [], name, lore, props } = {}) {
  const s = new ItemStack(id);
  if (damage) s.getComponent("minecraft:durability").damage = damage;
  for (const [eid, level] of ench) s.getComponent("minecraft:enchantable").addEnchantment({ type: { id: eid }, level });
  if (name) s.nameTag = name;
  if (lore) s.setLore(lore);
  for (const [k, v] of Object.entries(props ?? {})) s.setDynamicProperty(k, v);
  return s;
}

/** Opens the menu and presses the button whose text contains `label`. */
async function pressMenu(player, label) {
  answers.push((form) => {
    const i = form.buttons.findIndex((b) => JSON.stringify(b).includes(label));
    assert.ok(i >= 0, `button "${label}" missing: ${JSON.stringify(form.buttons)}`);
    return { canceled: false, selection: i };
  });
  answers.push(undefined); // the menu reopens afterwards: close it
  world.afterEvents.itemUse.fire({ source: player, itemStack: held(player) });
  await settle();
}

const p = new Player("Zac");
players.push(p);
p.container.setItem(0, new ItemStack("zacs_multitool:multitool"));
p.container.setItem(5, tool("minecraft:diamond_pickaxe", { damage: 100, ench: [["efficiency", 5], ["fortune", 3]], name: "Digger",
  lore: ["Found in a mineshaft"], props: { "other_addon:kills": 7 } }));
p.container.setItem(6, tool("minecraft:iron_shovel"));
p.container.setItem(7, tool("minecraft:shears"));
p.container.setItem(8, tool("minecraft:netherite_sword", { ench: [["sharpness", 5]] }));
p.container.setItem(9, tool("minecraft:iron_hoe"));
p.container.setItem(10, new ItemStack("minecraft:mace"));
p.container.setItem(11, new ItemStack("minecraft:dirt", 12));

await test("menu lists only loadable tools (no mace, no dirt)", async () => {
  answers.push(undefined);
  world.afterEvents.itemUse.fire({ source: p, itemStack: held(p) });
  await settle();
  const form = shown.at(-1);
  const loads = form.buttons.filter((b) => JSON.stringify(b).includes("Load: "));
  assert.equal(loads.length, 5);
  assert.ok(!JSON.stringify(form.buttons).includes("mace"));
});

await test("loading tools empties their slots and fills the Multitool", async () => {
  for (const key of ["Digger", "iron_shovel", "shears", "netherite_sword", "iron_hoe"]) await pressMenu(p, key);
  const c = contents(held(p));
  assert.deepEqual(c.map((r) => r.t), ["pickaxe", "shovel", "shears", "sword", "hoe"]);
  for (const s of [5, 6, 7, 8, 9]) assert.equal(p.container.getItem(s), undefined, `slot ${s} should be empty`);
});

await test("aiming at stone turns it into the real pickaxe with everything kept", async () => {
  p.lookBlock = { block: STONE };
  step();
  const h = held(p);
  assert.equal(h.typeId, "minecraft:diamond_pickaxe");
  assert.equal(h.nameTag, "Digger");
  assert.equal(h.getComponent("minecraft:durability").damage, 100);
  assert.deepEqual(h.getComponent("minecraft:enchantable").getEnchantments().map((e) => [e.type.id, e.level]),
    [["efficiency", 5], ["fortune", 3]]);
  assert.equal(h.getDynamicProperty("other_addon:kills"), 7);
  assert.equal(JSON.stringify(h.getRawLore()[0]), JSON.stringify({ text: "Found in a mineshaft" }));
  assert.equal(contents(h).length, 4);
});

await test("dirt -> shovel, leaves -> shears, cobweb -> shears, log with no axe -> keeps current", async () => {
  p.lookBlock = { block: DIRT }; step(); assert.equal(held(p).typeId, "minecraft:iron_shovel");
  p.lookBlock = { block: LEAVES }; step(); assert.equal(held(p).typeId, "minecraft:shears");
  p.lookBlock = { block: STONE }; step(); p.lookBlock = { block: WEB }; step(); assert.equal(held(p).typeId, "minecraft:shears");
  p.lookBlock = { block: LOG }; step(); assert.equal(held(p).typeId, "minecraft:shears");
  p.lookBlock = { block: GLASS }; step(); assert.equal(held(p).typeId, "minecraft:shears");
});

await test("mining wear on the tool in hand is kept when it switches away and back", async () => {
  p.lookBlock = { block: STONE }; step();
  const slot = p.container.slots[0];
  slot.getComponent("minecraft:durability").damage = 250; // mined a lot
  p.lookBlock = { block: DIRT }; step();
  p.lookBlock = { block: STONE }; step();
  assert.equal(held(p).getComponent("minecraft:durability").damage, 250);
});

await test("aiming at a mob brings out the sword; a closer block wins", async () => {
  const cow = new Entity("minecraft:cow", { components: { "minecraft:health": { currentValue: 10 } } });
  p.lookEntities = [{ entity: cow, distance: 2 }];
  p.lookBlock = { block: STONE }; // centre is ~3.3 away
  step();
  assert.equal(held(p).typeId, "minecraft:netherite_sword");
  p.lookEntities = [{ entity: cow, distance: 3.4 }];
  p.lookBlock = { block: block("minecraft:stone", ["minecraft:is_pickaxe_item_destructible"], [1, 65, 0]) };
  step();
  assert.equal(held(p).typeId, "minecraft:diamond_pickaxe");
  p.lookEntities = [];
});

await test("weapon setting off: mobs are ignored", async () => {
  p.setDynamicProperty("zacs_multitool:weapon_for_mobs", false);
  const cow = new Entity("minecraft:cow", { components: { "minecraft:health": { currentValue: 10 } } });
  p.lookEntities = [{ entity: cow, distance: 1 }];
  p.lookBlock = undefined;
  step();
  assert.equal(held(p).typeId, "minecraft:diamond_pickaxe");
  p.lookEntities = [];
  p.setDynamicProperty("zacs_multitool:weapon_for_mobs", true);
});

await test("switching hotbar slots folds the tool form back up", async () => {
  p.selectedSlotIndex = 1;
  step();
  const folded = p.container.getItem(0);
  assert.equal(folded.typeId, "zacs_multitool:multitool");
  assert.equal(contents(folded).length, 5);
  assert.equal(contents(folded).find((r) => r.t === "pickaxe").damage, 250);
  p.selectedSlotIndex = 0;
});

await test("tool form moved deep into the inventory folds on the full scan", async () => {
  p.lookBlock = { block: STONE }; step();
  p.container.setItem(20, p.container.getItem(0));
  p.container.setItem(0, undefined);
  step(10);
  assert.equal(p.container.getItem(20).typeId, "zacs_multitool:multitool");
  p.container.setItem(0, p.container.getItem(20));
  p.container.setItem(20, undefined);
});

await test("right-clicking dirt: first click switches to the hoe, aim stays on hold", async () => {
  p.lookBlock = { block: DIRT }; step();
  assert.equal(held(p).typeId, "minecraft:iron_shovel");
  const event = { isFirstEvent: true, player: p, block: DIRT, itemStack: held(p), cancel: false };
  world.beforeEvents.playerInteractWithBlock.fire(event);
  assert.equal(event.cancel, true);
  step(3);
  assert.equal(held(p).typeId, "minecraft:iron_hoe", "hold should keep the hoe while aiming at the same dirt");
  const again = { isFirstEvent: true, player: p, block: DIRT, itemStack: held(p), cancel: false };
  world.beforeEvents.playerInteractWithBlock.fire(again);
  assert.equal(again.cancel, false, "second click should till normally");
  p.lookBlock = { block: STONE }; step();
  assert.equal(held(p).typeId, "minecraft:diamond_pickaxe", "aiming elsewhere ends the hold");
});

await test("sneak + right-click dirt picks the shovel", async () => {
  p.isSneaking = true;
  p.lookBlock = { block: DIRT };
  const event = { isFirstEvent: true, player: p, block: DIRT, itemStack: held(p), cancel: false };
  world.beforeEvents.playerInteractWithBlock.fire(event);
  step();
  assert.equal(held(p).typeId, "minecraft:iron_shovel");
  p.isSneaking = false;
  p.lookBlock = { block: STONE }; step();
});

await test("right-clicking a sheep switches to shears and holds", async () => {
  const sheep = new Entity("minecraft:sheep", { id: "sheep1", components: { "minecraft:health": { currentValue: 8 } } });
  p.lookEntities = [{ entity: sheep, distance: 2 }];
  p.lookBlock = undefined;
  step();
  assert.equal(held(p).typeId, "minecraft:netherite_sword");
  const event = { player: p, target: sheep, itemStack: held(p), cancel: false };
  world.beforeEvents.playerInteractWithEntity.fire(event);
  assert.equal(event.cancel, true);
  step(3);
  assert.equal(held(p).typeId, "minecraft:shears");
  p.lookEntities = [];
  p.lookBlock = { block: STONE }; step();
});

await test("weapon setting off: right-click sheep -> shears stays out despite a block behind", async () => {
  p.setDynamicProperty("zacs_multitool:weapon_for_mobs", false);
  const sheep = new Entity("minecraft:sheep", { id: "sheep2", components: { "minecraft:health": { currentValue: 8 } } });
  p.lookEntities = [{ entity: sheep, distance: 2 }];
  p.lookBlock = { block: block("minecraft:stone", ["minecraft:is_pickaxe_item_destructible"], [6, 64, 0]) };
  step();
  assert.equal(held(p).typeId, "minecraft:diamond_pickaxe");
  world.beforeEvents.playerInteractWithEntity.fire({ player: p, target: sheep, itemStack: held(p), cancel: false });
  step(3);
  assert.equal(held(p).typeId, "minecraft:shears");
  p.lookEntities = [];
  p.lookBlock = { block: STONE }; step();
  p.setDynamicProperty("zacs_multitool:weapon_for_mobs", true);
});

await test("protection: a pickaxe at 1 durability left is put away and skipped", async () => {
  p.container.slots[0].getComponent("minecraft:durability").damage = 1560;
  step();
  assert.equal(held(p).typeId, "zacs_multitool:multitool");
  assert.ok(p.messages.at(-1).includes("nearly broken"));
  step(3);
  assert.equal(held(p).typeId, "zacs_multitool:multitool", "the worn pickaxe must not come back");
  assert.equal(contents(held(p)).length, 5, "the worn pickaxe is still stored");
});

await test("protection off: a tool that breaks leaves the others behind", async () => {
  p.setDynamicProperty("zacs_multitool:protect_tools", false);
  p.lookBlock = { block: STONE }; step();
  assert.equal(held(p).typeId, "minecraft:diamond_pickaxe");
  p.container.setItem(0, undefined); // the game breaks it
  step();
  const h = held(p);
  assert.equal(h.typeId, "zacs_multitool:multitool");
  assert.deepEqual(contents(h).map((r) => r.t).sort(), ["hoe", "shears", "shovel", "sword"]);
  assert.ok(p.messages.at(-1).includes("broke"));
});

await test("dropping a nearly broken tool on purpose doesn't duplicate the others", async () => {
  p.container.setItem(4, tool("minecraft:wooden_pickaxe", { damage: 58 }));
  await pressMenu(p, "wooden_pickaxe");
  p.lookBlock = { block: STONE }; step();
  assert.equal(held(p).typeId, "minecraft:wooden_pickaxe");
  p.dimension.items.push(itemEntity(held(p)));
  p.container.setItem(0, undefined);
  step();
  assert.equal(held(p), undefined, "nothing should appear in the hand");
  // pick it back up into another slot: it folds there with every tool
  p.container.setItem(3, p.dimension.items.pop().getComponent("minecraft:item").itemStack);
  step(10);
  assert.equal(p.container.getItem(3).typeId, "zacs_multitool:multitool");
  assert.equal(contents(p.container.getItem(3)).length, 5);
  p.container.setItem(0, p.container.getItem(3));
  p.container.setItem(3, undefined);
  p.setDynamicProperty("zacs_multitool:protect_tools", true);
});

await test("loading a second pickaxe swaps with the stored one", async () => {
  p.lookBlock = undefined;
  p.selectedSlotIndex = 1; step(); p.selectedSlotIndex = 0; step();
  p.container.setItem(12, tool("minecraft:iron_pickaxe"));
  await pressMenu(p, "iron_pickaxe");
  assert.equal(p.container.getItem(12).typeId, "minecraft:wooden_pickaxe");
  assert.ok(contents(held(p)).some((r) => r.id === "minecraft:iron_pickaxe"));
});

await test("taking a tool out gives the real item back, once (none left on the ground)", async () => {
  const onGround = () => p.dimension.items.filter((e) => e.isValid !== false && e.getComponent("minecraft:item")?.itemStack?.typeId === "minecraft:netherite_sword").length;
  const groundBefore = onGround();
  await pressMenu(p, "netherite_sword");
  assert.equal(p.container.slots.filter((s) => s?.typeId === "minecraft:netherite_sword").length, 1, "one in the inventory");
  assert.equal(onGround(), groundBefore, "and no copy dropped at your feet");
  const sword = p.container.slots.find((s) => s?.typeId === "minecraft:netherite_sword");
  assert.ok(sword);
  assert.deepEqual(sword.getComponent("minecraft:enchantable").getEnchantments().map((e) => e.type.id), ["sharpness"]);
  assert.equal(sword.getDynamicProperty(P), undefined, "a taken-out tool is a plain tool");
});

await test("a renamed folded Multitool keeps its name through tool form", async () => {
  p.container.slots[0].nameTag = "Swiss Army";
  p.lookBlock = { block: STONE }; step();
  p.selectedSlotIndex = 1; step(); p.selectedSlotIndex = 0;
  assert.equal(p.container.getItem(0).nameTag, "Swiss Army");
});

await test("lore stays within 20 lines even with a long own lore", async () => {
  p.lookBlock = undefined; step();
  const long = Array.from({ length: 20 }, (_, i) => `line ${i}`);
  p.container.setItem(13, tool("minecraft:golden_axe", { lore: long }));
  await pressMenu(p, "golden_axe");
  p.lookBlock = { block: LOG }; step();
  const h = held(p);
  assert.equal(h.typeId, "minecraft:golden_axe");
  assert.ok(h.getRawLore().length <= 20);
  p.selectedSlotIndex = 1; step(); p.selectedSlotIndex = 0; step();
  await pressMenu(p, "golden_axe");
  const axe = p.container.slots.find((s) => s?.typeId === "minecraft:golden_axe");
  assert.equal(axe.getRawLore().length, 20, "its own 20 lore lines come back intact");
});

console.log(`\n${passed} scenarios passed`);
