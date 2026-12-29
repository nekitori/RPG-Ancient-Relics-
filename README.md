# Ancient Relics · 0.2.1

**Minecraft Java 1.21.1 · Fabric · JDK 21**

Master three relics and turn the Tide Sentinel’s own attack against it.

![The Tide Sentinel](art/playtest/guardian.png)

## Launch from source

On Windows, double-click [Play.cmd](Play.cmd). It picks up the local JDK in `.tools\jdk-21` if present. **Fresh clone?** Install JDK 21 and set `JAVA_HOME` to its folder. Gradle downloads dependencies on first launch. No IDE or global Gradle installation required.

Open [START-HERE.html](START-HERE.html) locally or use the terminal at the repo root. For the portable JDK in PowerShell, run `$env:JAVA_HOME = (Resolve-Path .\.tools\jdk-21).Path` first.

| Task | Windows PowerShell | macOS / Linux |
| --- | --- | --- |
| Launch the game | `.\gradlew.bat runClient` | `sh ./gradlew runClient` |
| Run server GameTests | `.\gradlew.bat runGameTest` | `sh ./gradlew runGameTest` |
| Build the mod | `.\gradlew.bat build` | `sh ./gradlew build` |

Build output: `build/libs/ancient-relics-0.2.1.jar`.

## Find the Tide Beacon

Explore newly generated beaches, snowy beaches and stony shores. Look for the [lighthouse at dusk](art/playtest/dusk.png). Its [chest](art/playtest/chest.png) holds a **Tideheart Staff** and **The last keeper’s journal**.

![A naturally generated Tide Beacon on a stony shore](art/playtest/lighthouse.png)

To visit this exact beacon, create a **Default** world with seed `4507`. The tower is near **X −528, Z −224**; the chest is at **−534, 66, −229**. With commands enabled, use `/locate structure ancient_relics:tide_beacon` to find the nearest one on any seed.

## First playthrough

For a quick test, start a **new Creative world** on Normal with commands enabled. **R** opens abilities and quests; **Esc** closes them. This menu does not pause the game. **F5** cycles the camera.

1. **Get the staff.** Loot the beacon or use **R → Claim staff** with empty hands and a free inventory slot. The shortcut works once, before quest progress, if you carry no staff. To craft another, center an amethyst shard on a crafting table, with a prismarine shard above and gold ingots left, right and below.
2. **Earn Emberblade.** Find flat ground, equip the staff and run `/summon minecraft:husk ~2 ~ ~`. Right-click the air or select **R → Tidal Pulse**. Follow the husk within four blocks, wait for **Ready** and repeat for three hits total.
3. **Awaken the Sentinel.** Equip Emberblade. Land two **Ember Ring** casts within three blocks of a monster. Summon another husk if needed. Melee attacks do not count.
4. **Duel the Sentinel.** Hold the staff facing eight blocks of open space. Select **R → Call Sentinel**. Keep the staff and blade next to each other on your hotbar. Stay within 24 blocks and win within 150 seconds, or call it again to retry.
5. **Try Stormspear.** Victory awards the spear once. Summon a cluster of husks. **Chain Lightning** hits the nearest visible monster, then jumps up to four blocks between targets.

## Reading the fight

| Cue | Response |
| --- | --- |
| [Gold crystal](art/playtest/reflect.png) and a short chime | Right-click the staff to reflect the orb. |
| [Red-hot cracks](art/playtest/embers.png) and three metallic scrapes | Sidestep the charge. The direction is locked during the wind-up. |
| [Violet foam](art/playtest/foam.png) and bubbling | Run clear of the marked ground before the geyser erupts. |
| **Strike the core!** | Close in after a dash or reflected orb. Land timed left-clicks with the blade while the shield is down. |

At 18 of 36 health, the Sentinel [changes color](art/playtest/phase-ii.png), speeds up and can mark two zones at once. The server simulates the duel for the summoner; bystanders cannot strike the boss or take damage from its attacks. The warnings adapt to [steps and snow](art/playtest/steps.png) without changing blocks. The stone floor in the combat shots was built for the playtest; only the lighthouse generates naturally.

