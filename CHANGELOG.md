# Changelog

## 0.1.58
- Saves: Fixed a Sustained Burn or Reverse Polarity turn-off kept for a salvaged or expired target being written to the save as the whole object.
- Pulsar beams: Fixed a wrong turn rate for one plan when a trip starts after days in the system without one.
- Stability: Errors while reading settings, on game load and in the gate transit dialog are caught and logged.
- Log: Lines about a fleet held in a corona or pulsar beam name a map point by its system.

## 0.1.57
- Hazards: Added "Steer around star coronas", on by default. With it off, the fleet flies through coronas, and a course to a star goes to the star with no stop outside the corona. Suggested by kami360.
- Hazards: Added "Steer around pulsar beams", off by default. The fleet flies on, waits for the beam to pass, or goes by a point around the star. With no way clear of the beam, it takes the way with the least time in it. Suggested by kami360.
- Hazards: "Steer around hazards" stays the main switch for both and for black holes. Saved settings carry over.

## 0.1.56
- Abyssal Burn: Stays on while the fleet slows down for storms or asteroids. It was turned off for every slow-down, which kept it off for most of the Abyssal Depths.
- Abyssal Burn: Turned on in the Abyssal Depths while slowing down for storms too. It is left off while Go Dark is on.
- Abyssal Burn: Takes the place of Sustained Burn once after the fleet enters the Abyssal Depths. The normal one takes its place once after the fleet leaves.

## 0.1.55
- Targets: Added Abyss objects, on by default: abyssal lights, wrecks, caches, beacons and anything else in abyssal hyperspace, and everything in Random Assortment of Things' Abyssal Depths. The fleet slows down for storms on the way. These were under the other switches, most of them off by default.
- Targets: Planets, jump points, gates, star systems, map points and fleets in the abyss stay under their own switches.

## 0.1.54
- Targets: Fixed the steering stopping in hyperspace on a course to a warning beacon. Warning beacons are on by default. The switch has a new id (ba_tBeaconsOn), so a value saved before 0.1.54 no longer keeps them off.

## 0.1.53
- Storms: The route around deep hyperspace is planned 60,000 units ahead at most. The rest of a longer leg is planned on the way.
- Performance: The route search takes less time. Path smoothing checks each corner forward from the last one.
- Performance: The terrain list of a location is read once per 0.25 seconds and shared by the hazard, asteroid, slipstream and storm scans.
- Performance: The slipstream ride estimate reuses its arrays.
- Performance: The pulsar beam check at a wormhole exit runs once per 0.25 seconds while the fleet waits at the terminus.

## 0.1.52
- Jump points: Fixed the fleet jumping back out when the course ends at the jump point it just arrived through. The course ends there.
- Arrival: A course to a point on the map ends when the fleet reaches the point.
- Storms: Added a route around deep hyperspace for hyperspace legs over 8000 units. It is taken when it is at least 8 percent quicker than the straight line with the storm slow-down, within the storm detour limit. New setting: Go around deep hyperspace, on by default.
- Performance: Keys are read once per 5 ms in place of once per game update (255 reads each).
- Performance: The Random Assortment of Things storm scan is skipped in locations with none of its storm terrain.
- Performance: Industrial Evolution shell and meteor scans are skipped in hyperspace. Far fleets are skipped before their speed is read.
- Performance: Log texts for the idle states are built only with the debug log on.
- Log: Fixed a second Sustained Burn line (turned off by the game or another ability) after the mod turned it off itself.
- Log: The first status line of a target comes after its first state line.

## 0.1.51
- Capital key: The default key is Home. The setting has a new id (ba_capitalHotkey), so installs that ran 0.1.50 get Home too.

## 0.1.50
- Capital key: Added. With Auto Colonies enabled, ] on the campaign map lays in a course for the Auto Colonies capital. It works from another star system and from hyperspace. The key is a LunaLib setting (Capital key).
- Capital key: A captured capital gives a course for the colony Auto Colonies uses in its place. With no capital, one line is shown. At the capital, nothing happens.
- Capital key: Ignored while a dialog, a menu or a screen (map, fleet, intel and the others) is open, and with Ctrl or Alt held.

