# Warium Tactics: beginner's guide to the codebase

This is a **Forge mod for Minecraft 1.20.1**.  The code adds items, blocks,
projectiles, graphical interfaces, sounds, and compatibility changes for the
Warium and Valkyrien Skies mods.

This document is deliberately written for a reader who is new to Java and to
Minecraft modding.  Treat it as the map you use before opening individual
files.

## Start here

1. `src/main/java/com/grenadeMod/grenadeMod.java` is the mod's front door.
   Forge creates this class during startup.  Its constructor tells Forge which
   content, configuration, event listeners, and network messages this mod owns.
2. `ModItems.java`, `ModBlocks.java`, `ModEntities.java`, `ModSounds.java`,
   `ModMobEffects.java`, and `ModCreativeModeTabs.java` are catalogues.  They
   do not implement the behaviour; they give Minecraft an ID and a factory for
   each piece of content.
3. Follow a catalogue entry to its implementation.  For example,
   `ModItems.C4` leads to the C4 item/block classes in `compat/`; those classes
   contain the actual placement, arming, networking, and detonation logic.

## Just enough Java to read this project

* A **class** is a blueprint.  `C4Block` is the blueprint for every placed C4
  block in the world.
* A **method** is an action a class can perform.  A method named `tick` is
  normally called once every Minecraft game tick (20 times per second).
* A **field** is stored information.  `static final` means a shared constant
  that cannot be reassigned.
* `extends` means “is a specialised version of.”  `class C4Block extends Block`
  means it inherits ordinary Minecraft block behaviour and changes selected
  parts of it.
* `implements` means “promises to provide an interface.”  For example,
  `EntityBlock` tells Minecraft that a block has associated saved data.
* `@Override` marks a method supplied by Minecraft/Forge that this mod replaces
  with its own behaviour.  These are the most useful methods to read first.
* `RegistryObject<T>` is a delayed, type-safe reference to an object that Forge
  creates while loading.  Calling `.get()` retrieves it after registration.
* A lambda such as `() -> new Item(...)` is a small deferred recipe: Forge runs
  it later to construct the item.

## Vocabulary used by Minecraft and Forge

| Term | Meaning in this project |
| --- | --- |
| Client | The player's game: drawing screens, playing local sounds, and reading input. |
| Server | The authoritative game simulation.  It decides world changes and multiplayer rules. |
| Packet | A small message sent between client and server.  `C2S` means client-to-server; `S2C` means server-to-client. |
| Entity | A moving or independently saved world object: player, projectile, camera seat, or missile. |
| Block entity | Extra saved data and logic attached to one placed block, such as a siren or rocket pod. |
| NBT | Minecraft's key/value save-data format, used on items and world objects. |
| Event | A notification Forge sends when something happens (startup, tick, key press, render, etc.). |
| Mixin | A narrowly targeted modification of code owned by another mod. |

## Source-tree map

### `com.grenadeMod` — base gameplay and content registration

* `grenadeMod.java` — startup coordinator and Forge registration point.
* `Mod*.java` files — content catalogues (items, blocks, entities, sounds,
  effects, armour, and creative tabs).
* `Flashbang*`, `GasGrenade*`, and `IncendiaryGrenadeShellEntity` — throwable
  grenade items/projectiles and their effects.
* `Flashlight*`, `Smoking*`, `Siren*`, and `HeavyCombatHelmetItem` — standalone
  gameplay features.
* `KS23AnimatedItem` and `compat/ks23/` — the KS-23 weapon, its ammunition,
  actions, and GeckoLib animation support.
* `procedures/` — compact routines reused when a projectile hits or an
  explosion occurs.

### `client/` — code that only runs in a player's game

This package renders custom entities and items, listens to keys, draws HUD
overlays, and manages local audio.  Never move gameplay-authoritative decisions
here: a dedicated server has no client classes.

Notable areas:

* `ClientModEvents`, `ClientRenderers`, and `ClientKey*` connect rendering and
  controls to Forge's client event bus.
* `render/` and `model/` define how custom projectiles/items look.
* `ks23/` supplies first-person animation, HUD, FOV, and input behaviour.
* `illumination/` implements client-only flare/glare visuals.

### `compat/` — Warium, Valkyrien Skies, and feature systems

The largest package holds integrations and self-contained features:

| Area | Responsibility |
| --- | --- |
| top-level `compat/` | Shared blocks/items plus C4, claymore, mines, coloured vehicle parts, explosions, and helper utilities. |
| `aws/` | Advanced Warning System links, persistence, HUD data, and warning sounds. |
| `fuel/` | Fuel-tank links and the server-to-client fuel summary HUD. |
| `hud/` | Per-player HUD colour configuration and its screen/packets. |
| `illumination/` | Flare, mortar, and artillery illumination projectiles and effects. |
| `laserdesignator/` | Laser-designator item, target tracking, visual glare, menus, packets, and persistence. |
| `radar/` | Radar snapshots, map/HUD displays, client controls, and server requests. |
| `rscamera/` | Remote-camera block, saved links, camera view, upgrade UI, and its client/server packets. |
| `turret/` | Turret-gravity menu, saved settings, and runtime application to VS ships. |
| `tvmissile/` | TV-guided ordnance entities, camera control, target/launch context, and packets. |
| `weapon/` | Vehicle weapon HUD links, server service, and HUD packets. |

### `mixin/` — changes to dependencies

Each mixin changes one precise part of Warium, WariumVS, or Minecraft that is
not exposed through a normal Forge event/API.  The file name describes its
target feature; its class comment explains the reason.  The list in
`src/main/resources/mixins.wariumtactics.json` decides which mixins load on
both sides and which are client-only.  Read a mixin only after finding the
feature it supports in `compat/`.

## How a feature usually works

```
ModItems / ModBlocks (register an ID)
             |
             v
Item or Block class (player interaction)
             |
             +-- server updates the world / saved data
             |
             +-- packet --------------------------> client HUD, sound, render
             |
             +-- optional mixin ---> Warium/VS internals
```

For a feature with a screen (radar, camera, or HUD setting), start at its item
or block, then read the packet whose name begins with `Request`, `Set`, or ends
in `S2CPacket`.  Packets are the explicit boundary between what a player sees
and what the server is allowed to change.

## Resources are data, not Java code

`src/main/resources` is part of the mod but serves a different role:

* `assets/wariumtactics/lang/*.json` — player-facing text.
* `assets/wariumtactics/models`, `blockstates`, `textures`, `sounds.json` —
  appearance and audio references.
* `data/wariumtactics/recipes`, `loot_tables`, `advancements`, and `tags` —
  crafting, drops, achievements, and categories that Minecraft reads directly.
* `META-INF/mods.toml` — the mod's identity and dependency metadata.
* `mixins.wariumtactics.json` — the mixin loading list.

The `tools/warium-ballistics-calculator` folder is a separate browser-based
developer tool, not Minecraft runtime code.

## A safe reading order

1. Read `grenadeMod.java` and the `Mod*.java` catalogues.
2. Pick one small feature: flashlight, siren, flashbang, or C4.
3. Read the item/block class, then its entity or block entity (if present).
4. Read its packet(s) and client renderer/HUD only after understanding its
   server-side behaviour.
5. Finally inspect any mixins named after that feature.

When changing code, keep server decisions on the server, validate every C2S
packet, use the existing registration classes instead of constructing game
objects during a random event, and test both an integrated game and a dedicated
server when possible.