## Progression and tuning

Upgrading from 0.1.0? Your Tideheart is now the staff and keeps its resonance. Only load one version of the mod at a time.

Quests follow the player. **Resonance follows the weapon:** one point per successful cast, regardless of target count. Levels 2 and 3 unlock at 3 and 8 points, adding one block of range each. Main-hand relics take priority.

The [top-left display](art/playtest/hud.png) shows progress to the next level in purple. The lower bar tracks recharge in your weapon's color. If a quest reward drops because your inventory is full, pick it up. To replace a lost, unlocked blade or spear, unequip all relics and press **R** with a spare slot and one diamond. Replacements start at level 1.

From level 2, press **R** to choose a [permanent path](art/playtest/paths.png) for that weapon:

- **Power:** stronger staff knockback, more sword or spear ability damage, or 7 damage instead of 5 per reflected orb.
- **Tempo:** two-thirds of the normal cooldown (40 instead of 60 ticks by default).

All relics share a cooldown. Misses cost 10 ticks and give no resonance. To restore defaults:

| Game rule | Effect |
| --- | --- |
| `/gamerule relicCooldownTicks 60` | Base cooldown after a hit: 20–60 ticks. |
| `/gamerule relicDamagePercent 100` | Sword and spear ability damage: 25–300%. |

## Follow one cast

- [TideheartScreen](src/client/java/dev/ancientrelics/TideheartScreen.java) sends an empty cast request. [AncientRelics](src/main/java/dev/ancientrelics/AncientRelics.java) identifies the sender. [Tideheart](src/main/java/dev/ancientrelics/Tideheart.java) handles both the request and right-click, validating equipment, cooldown and visible targets on the server.
- [Quests](src/main/java/dev/ancientrelics/Quests.java) tracks milestones and rewards. [TideSentinel](src/main/java/dev/ancientrelics/TideSentinel.java) controls the duel and synchronizes seven combat poses. [SentinelMovement](src/main/java/dev/ancientrelics/SentinelMovement.java) checks the flight path.
- [SentinelRunes](src/client/java/dev/ancientrelics/SentinelRunes.java) draws attack warnings on the client. [SentinelFx](src/main/java/dev/ancientrelics/SentinelFx.java) handles boss effects; [RelicEffects](src/client/java/dev/ancientrelics/RelicEffects.java) turns weapon events into particles.

## Assets

- **Beacon:** from the repo root, run `python -B art/structures/tide_beacon.py` to regenerate the [NBT template](src/main/resources/data/ancient_relics/structure/tide_beacon.nbt). The [chest loot](src/main/resources/data/ancient_relics/loot_table/chests/tide_beacon.json) is separate.
- **Sound:** [20 effects](src/main/resources/assets/ancient_relics/sounds.json) cut and layered from Codex Sound recordings. Each weapon has a distinct cast and melee hit. The Sentinel's warnings lead its attacks, and parries and core reactions replace the normal weapon sound. Open [the local listening guide](START-HERE.html#sounds) to compare them. All have English and Spanish subtitles.
- **Art:** edit the [staff icon](art/tideheart.vectorcraft) or [weapon SVGs](art/weapons/) in VectorCraft. Export transparent 32×32 PNGs to [textures/item](src/main/resources/assets/ancient_relics/textures/item/) for the menu. The 3D weapons use a separate [palette](art/weapons/alloy.svg) exported to `textures/item/alloy.png`. Run `node art/weapons/models.cjs` to regenerate the three models, then `node art/weapons/arsenal.cjs` for the [illustrated field guide](art/weapons/arsenal.svg).

Use [GameTests](src/gametest/java/dev/ancientrelics/) for server rules. Check HUD, menu, particles, sound and multiplayer behavior in-game. The [screenshots](art/playtest/) are from single-player playtests.