## 0.1.49
- Hazards: Targets switched off in the Targets tab are steered around coronas, event horizons, stars and black holes in star systems. A switched-off target inside a corona is reached through the entry point with Sustained Burn off. Nothing else of the steering applies to them. A fleet as the target gets the way around only.

## 0.1.48
- Hazards: Fixed the fleet going back and forth at the edge of a corona on the way to a jump point, planet or station inside it. Once it heads in, it keeps heading in.
- Hazards: Sustained Burn is turned off for the way into a corona that holds the target, from 1500 units before the entry point. With it on, the corona's wind is stronger than the fleet's thrust and pushes the fleet back out.
- Hazards: A fleet inside a corona flies out and around the edge to a target on the far side of the star.
- Hazards: A target just outside a corona, within the hazard margin, is approached straight from outside.
- Hazards: Around a corona, star or black hole the fleet steers against its sideways speed, so speed toward the hazard is cancelled first.
- Targets: Stations are steered for on every install. The switch has a new id (ba_tStationsOn), so a value saved before 0.1.44 no longer keeps stations off.

## 0.1.47
- Log: A course to an empty spot on the map is named by its system, or by the nearest system in hyperspace. Fixed log lines naming it "unknown location".

## 0.1.46
- Compatibility: Updated for Starsector 0.98.5a-RC10. RC10 needed no code change.
- Compatibility: Supports Starsector 0.98a through 0.98.5a-RC10. The game's jump pay step for wormhole jumps (added in 0.98.5a-RC9) is found by name and skipped on game versions without it.
- Compatibility: The required game version is 0.98.5a-RC10. On older 0.98 builds the launcher shows a version warning and the mod can still be enabled.

## 0.1.45
- Storms: While the fleet slows down for a storm, and for 4 seconds after, there is no storm detour. Fixed the fleet turning toward the target while braking and away again once slow.
- Storms: A storm circle from before a slipstream ride is not taken up again after it.
- Asteroids: A belt or field the route goes around is kept until the straight way clears it. Fixed the fleet cutting the last corner through the belt's edge and slowing down there.
- Asteroids: The slow stretch through a belt is computed in double precision.

## 0.1.44
- Storms: Fixed the fleet slowing down and moving back and forth inside a storm with "Steer around storms" on. Inside a storm, and for 4 seconds after leaving one, it goes straight through slowly. A storm to go around is looked for every 2 seconds, and the circle found is kept while it is still in the way. Storms too big to circle are crossed. Reported on the forum.
- Hazards: A target inside a corona or event horizon is reached along the edge to the point nearest it, then straight in. Before, the fleet flew straight through the corona. Reported on the forum.
- Hazards: Black holes without an event horizon terrain are steered around by their own radius.
- Targets: Stations are on by default. A station behind a star was left to the game's autopilot, which flies straight through the corona. Reported on the forum.
- Asteroids: Added "Go around asteroid belts and fields when that's faster" (on by default). When the way around a belt or field at full speed is at least 10 percent quicker than crossing it slowly, the route goes around. From inside a belt, it heads out and around when that is quicker. Suggested on the forum.

## 0.1.43
- Sustained Burn, Reverse Polarity: A turn-off for a laid-in course also holds on a detour to a clicked target. Fixed Sustained Burn being turned on for the detour and staying on for the rest of the course.
- Sustained Burn, Reverse Polarity: A click on a jump point is checked against the course's current route each time.
- Slipstreams: The point ahead moves past every fleet circle over it, also on a bending stream.
- Pulsar wait: A new wait at a wormhole terminus gets its own 10 days after the beam passes or the player flies off.

## 0.1.42
- Slipstreams: While riding, a hostile fleet sitting on the stream about 3000 units ahead is no longer skipped by the route.
- Sustained Burn: A turn-off by the game while a dialog is open or in a battle is no longer taken as the player's.

