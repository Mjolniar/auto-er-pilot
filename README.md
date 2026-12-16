# Auto-er Pilot

> [!WARNING]
> AI-generated. AI coding agents wrote the mod, the docs and the build checks.

When your fleet flies itself somewhere (a laid-in course, or a click on something), it steers more like the NPC fleets do. By default that's for planets, colonies, stars, stations, warning beacons, jump points, gates and star systems, and salvage and fleets are left to the game.

- Storms: It slows down in and just ahead of storm cells, since slow fleets don't get struck. If a detour adds 15 percent or less, it goes around. Once it's in a storm or has to slow down for one, it goes straight through and doesn't hunt for a way around. Random Assortment of Things' storms in the Abyssal Depths get the slow-down too, just no detour. On a long hyperspace leg, it plans the way around deep hyperspace (the clouds storms happen in) if that gets you there quicker than crawling through, within the same detour limit.
- Slipstreams: It rides a slipstream going your way if that saves at least 10 percent of the trip, and it gets off at the best point. Then it fixes the sideways drift. With Use slipstreams off it won't get on one, but if you end up in one it still gets off at the best point.
- Reverse Polarity: If you have it, it turns it on for a wrong-way slipstream when that's faster, and off after. Inside a stream that costs fuel and CR, so it's skipped when a ship's CR is too low. If you turn it off yourself, it stays off until your next target.
- Without Reverse Polarity: It stays out of wrong-way streams, or it crosses them at a gap or the weakest spot.
- Sustained Burn: It turns it on for long trips and while riding a stream, unless a stronger hostile fleet is close. If you turn it off, it stays off until your next target. A laid-in course counts as one target, all the way to the end. If you have SEEKER's Enhanced Sustained Burn, it uses that one, and it doesn't slow down for asteroids while it's on, since it stops the impacts. With RAT's Abyssal Burn, it uses that one in the Abyssal Depths and the others everywhere else, and it turns Abyssal Burn off when it has to slow down for a storm or asteroids, since Abyssal Burn cancels the slow-down.
- Hazards: It goes around coronas, black holes and stars. If what you're flying to sits inside a corona, it goes around the edge to the point nearest it and cuts straight in from there. Sustained Burn goes off for the way in, because a corona's wind pushes harder than a fleet can thrust with it on. It also keeps clear of where Industrial Evolution mortar shells are about to land, and dodges IndEvo meteors headed its way, like IndEvo's own fleets do. If a star or black hole is the target, it stops outside the corona and ends the course there.
- Coronas and pulsar beams: If a corona, a black hole or a pulsar beam holds the fleet back for 4 seconds (not while you're chasing a fleet), it turns Sustained Burn off for full acceleration, and then it uses Emergency Burn if every ship has the CR for it. If a pulsar beam still holds the fleet, it uses Transverse Jump to get out into hyperspace (same cost as doing it yourself, and not while you have Go Dark on), and if the target was in that system, the course is cleared. With SEEKER's Enhanced Emergency Burn, that's the one it uses.
- Hostile fleets: It goes around hostile fleets that are stronger than you and can see you, and it flies past weaker ones.
- Asteroids: It slows down in asteroid belts and fields so you don't take hits. If going around the outside of a belt or field at full speed beats crawling through it, it goes around, and if you're already in a belt and the way out and around is faster, it heads out. Industrial Evolution minefields count too, unless the mines are friendly to you.
- Jump points: It jumps without the dialog. If your course ends at the jump point you just came out of, the course ends there and it doesn't jump back out. A course to an empty spot on the map ends once you're there. The dialog still shows for hostiles at the exit, transponder questions, low fuel, wormholes, unstable jump points and jump points with more than one exit. Fuel and jump pay cost the same.
- Pulsar beams at jump points: If the other side of a jump point, gravity well or wormhole terminus is in a pulsar beam, the fleet stops short of it and waits until the beam has turned past, then jumps. After 10 days it jumps anyway.
- Transverse Jump: After you use Transverse Jump yourself, your course stays laid in, but the fleet waits where it comes out until you resume it.
- Gates: Once you have the Janus Device and At the Gates done, a course goes through two gates when that's at least 10 percent and one light year shorter. It jumps through without the dialog at the normal fuel cost and sets your course again on the other side. If the transit can't happen (not enough fuel, hostile fleets at the exit gate, etc.), it just flies you there the normal way. Lay in the same course again to fly direct. It won't start a route at a gate a mission wants you at, like the Magec gate, or at a gate another mod gives its own dialog, like Gladiator Society's pits. Gates in a system with a pulsar are skipped, so you don't come out in the beam (you can turn that off).
- Gate beacons: A Random Assortment of Things settlement with a Gate Beacon can be the exit of a gate route.
- Bifrost: With AoTD Vaults of Knowledge and a Bifrost Control Center, gate routes use Bifrost gates too (no fuel, same 30-day cooldown).
- Wormholes: With the Wormhole Scanner, gate routes also use your wormhole termini when that's shorter. It goes through without the dialog at the game's wormhole fuel cost, and it skips a terminus that's still unstable. If your transponder is off, it won't route you to a terminus in a system with markets.
- Capital key: With Auto Colonies running, hitting Home on the campaign map lays in a course for your capital, from anywhere (another system, hyperspace). It's a normal course, so it gets flown like any other one. If the capital's been captured, it goes to the colony Auto Colonies is using in its place. You can change the key in LunaLib.
- Taking control back: Holding a mouse button or the go-slow key gives you control back, and so do dialogs, battles and jumps.
- Targets: The Targets tab in LunaLib has a switch for each kind of thing you can fly to, so you can pick what it's used for. That's planets, colonies, stars, stations (with abandoned, research and mining stations and orbital habitats on their own), derelict ships, caches and cargo pods, debris fields, survey probes, survey ships, motherships, cryosleepers, gatehaulers, coronal hypershunts, other salvage (like Industrial Evolution's derelict stations), relays, buoys and arrays, stable locations, warning beacons, jump points, gates, star systems, hostile fleets, other fleets, and everything else. It goes by what you're flying to right now, so on a course to another system, the jump points on the way count as jump points. For anything you switch off, it still goes around coronas, stars and black holes in a star system (with Steer around hazards on), and does nothing else. Stuff from other mods goes by its type id, so a mod's research station usually counts as a research station.
- Settings: Everything has its own switch in LunaLib (F3), or in `data/config/better_autopilot.json` without LunaLib. Nothing shows on screen, and the Debug log setting writes the details to `starsector.log`.
- Compatibility: It works with Autopilot With Gates and leaves gate routes to it while its ability is on.

## Install

1. Download the zip from the [latest release](https://github.com/Mjolniar/auto-er-pilot/releases/latest).
2. Extract it into `Starsector/mods/`. To update, extract the new zip over the old folder.
3. Enable it in the launcher. LunaLib is optional.

It supports Starsector 0.98a through 0.98.5a-RC10, and you can add it to or remove it from a save at any time. On a build older than RC10 the launcher shows a version warning, but it'll still load. The patch notes are in the [changelog](CHANGELOG.md), and the forum thread is [topic 36441](https://fractalsoftworks.com/forum/index.php?topic=36441.0). Report bugs in the [issues](https://github.com/Mjolniar/auto-er-pilot/issues) with your `starsector.log` and modlist.

## Permissions

Modpacks, reuploads, forks and changes are all fine without asking or credit. Just don't sell it. See the [license](LICENSE).

## Building

Build it with JDK 17 (`javac --release 17`) against the `starsector-core` jars (`starfarer.api.jar`, `starfarer_obf.jar`, `fs.common_obf.jar`, `log4j-1.2.9.jar`, `json.jar`, `lwjgl.jar`, `lwjgl_util.jar`) and, optionally, LunaLib, which only `BALuna` uses. Then pack the classes into `jars/betterautopilot.jar`.
