# DeuClient

![Version](https://img.shields.io/badge/version-v1.6.2-2EFF7A)
![Minecraft](https://img.shields.io/badge/Minecraft-1.21%20to%2026.4.1-1C1C1C)
![Platform](https://img.shields.io/badge/platform-Windows%2010%2F11-1C1C1C)
![License](https://img.shields.io/badge/license-proprietary-22C55E)

DeuClient is a Minecraft launcher for Windows with its own Fabric client mod, **DeuCore**. The launcher takes care of the Microsoft login, Java, Fabric and mods. The mod adds a clean client interface, a movable HUD, cosmetics, zoom, a custom crosshair and a Discord call overlay. It is a visual and comfort client: no cheats.

**Full documentation is in the [Wiki](https://github.com/EmilDeuOfficial/DeuClient/wiki).**

## Features

### Launcher

- Microsoft login with several accounts; tokens are encrypted with Windows DPAPI. There is no offline login
- Modpacks with Fabric, Quilt, Forge, NeoForge or Vanilla (Forge and NeoForge are set up on the first launch), their own game folder, memory, icon, icon color and Minecraft version: mods, resource packs, shaders, datapacks, worlds, screenshots and settings per modpack
- Drag your own `.jar` and `.zip` files into a modpack (or onto its card): mods, resource packs, shaders and datapacks are sorted by their content
- Datapacks of a modpack apply to every world; with DeuCore also to newly created ones
- **New modpack** menu: import a `.mrpack` file, copy all modpacks from the CurseForge app, the Modrinth App or Prism Launcher, or create your own
- Modrinth built in: search, filters, dependencies, updates and `.mrpack` import
- Fabric modpacks come with Sodium, Lithium, FerriteCore, ImmediatelyFast and EntityCulling preinstalled (a deleted one stays deleted)
- World editor: name, game mode, difficulty, cheats and game rules; deleted worlds and screenshots go to the Windows recycle bin
- "Recommended" page with hand-picked fair mods for more FPS, better visuals and comfort
- Shop with capes and wings, 3D preview, own capes from a pixel editor or an image
- Host your own Paper or Vanilla server on your PC, with live console, player list and optional UPnP port forwarding
- First-start setup: pick maximum FPS, balanced or best visuals; the launcher then sets memory, Java arguments, process priority and the DeuCore features to fit your PC (repeatable in the settings)
- Theme color for launcher and game; launcher in 10 languages (German, English, Spanish, French, Italian, Portuguese, Russian, Chinese, Japanese, Hindi), the game in German and English
- Discord status "Playing DeuClient" while Minecraft runs (can be turned off in the settings)
- Finds Java or downloads Eclipse Temurin, parallel downloads with checksum verification
- NSIS installer in a dark design, automatic updates from GitHub releases: a new version is downloaded and installed in the loading screen when the launcher starts

### DeuCore (Minecraft 1.21 to 26.4.1)

- Own main menu, loading screen, pause menu, buttons, tooltips, list selection and advancement window; buttons that other mods add to the main menu are shown in the same style
- Mod menu on **Right Shift** with favorites, search and categories
- Menus are drawn finer than with Minecraft's "Auto" GUI scale; HUD, inventory and chat keep your setting
- HUD with nine elements (coordinates, FPS, ping, speed, compass, clock, effects, armor, keystrokes), moved with the mouse (**F8**), with grid and snapping
- **Menu layout**: move the buttons of the main and pause menu anywhere with **LAYOUT** at the bottom left, also buttons of other mods
- Six capes and six animated 3D wings ("Mythos-Kollektion"); the wings can replace the elytra
- **Online sync**: DeuClient players see each other's name icon, wings and capes on every server, changes within a few seconds, once the [cosmetics service](#online-sync-and-privacy) is set up
- Zoom with mouse wheel control, custom crosshair with its own editor
- **Fullbright** (key **G**), **NoFog** (distance fog, optionally under water and in lava) and the ping as a number in the player list; your own ping is measured every 10 seconds
- **Low Fire** and **Low Shield**: fire and shield further down in first person
- Recipe book, experience bar and level number in the client design
- **Item Physics**: dropped items lie on the ground (flat items lie flat, blocks stand still) and tumble in air and water; switch and spin speed in the mod menu
- **Dark mode** (on by default): inventory, chests, other containers and the hotbar in the dark DeuClient design with round corners and your theme color, with four hotbar styles to choose from; switch it off in the mod menu
- **Light overlay** (key **F7**): crosses on the floor show where monsters can spawn (red: any time, yellow: at night, green: never)
- **Mouse Tweaks**: drag with the right button to place single items, drag with the left button to collect or move stacks, move single items with the mouse wheel (behaves like the mod of the same name by YaLTeR, own implementation)
- **Inventory Tweaks**: refills your hand when blocks, food or a tool run out, and sorts inventories and chests with sort buttons or the middle mouse button (by category, name, amount or ID; continuous, in rows or in columns)
- **Minimap** in the DeuClient style (move and resize it in the HUD editor): turns with your view, square or round, block colors like in the world, coordinates and biome on a HUD card below (can be switched off), entity radar with colored dots (heads while you hold Tab), cave view, waypoints in any color, with your own icon and shape, that also show in the world, death points, chunk grid, slime chunks, biome borders, a trail line behind you that fades after a few seconds; free placement on the screen; many settings for size, opacity, frame, arrow, radar, waypoints and trail
- **World map** (key **M**): the whole explored world with fine, smooth zoom from far out to very close, mobs and players, highlighted chunk under the mouse, right-click menu, teleport, searchable waypoint panel, biome borders and trail. A waypoint shared in chat can be clicked by other DeuClient users to put it on their map
- **Food HUD**: saturation and exhaustion on the hunger bar, a flashing preview of hunger, saturation and health while holding food, and food values in tooltips (looks and behaves like [AppleSkin](https://modrinth.com/mod/appleskin), which is public domain)
- **Shulker preview**: the content of a shulker box or ender chest as a grid in the tooltip
- **Chat heads**: the sender's head in front of chat messages
- **3D skins**: the second skin layer gets depth
- **Mod pages in the launcher** show their gallery and load images that the browser cannot, in windows with a solid background
- **Sky**: your own sky color or a rainbow sky, sunset color, star brightness (also in the daytime) and cloud color; night and weather still darken it; resource pack skies in the OptiFine format (`optifine/sky`) are drawn too (Minecraft 26.1 to 26.4.1)
- **Spotify** (built in, from [SpotifyControl](https://github.com/EmilDeuOfficial/SpotifyControl)): player, playlists, search, lyrics in the world and listening parties, open with **Ctrl + M**; can be switched off in the mod menu; it takes the color of the client (can be switched off under Spotify in the mod menu). Needs Spotify Premium for the full features
- **DeuClient font** in menus, chat and overlays (signs keep the Minecraft font); **prefer Vulkan** is the default from Minecraft 26.2
- **Color filter**: brightness, contrast, saturation and hue of the whole picture with presets, in the game, in menus or both (Minecraft 26.1 to 26.4.1)
- **Durability tooltip**: the remaining durability at the end of the tooltip as numbers, a bar or a word, in the look of the Durability Tooltip mod
- **Server resource packs** only replace what they really change: unchanged copies of game files in them are ignored, and changed textures are shown exactly as the server made them, including their own buttons; if a server designs its own game menu, the DeuClient wordmark stays out of it
- **Large server resource packs** with thousands of font images load much faster, so joining does not time out
- **Server list** with a start button and sort arrows in the DeuClient style
- **Better grass** and **ore outlines**: grass, paths, podzol, mycelium and nylium look on their sides like on top; every ore gets a one pixel border with a gradient in the color of its ore, dark in the corners and bright in the middle of each edge (the look of the pack New Glowing Ores by GridExpert, CC BY-NC-SA 4.0, redrawn by code; the textures themselves are not copied)
- Always on: HUD elements stay readable behind the open chat, a much longer chat history, server addresses without a slow name lookup and leaving a singleplayer world at once while it saves in the background
- **Discord**: current call, members, mute and deafen in game, text channels, own friends list
  - Discord asks for permission only when you press **Sign in** in the Discord window (Ctrl+Y), once for all modpacks; never automatically at game start
- **Scout**: summary card next to another player's inventory when a server lets you open it (for example `/invsee`)
- The launcher language is chosen in the settings (10 languages; texts that are not translated yet appear in English). The mod follows the Minecraft language: German or English

| Minecraft | DeuCore |
| --- | --- |
| 26.1, 26.1.1, 26.1.2, 26.2, 26.3, 26.4, 26.4.1 | Full |
| 1.21 to 1.21.11 | Full |
| Other versions | Not available; the launcher still starts them with Fabric |

## Online sync and privacy

The service in `server/cosmetics` tells DeuClient players what other DeuClient players wear. Without a service address in the mod, nothing is sent.

- While you are in a world, DeuCore sends your player ID, your selection and your own cape (at most 16 KB, larger ones are scaled down) and asks about the player IDs in the player list.
- Signing in works like joining a Minecraft server: your access token goes to Mojang only, and the service asks Mojang to confirm the sign-in.
- The service stores one entry per player. Others see it only while it is fresh (8 minutes), and it is deleted after 30 days without use.
- Switch **Online sync** off in the mod menu to send nothing; your entry is deleted.

## Install

1. Run `DeuClient-Setup.exe` (from a [release](https://github.com/EmilDeuOfficial/DeuClient/releases)).
2. Start DeuClient, sign in with Microsoft and press **Spielen** / **Play**.

You need Windows 10 or 11 (x64). Java is handled by the launcher.

## Project layout

```text
src-tauri/   Launcher backend in Rust (Tauri): login, game start, modpacks, Modrinth, servers, worlds, updater, installer theme
src/         Launcher interface (React, Tailwind)
shared/      Types shared by both
mod/         DeuCore: one source (mc26) for Minecraft 1.21 to 26.4.1
resources/   Files shipped with the launcher (DeuCore jars, default settings)
server/      Online service for cosmetics
tools/       Build and asset scripts (icons, fonts, capes, wings)
img/         Logo and icon sources
public/      Static files of the interface
```

## License

Proprietary, all rights reserved. The official builds may be used, but the software may not be copied, modified or redistributed without written permission. See [LICENSE](LICENSE).

DeuClient is an unofficial launcher. It is not approved by or associated with Mojang or Microsoft.