## 0.1.41
- Targets: Abandoned stations with no market, such as the Abandoned Research Station in Tia-Taxet and the Abandoned Spacedock in Kumari Kandam, are filed under abandoned stations.
- Pulsar wait: Fixed a mouse click (ability bar, time controls) restarting the 10-day wait at a jump point, and the fleet stopping again after the wait had ended.
- Pulsar wait: The wait at a wormhole terminus ends after 10 days, as at jump points.
- Sustained Burn, Reverse Polarity: A turn-off for a laid-in course stays when the player clicks the course's next jump point or takes a detour to a clicked target.
- Random Assortment of Things: Fixed the fleet slowing down for "asteroids" in Abyssal Depths storm cells. Storms there are handled by the storm setting.
- Industrial Evolution: The mortar blast size is read once per load.

## 0.1.40
- README, settings: Removed the line that said Industrial Evolution radiation fields are steered around.

## 0.1.39
- Industrial Evolution: Meteors moving away from the fleet are no longer dodged. Fixed the fleet swerving after a meteor had passed.
- Industrial Evolution: Rocks that move on an orbit with no velocity are left out, as IndEvo's own fleets do.
- Hazards: Meteors and mortar shells no longer move the stop point outside a star or corona.

## 0.1.38
- Industrial Evolution: Dodges meteors and rogue asteroids that would pass within their radius plus the fleet's radius plus 150 units in the next 4 seconds, under "Steer around hazards". Same rule as IndEvo's own fleets.

## 0.1.37
- Wormholes: The pulsar beam wait works at a terminus with links to several others. Fixed the fleet going through into the beam on arrival.
- Reverse Polarity: The player's turn-off is kept across save and load. It counts only in hyperspace, when no other ability turned it off.
- Gate routes: The player's Sustained Burn and Reverse Polarity turn-offs last the whole gate route to the target.
- Random Assortment of Things: Fixed the storm check keeping the last save's terrain in memory after loading another save.
- Industrial Evolution, Random Assortment of Things: Shell and storm reading start over on each load after an error.
- README: Colonies are listed among the default targets.

## 0.1.36
- Random Assortment of Things: Slows down in and ahead of storming and signaling cells of the Abyssal Depths storms, under "Slow down in storms". No detour around them.

## 0.1.35
- Gate routes: Planned with the Janus Device in cargo, as the game's gate dialog allows. Fixed no gate routes after At the Gates until the device was used.
- Wormholes: With "Wait out pulsar beams at jump points" on, the fleet waits at the entry terminus while the exit is in a pulsar beam. After 10 days it goes through.

## 0.1.34
- Slipstreams: While riding a stream, stronger hostile fleets are checked along the stream ahead. Fixed the fleet leaving a stream for a fleet near the straight line to the target.
- Reverse Polarity: If the player turns it off, the steering leaves it off until the next target.
- Sustained Burn: The player's turn-off lasts the whole laid-in course. Fixed it coming back on after each jump.
- Jump points: The pulsar beam wait starts over after the player takes control. Fixed an old wait making the fleet give up at once.
- Slipstreams: Fixed the drift correction after a crossing being applied twice.
- Storms: Fixed a held storm slow-down cutting a slipstream's push for up to 1 second.
- Slipstreams: Reverse Polarity mid-switch counts as usable. Fixed a crossing being planned while it switches off.

## 0.1.33
- Industrial Evolution: Slows down in minefields under "Slow down in asteroid belts and fields". Mines friendly to the player are left out. Enhanced Sustained Burn does not skip them.
- Hazards: Other mods' corona-like terrain counts as a corona when it reports a size.
- Industrial Evolution: Steers clear of mortar shell landing points until the shells land. Room: IndEvo's blast radius setting plus 100 units.
- Targets: Other mods' probes go under survey probes. SEEKER's boss ship wrecks go under derelict ships.
- Settings: The Enabled description lists colonies among the default targets.
- Settings: The storm detour limit is described as the extra distance a detour adds.
- Settings: Removed the Neutrino Detector line from "Burn out of coronas and pulsar beams".
- README: Targets from other mods are sorted by type id. Jump points with more than one exit keep the dialog.

