# Foundation: Essentials

**Cheat-style quality-of-life commands for singleplayer Minecraft (Fabric).**

Version 1.0.0 · Minecraft 26.3 · Fabric Loader 0.20.1+ · Fabric API for 26.3 · Java 25

---

## What it is

Foundation: Essentials is a Fabric mod that brings the most useful commands from the EssentialsX server plugin to singleplayer worlds, plus a few of our own. It is built for one player, so there are no permissions, ranks, teleport requests or economy.

## Why it exists

EssentialsX is a server plugin, so it can't run in singleplayer, and the Fabric ports we found were built for servers. We wanted the useful parts without the multiplayer extras, and we wanted commands that are quicker to type than vanilla's, such as `haste` instead of `minecraft:haste`.

## Key points

- **Every command works with cheats turned off.** You don't need to enable cheats when creating a world.
- **No `minecraft:` prefix.** Dropdowns, suggestions and typed names all drop it. Typing it still works.
- **Short names for enchantments.** `/enchant silk 1`, `/enchant dura 5` and `/enchant pp 4` all work.
- **Server-side only.** It doesn't change blocks, items or world generation, and removing it later won't break your world. Saved homes stay in a small file in the world folder.

---

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/) for Minecraft **26.3**.
2. Put these in your `mods` folder:
   - `foundation-essentials-1.0.0.jar`
   - [Fabric API](https://modrinth.com/mod/fabric-api) for 26.3
3. Start the game with the Fabric profile.
4. **Never keep two versions of Foundation: Essentials in `mods`.** The game won't start with both.

---

## Commands

### Crafting stations, anywhere

| Command | What it does |
|---|---|
| `/anvil` | Opens an anvil |
| `/workbench` | Opens a crafting table |
| `/grindstone` | Opens a grindstone |
| `/loom` | Opens a loom |
| `/cartography` | Opens a cartography table |
| `/smithing` | Opens a smithing table |
| `/stonecutter` | Opens a stonecutter |
| `/enderchest` | Opens your ender chest |
| `/disposal` | Opens a trash chest. Whatever is inside is deleted when you close it. |

### Items

| Command | What it does |
|---|---|
| `/give <targets> <item> [count]` | Replaces vanilla `/give`. With no count you get **one full stack**: 64 dirt, 16 oak signs, 1 diamond sword. With a count you get exactly that many, split into stacks. Works with `@a`, `@p`, `@r`, `@s`, `@e`, `@n` and player names. Items that don't fit your inventory drop at your feet. |
| `/item <item> [amount]` | Gives yourself items. The default is 1. Vanilla `/item replace` and `/item modify` still work. |
| `/repair` | Fully repairs the item in your hand |
| `/repair all` | Repairs everything damaged in your inventory |
| `/enchant` | Lists the enchantments that fit the item in your hand |
| `/enchant <name> [level]` | Enchants the held item. Levels go from 1 to 255 and ignore vanilla limits and conflicts. |
| `/potion <effect> [seconds] [level]` | Adds an effect to the potion or tipped arrow in your hand. With anything else in your hand, it creates a new potion. Defaults are 60 seconds and level 1. |
| `/hat` | Wears the held item on your head. With an empty hand it takes the hat off. |
| `/more` | Fills the held stack to its maximum |
| `/spawner <mob>` | Changes the mob of the monster spawner you're looking at |

**What the `/enchant` list looks like:**

> **Enchantments for Diamond Pickaxe:** efficiency (5), fortune (3), mending (1), silk_touch (1), unbreaking (3), vanishing_curse (1)

The heading is aqua, the names are white and the max levels are grey. If you hold something that can't be enchanted, it says so.

### You

| Command | What it does |
|---|---|
| `/heal` | Full health, hunger and air. Puts out fire and removes harmful effects, but keeps your buffs. |
| `/feed` | Fills hunger and saturation |
| `/god` | Toggles invincibility. It doesn't block `/kill` or the void. |
| `/nightvision` | Toggles permanent night vision with no particles |
| `/fly` | Toggles flight in any game mode |
| `/speed <1-10>` | Changes walking or flying speed, whichever you're doing. 1 is normal. |
| `/speed walk <1-10>` | Sets walking speed |
| `/speed fly <1-10>` | Sets flying speed |
| `/exp` | Shows your level and progress |
| `/exp give <amount>` | Gives XP points |
| `/exp give <amount> levels` | Gives levels |
| `/exp set <level>` | Sets your level |
| `/gms`, `/gmc`, `/gma`, `/gmsp` | Switches to survival, creative, adventure or spectator |
| `/effect ...` | Vanilla `/effect`, usable with cheats off. The dropdown has no `minecraft:`. |

### Travel

| Command | What it does |
|---|---|
| `/top` | Teleports you to the highest block above you |
| `/thru` | Teleports you through the wall you're facing (up to about 8 blocks away) to the next open space. Look steeply up or down to go through a ceiling or floor. |
| `/jump` | Teleports you onto the block you're looking at |
| `/spawn` | Teleports you to the world spawn |
| `/sethome [name]` | Saves your location. The default name is `home`. |
| `/home [name]` | Goes to a home, also across dimensions. With no name, it goes to `home`, or the only home, or lists them. |
| `/delhome <name>` | Deletes a home |
| `/back` | Returns you to where you were before your last teleport or death |

### Weather and time

| Command | What it does |
|---|---|
| `/sun` | Clears the weather |
| `/rain` | Starts rain |
| `/thunder` | Toggles a thunderstorm |
| `/day`, `/noon`, `/night`, `/midnight` | Sets the time of day |
| `/time ...`, `/weather ...` | Vanilla commands, usable with cheats off |

---

## Short names for enchantments

You can type any of these, or the full name, in `/enchant`. Spaces, underscores and capital letters are ignored, so `silk touch`, `silktouch` and `Silk_Touch` are the same. All of these also appear in the dropdown.

| Enchantment | Short names |
|---|---|
| protection | `protect`, `prot` |
| fire_protection | `fireprotect`, `fireprot`, `firep` |
| feather_falling | `fallprotection`, `fallprot`, `fallp`, `featherfall` |
| blast_protection | `blastprotect`, `blastprot`, `blastp`, `explosionprotection`, `expprot` |
| projectile_protection | `projectileprotect`, `projectilep`, `projprot`, `pp` |
| respiration | `oxygen` |
| aqua_affinity | `aqua`, `waterworker` |
| depth_strider | `depth`, `strider` |
| frost_walker | `frost` |
| soul_speed | `soul`, `souls` |
| swift_sneak | `swift`, `sneak` |
| sharpness | `sharp`, `alldamage`, `alldmg` |
| smite | `undeaddamage` |
| bane_of_arthropods | `bane`, `arthropods`, `ardmg` |
| knockback | `kb` |
| fire_aspect | `fire`, `firea`, `fireasspect` |
| looting | `loot`, `mobloot` |
| sweeping_edge | `sweep`, `sweeping` |
| efficiency | `eff`, `digspeed` |
| silk_touch | `silk` |
| unbreaking | `durability`, `dura` |
| fortune | `fort` |
| power | `arrowdamage` |
| punch | `arrowknockback`, `arrowkb` |
| flame | `firearrow` |
| infinity | `infinite`, `infarrows` |
| luck_of_the_sea | `luck`, `lots` |
| riptide | `rip` |
| impaling | `impale` |
| channeling | `channel` |
| multishot | `multi` |
| quick_charge | `quick` |
| piercing | `pierce` |
| wind_burst | `wind` |
| mending | `mend` |
| thorns | `thorn` |
| lure | `lur` |
| loyalty | `loyal` |
| density | `dense` |
| breach | `br` |
| lunge | `lung` |
| binding_curse | `binding`, `bindingc`, `curseofbinding` |
| vanishing_curse | `vanishing`, `vanishingc`, `curseofvanishing` |

**Examples**

```
/enchant silk
/enchant fortune 5
/enchant vanishingc
/enchant pp 10
```

---

## Things to know

- **What resets:** `/fly`, `/god` and `/back` are forgotten when you close the world. Homes are kept.
- **Speed:** `/speed` may persist. To reset it, use `/speed walk 1` and `/speed fly 1`.
- **Flight and death:** flight is restored after you die, respawn or change dimension.
- **`/thru`:** it needs a wall within about 8 blocks, and free space behind it with room to stand.
- **`/spawner`:** you must be looking at a spawner within 6 blocks.
- **Homes** are stored in `foundation-essentials-homes.properties` in the world folder.
- **Other mods:** this mod replaces vanilla `/give` and `/enchant`. Another mod that changes them may conflict.

---

## Changelog

### 1.0.0 — first release

- Portable stations: `/anvil`, `/workbench`, `/grindstone`, `/loom`, `/cartography`, `/smithing`, `/stonecutter`, `/enderchest` and `/disposal`
- Items: `/give` (full stack by default), `/item`, `/repair`, `/enchant` (with a list of what fits the held item), `/potion`, `/hat`, `/more` and `/spawner`
- Player: `/heal`, `/feed`, `/god`, `/nightvision`, `/fly`, `/speed`, `/exp` and the game mode shortcuts `/gms`, `/gmc`, `/gma` and `/gmsp`
- Travel: `/top`, `/thru`, `/jump`, `/spawn`, `/sethome`, `/home`, `/delhome` and `/back`
- Weather and time: `/sun`, `/rain`, `/thunder`, `/day`, `/noon`, `/night` and `/midnight`
- Vanilla `/effect`, `/time` and `/weather` usable with cheats off
- No `minecraft:` in dropdowns, suggestions or typed names
- Short names for every enchantment, in the dropdown and when typed
- Coloured, one-line enchantment list for the held item

---

## Planned

- **A port to Minecraft 26.4.** That version changed how commands are written, so it needs a careful port and fresh testing.
- Possibly a full stack by default for `/item` as well, to match `/give`.

Ideas that haven't been added: more portable stations, kits and extra teleport shortcuts.

---

## Credits

Part of the **Foundation** project family. Built together in conversation with Claude. Inspired by [EssentialsX](https://essentialsx.net/), which it is not affiliated with.