## 0.1.32
- Sustained Burn: Removed the turn-off within 2000 units of the target.
- Coronas and pulsar beams: Removed the turn-off close to the target. Sustained Burn goes off only when a corona, event horizon or pulsar beam holds the fleet back for 4 seconds.

## 0.1.31
- Pulsar beams: No Transverse Jump out of a beam while Go Dark is on.
- Jump points: While the fleet waits out a pulsar beam at a jump point, storms, slipstreams and stronger hostile fleets on the way to the wait point are handled as on any trip.
- Hazards: A corona or event horizon next to the target is no longer left out of the route. Its circle stops short of the target.
- Hazards: With a star as the target, the stop point is moved along the corona's edge out of a second star's corona.
- Storms: A storm detour keeps its circle for 2 seconds while the storm's cells change. The fleet no longer turns back into the storm when a new circle reaches it.
- Storms: Fixed no slow-down at faint slipstream edges.
- Routing: The side picked around an obstacle is kept while the fleet is at its edge.
- Slipstreams: With "Use slipstreams" off, the fleet still gets off a stream it ends up in at the best point. It no longer rides to the stream's end.
- Slipstreams: A crossing under way goes on when Reverse Polarity becomes usable mid-stream. No paid switch inside the stream.
- Slipstreams: A crossing planned before entering another stream is dropped.
- Sustained Burn: Turned off by the player, it stays off for that target after a save and load.
- Gate routes: When a gate of the route is removed (a Bifrost gate whose colony is lost), the course to the target is laid in.
- Gate routes: No route starts at a gate a mission marks, such as the Magec gate in At the Gates. Its own dialog opens there.
- Gate routes: No route starts at a gate with its own dialog from another mod, such as Gladiator Society's pit gates. They can still be the exit.
- Wormholes: No wormhole route to a terminus where the game would ask about the transponder.
- Targets: Other mods' entities are sorted by their type id: research, mining, habitat, cryosleeper, hypershunt (tap), crate and wreckage.
- Performance: The slipstream and wind hazard tests run on plan ticks, not every frame.

## 0.1.30
- Jump points: Added "Wait out pulsar beams at jump points" (on by default). When the exit of a jump point or gravity well is in a pulsar beam, the fleet waits short of it until the beam has turned past, then jumps. After 10 days it jumps anyway.
- Sustained Burn: Goes off once within 2000 units of where the trip ends, as NPC fleets do. Not while chasing a fleet. Turned on again after that, it stays on.
- Gate routes: A transit that can not happen at the entry gate no longer opens the gate dialog. The course to the target is laid in.
- Gate routes: A route ends on the way to the entry gate once the transit can not happen (fuel, network, settings). Hostile fleets at the exit are checked at the gate.
- Targets: Domain-era derelicts are split into Survey probes, Survey ships, Motherships, Cryosleepers, Gatehaulers and Coronal hypershunts.
- Targets: Added Other salvage, for salvageable objects that fit no other switch, such as Industrial Evolution's derelict stations. They were under Everything else.

## 0.1.29
- Log: Debug log state lines are written once a state holds for 1 second. States that flip back and forth within a second are not each written.
- Coronas and pulsar beams: The escape steps run only for targets switched on in the Targets tab. They do not run while flying to a fleet.
- Coronas and pulsar beams: Progress is measured toward where the trip ends. For a course to a star, that is the stop point outside its corona.
- Emergency Burn: Fixed Emergency Burn being skipped while the Neutrino Detector or another toggle was on. The game turns those off when it starts. Go Dark still blocks it.
- Transverse Jump: Fixed the wait after a Transverse Jump staying set when the mod was turned off and on during the wait.
- Sustained Burn: Not turned on in hyperspace with no fuel.
- Gate routes: A route ends when its target is gone, and the course to the entry gate is cleared.
- Gate routes: A transit through the game's own gate dialog ends the route and lays in the course to the target.
- Gate routes: When the shortest route needs more fuel than the fleet has, the next network's route is tried.
- Gate routes: The fuel estimate includes the jumps out of a system before the entry gate and after the exit gate.
- Bifrost: An exit gate only has to be unused, as in AoTD. The entry gate still has to be supplied and not cooling down.
- Wormholes: The jump pay step is skipped on game versions that do not have it.
- Steering: A detour point inside another obstacle switches to the other side of the circle when that side is clear.
- Steering: Fixed the way out of a circle when the fleet is at its centre.
- Slipstreams: The fleet lines up before a crossing that is further along the stream. Crossings the fleet is already past on a curved stream are not picked.
- Performance: The hyperspace anchor check runs only for targets in hyperspace.

## 0.1.28
- Settings: Added a Targets tab in LunaLib with a switch for each kind of target: planets, colonies, stars, stations, abandoned stations, research stations, mining stations, orbital habitats, derelict ships, caches and cargo pods, debris fields, Domain-era derelicts, relays, buoys and arrays, stable locations, warning beacons, everything else, jump points, gates, star systems and map points, hostile fleets and other fleets.
- Settings: Defaults are unchanged. Planets, colonies, stars, jump points, gates and star systems are on. The rest are off.
- Targets: Stations, salvage, fleets and other objects that are switched on are flown to like planets. Only stars, black holes, star systems and map points stop outside a corona.
- Without LunaLib: The same switches are the ba_t keys in data/config/better_autopilot.json.

## 0.1.27
- Compatibility: Updated for Starsector 0.98.5a-RC9.
- Jump points: Jumps without the dialog charge the game's jump pay, as the dialog does.
- Wormholes: The transit applies the game's jump pay rules, as the jump dialog does.

## 0.1.26
- Transverse Jump: After a Transverse Jump the player used, the course stays laid in and the fleet waits until the player resumes it. The pulsar beam escape jump is not held.
- Settings: Added "Wait after a Transverse Jump" (on by default).

## 0.1.25
- Sustained Burn: Uses RAT's Abyssal Burn in the Abyssal Depths. Elsewhere the order is Enhanced Sustained Burn, the game's Sustained Burn, then Abyssal Burn.
- Sustained Burn: Abyssal Burn is turned off while the steering slows down for storms or asteroids. Sustained Burn comes back on after.
- Sustained Burn: No second Sustained Burn kind is turned on while one is on.
- Emergency Burn: Uses SEEKER's Enhanced Emergency Burn when the fleet has it.

## 0.1.24
- Sustained Burn: Fixed the game's Sustained Burn being switched on in place of SEEKER's Enhanced Sustained Burn. The fleet's Enhanced Sustained Burn is used when it has one.
- Sustained Burn: Normal burn out of coronas and slipstream exits turn off whichever Sustained Burn is on.
- Asteroids: No asteroid slow-down while Enhanced Sustained Burn is on. It stops asteroid impacts.

## 0.1.23
- Compatibility: Updated for Starsector 0.98.5a-RC8.

## 0.1.22
- Wormholes: Gate routes also use wormhole termini when the player can use wormholes. Entries are stable termini, exits are their linked termini.
- Wormholes: The transit skips the jump dialog and costs the game's wormhole fuel. The dialog opens when the transponder is off and the exit system has markets.
- Wormholes: Termini in pulsar systems are skipped with "Skip gates in pulsar systems" on.
- Settings: Added "Use wormholes" (on by default).

## 0.1.21
- Gates: Gate routes skip gates, gate beacons and Bifrost gates in star systems with a pulsar beam.
- Gates: A route under way does not transit when its entry or exit gate is in a pulsar system. The course to the target is laid in again.
- Settings: Added "Skip gates in pulsar systems" (on by default).

## 0.1.20
- Coronas and pulsar beams: Added normal burn when a corona, event horizon or pulsar beam holds the fleet for 4 seconds. Sustained Burn is turned off and stays off inside.
- Coronas and pulsar beams: Sustained Burn is turned off at once inside one within 2000 units of the target.
- Coronas and pulsar beams: Added Emergency Burn when the fleet is still held. Only when every ship has the CR it costs.
- Pulsar beams: Transverse Jump comes after normal burn and Emergency Burn.
- Settings: Added "Burn out of coronas and pulsar beams" (on by default).

## 0.1.19
- Pulsar beams: Added Transverse Jump out of a pulsar beam when the fleet flies itself and makes no progress toward the target for 6 seconds. Same fuel and CR cost as a manual jump.
- Pulsar beams: When the target is in the same system, the course is cleared once the fleet is in hyperspace.
- Settings: Added "Transverse Jump out of pulsar beams" (on by default).

## 0.1.18
- Settings: Rewrote the 23 LunaLib setting descriptions in the author's wording. Same facts, numbers and setting names.
- Mod info: Rewrote the launcher description in the author's wording.
- Settings file: Rewrote the 2 comment lines in data/config/better_autopilot.json.
- README: Rewrote the docs in the author's wording. Same facts.

## 0.1.17
- Reverse Polarity: Fixed Reverse Polarity turned on by the mod never being turned off inside a slipstream.
- Reverse Polarity: The limit of 2 paid switches per slipstream also counts switches at the stream's faint edges.
- Storms: No storm slow-down or detour inside a slipstream, also with every slipstream setting off.
- Slipstreams: Fixed a fleet without Reverse Polarity entering a wrong-way slipstream when the target lies past a bend of the stream.
- Slipstreams: "Slipstream least saving" is at least 5 percent.
- Sustained Burn: With a star or black hole as the target, the trip length counts to the stop point outside it.
- Sustained Burn: With "Use Sustained Burn" off, Sustained Burn turned off for a slipstream is not turned back on for the next target.
- Steering: Slipstream crossings, stream entries and detour sides are planned again after the player steers by hand.
- Hazards: The fleet stays at the stop point outside a corona after the course ends there.
- Terrain: A modded terrain that throws errors is skipped. Steering goes on in that location.
- Jump points: Jump points with their own dialog (a market, an objective, a station or the interaction dialog tag) keep it.
- Jump points: The dialog is shown when the game offers no jump in it.
- Jump points: The dialog is kept while the game setting oneClickJumpPoints is on.
- Gates: A dialog at the entry gate that closes without the transit ends the route. The course to the target is laid in.
- Gates: A route taken up from a save without a course lays in the course to its target.
- Gates: Fixed a new course waiting 5 seconds before gate planning after a course was cleared during a transit.
- Bifrost: Gate routes use only gates of active Bifrost sections, as AoTD's destination list does.
- Bifrost: The way to a Bifrost entry gate is steered.
- Memory: The mod no longer holds the last save's sector after quitting to the menu or while another save loads.
- Docs: Removed "crew jump pay". A jump costs fuel only.

## 0.1.16
- Gates: Gate routes can end at a gate beacon, such as a Random Assortment of Things settlement with a Gate Beacon. A beacon is an exit only, as in the gate dialog.
- Targets: A course to a gate beacon is steered, as a course to a gate is.

## 0.1.15
- Forum: Added the forum topic to the README and the Version Checker file.

## 0.1.14
- Name: Renamed from Better Autopilot to Auto-er Pilot. The mod id, settings and saves are unchanged.
- Log: Log lines start with "Auto-er Pilot:".
- Version Checker: Added a version file.

## 0.1.13
- Jump points: Added jumping into and out of star systems without the jump dialog. The dialog still opens when the game warns of hostile fleets at the exit, when it asks about the transponder, when fuel is short, and for wormholes, unstable jump points and jump points with more than one exit.
- Jump points: Fuel and crew jump pay are charged as in the dialog.
- Gates: Added gate routes. A laid-in course goes through two gates when that way is at least 10 percent and one light year shorter. The transit skips the gate dialog and costs the game's fuel.
- Gates: Used once the game offers "Travel through the Gate": the Janus Device works and At the Gates is finished. Only scanned, active gates.
- Bifrost: Added AoTD Bifrost gates to gate routes, with a Bifrost Control Center on a colony. Only gates that are supplied and not cooling down. Same costs and cooldown as a manual Bifrost transit.
- Gates: With hostile fleets near the exit gate, too little fuel or a gate that can not be used, the gate dialog opens and the course to the target is laid in again.
- Gates: A route under way continues after a save load.
- Gates: Laying in the course to the same target again flies direct.
- Gates: Off while the Autopilot With Gates ability is on.
- Settings: Added "Jump without the dialog", "Route through gates", "Use the Bifrost network" and "Gate route least saving (percent)".

## 0.1.12
- Compatibility: Built for Starsector 0.98.5a-RC7.

## 0.1.11
- Errors: Fixed an error outside the route planning ending the game. Any error is caught, logged once and pauses the steering for 5 seconds.
- Pulsar beams: Fixed them being treated as a solid disc as wide as the whole beam. Pulsar beams are not steered around. The neutron star's corona is.
- Hazards: Terrain from other mods with a radius that is not a number or over 20000 units is ignored.
- Hazardous targets: The way to the stop point outside a star or black hole goes around other hazards and stronger fleets. The course is cleared only when it leads to that target.
- Go Dark: The steering keeps working while Go Dark is on. Sensor Burst and Interdiction Pulse hand control back while they run.
- Reverse Polarity: At most 2 paid switches per stay in a slipstream. It is switched back only when the other way does not flow away from the target.
- Reverse Polarity: Turned off after the slipstream also when the mod or its slipstream settings were turned off meanwhile.
- Reverse Polarity: With the player's own Reverse Polarity on and the mod's use of it off, wrong-way streams are judged by the reversed flow.
- Sustained Burn: Not turned on with a stronger hostile fleet within 8 seconds of reach, also when it does not see you yet or fleet steering is off.
- Sustained Burn: Turned off by the game within 3 seconds of being turned on: the next try waits 60 seconds.
- Sustained Burn: Turned off for a slipstream crossing with "Use Sustained Burn" off: turned back on after.
- Sustained Burn: Shift, Ctrl, Alt and Space no longer count as the player turning it off.
- Hostile fleets: Overlapping fleets are not joined into one circle when that circle would hold you or the target.
- Hostile fleets: Small circles (low clearance setting) no longer put the next route point beside or behind the fleet.
- Slipstream drift: The drift correction no longer starts after a jump or after flying out of a stream by hand.
- Settings: "Keep out of wrong-way slipstreams" works with "Use slipstreams" and "Correct drift" both off. A setting that is not a number uses its default. better_autopilot.json is read again on every save load.
- Memory: The mod no longer keeps a slipstream from the previous save after loading another.

## 0.1.10
- Sustained Burn in slipstreams: Turned on while riding a slipstream with its flow, when the fleet is lined up with the flow within 30 degrees, away from the edges, and the trip takes more than 10 seconds. The fleet keeps its speed and rides faster.
- Sustained Burn in slipstreams: Turned off when leaving a slipstream and back on after the drift correction. Not turned on again inside the stream it is leaving.

## 0.1.9
- Sustained Burn: Fixed it never being turned on unless it had been on earlier in the session. It is turned on for trips longer than 2000 units and 11 seconds at the current speed.
- Sustained Burn: Not turned on with a stronger hostile fleet within 8 seconds of reach. Turned off by you: left off until the next target.
- Storms and asteroids: The braking distance with Sustained Burn on uses its braking acceleration.

## 0.1.8
- Slipstreams without Reverse Polarity: Added. A slipstream on the way that does not flow toward the target is kept out of. Target on this side: the fleet goes along its edge. Target across: it lines up and crosses straight across at a gap or the weakest place within 4000 units, with Sustained Burn off. Without the ability, or when it is on cooldown or short of fuel.
- Sustained Burn: Turned off while crossing or leaving such a slipstream, and back on after.
- Reverse Polarity: The mod remembers across saving and loading that it turned Reverse Polarity on, so it still turns it off after the slipstream.

## 0.1.7
- Hazardous targets: Added. A course to a star, a black hole or a point inside a corona or event horizon stops outside it and ends there.
- Targets: Fixed a course to a place (a point in space, "unknown location") being left to the game's autopilot, which flew into the star at that place.

## 0.1.6
- Targets: Steers only on the way to a planet, star, jump point, gate or star system. Stations, fleets and other objects are never steered. Sustained Burn and Reverse Polarity follow the same rule.
- Reverse Polarity inside a slipstream: Turned on at once when the stream flows more than 110 degrees away from the target. Waited for a 10 percent time saving before.
- Reverse Polarity: Also turned on before crossing a slipstream on the way that flows more than 110 degrees away from the target.
- Debug log: Fixed storm slow-downs logged as asteroids in hyperspace.

## 0.1.5
- Reverse Polarity: Added. Turned on before entering a slipstream that flows away from the target when riding it reversed saves time, and off after leaving. Free outside a slipstream.
- Reverse Polarity inside a slipstream: Added. Turned on when a slipstream carries the fleet away from the target and riding it reversed beats leaving. Costs fuel and CR. Skipped when a ship's CR is below the cost.
- Sustained Burn: Turned back on when the game or another ability turned it off and the trip is long enough. Left off when the player turned it off.
- Slipstreams: Reversed riding uses the game's 75 percent speed.
- Storms and asteroids: A slow-down is kept for 1 second after its last trigger. Fixed it flickering on and off after leaving a slipstream.

## 0.1.4
- Asteroids: Slows down inside asteroid belts and fields, starting at braking distance before the edge. On by default. The detour around them is removed.
- Settings: "Avoid asteroid belts and fields" and "Asteroid detour limit" replaced by "Slow down in asteroid belts and fields".

## 0.1.3
- Asteroids: Goes around asteroid belts and fields when the way dips into one and the detour adds at most 25 percent (setting). Otherwise moves slowly through them. On by default.
- Settings: "Slow down in asteroid fields" replaced by "Avoid asteroid belts and fields" and "Asteroid detour limit".
- Routes: Fixed a star inside its own asteroid belt hiding the belt from the route.
- Debug log: Added the obstacles found for each target, with their radius and how close the straight line passes.

## 0.1.2
- Hand-off: Fixed holding Shift (speed up time) stopping the steering. Keys no longer stop it. The game's go-slow key still does, with any key binding.

## 0.1.1
- Steering: Fixed steering not running in game. It stopped after any click and stayed off for the rest of the trip.
- Steering: Also runs when the fleet flies to a clicked planet, station, jump point or fleet. A click on empty space stays manual.
- Hand-off: Mouse control counts only while a button is held, as in the game.
- Debug log: Added the reason when it does not steer and a status line every 10 seconds.

## 0.1.0
- Storms: Added. Moves slowly inside and ahead of storming or signaling cells.
- Storm detour: Added. Goes around a storm when the detour adds at most the set share of the leg (default 15 percent).
- Slipstream use: Added. Enters slipstreams that flow toward the target and save time; leaves at the point that gives the shortest trip.
- Slipstream drift: Added. Cancels the sideways speed after leaving a slipstream.
- Hazards: Added. Steers around star coronas, black hole event horizons, pulsar beams and stars.
- Hostile fleets: Added. Steers around visible hostile fleets that see the player and are stronger (strength margin setting, default 1.0).
- Asteroids: Added, off by default. Moves slowly in asteroid belts and fields.
- Settings: LunaLib menu, or `data/config/better_autopilot.json` without LunaLib.
- Log: Debug log setting writes steering changes to `starsector.log`.
