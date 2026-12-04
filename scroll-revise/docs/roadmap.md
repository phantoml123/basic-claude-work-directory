# ScrollRevise: the plan for the whole game

This is the full plan for the game, so nothing decided along the way gets lost. Version 1 is built: the Moon,
Mercury, Venus, Mars and the Relay Network, then free play. Everything below that is still to build is marked
**planned**. Ceres and Callisto already have their rules written in `Worlds.kt` (marked `comingSoon`), and the
others are outlines.

## Rules the design keeps

These came from the player and hold for every world and project:

- **Revision drives everything.** Research (Bits for Computer Science, Sparks for Physics, Proofs for Maths) only
  comes from answering cards. You get no rewards for guessing and there's no reading timer.
- **One subject per subject world**, and never the same subject on two worlds in a row. Each subject world's
  buildings and tree cost only its own research. The other subjects keep earning on the finished worlds' network
  research, so all three stay balanced over the whole game. The Moon, Callisto and Pluto use every subject.
- **Each world has its own limits** that make it play differently (heat, lift, power, boil-off...). The harder
  worlds can really lose buildings: through wear, lack of power, or unpaid upkeep. The Moon is gentle.
- **Trade is optional.** It's often worth using but never required, and it keeps a passive difficulty. Transfer
  windows shut while the Sun is between two worlds, and distance costs fuel, flight time, boil-off and beam
  losses. A world still has to stand on its own.
- **No automation that plays for you,** and no idle play: time on the bases only passes while the game is open, so
  nothing is made while you're away. Relays and projects give you new things to do, not things done for you.
- **System megastructures do something.** Each one is an action or ability, not just a percentage. A planet's own
  great project can stay a plain bonus.
- **Weather and events give you something to do.** Each later world brings its own event, and that event has a
  countermeasure you can set up in time. The Weather Relay warns you before each one.
- **Look:** stylised 3D in a Starbirds-like style, with no people and no layout puzzles. The UI is a techy
  console: dark glass, cut corners, thin cyan lines. Questions are never more than 4 marks.

## The order of play

| # | World | Subject | Opens after | Status |
|---|---|---|---|---|
| 1 | The Moon | all | start | built |
| 2 | Mercury | Physics | Moon's Mass Driver | built |
| 3 | Venus | Maths | Mercury's Helios Array | built |
| 4 | Mars | Computer Science | Venus's Sky Foundry | built |
| ★ | Relay Network (system) | one relay per subject | Moon's Mass Driver (built alongside Mercury, Venus and Mars) | built |
| 5 | Ceres | Maths | Olympus Data Core | planned (rules written) |
| 6 | Callisto, by Jupiter | all | Ceres's Orbital Shipyard | planned (rules written) |
| ★ | Dyson Swarm (system) | all | Callisto's Ring Station | planned |
| 7 | Europa | Physics | Callisto's Ring Station | planned |
| 8 | Io | Computer Science | Europa's Ocean Habitat | planned |
| 9 | Titan | Maths | Io's Flux Tube Station | planned |
| 10 | Enceladus | Physics | Titan's Methane Refinery | planned |
| ★ | Fusion Torch Fleet (system) | all | Europa + Titan projects | planned |
| 11 | Triton | Computer Science | Enceladus's Plume Observatory | planned |
| 12 | Pluto | all | Triton's Cryo Depot | planned |
| ★ | Interstellar Starship (finale) | all | every world's project | planned |

The subject order (M, all, P, CS, M, P, CS, all) never repeats a subject back to back. The target is about 35 to 45
hours of revision per world, around 600 hours in all. The balance simulator (`BalanceSim`) has to be extended to
each new world as it's built (see `docs/balance.md`).

## The worlds still to come

### 5. Ceres (Maths): ice that boils away, and meteor showers

- **Limits:**
  - **Boil-off.** Ice, water and fuel left in the open halve every 5 minutes. Cryo Vaults keep a set amount safe.
  - **Meteor showers.** A rock that gets through knocks a building out until it's repaired. Point Defence turrets
    each have their own chance of stopping a rock, and the chances combine. Rocks they shoot down scatter metal.
- **Its event: meteor showers** (the asteroid impacts planned for Ceres). The Weather Relay warns before each
  shower. Countermeasures:
  - put the Point Defence turrets on priority power;
  - call the drones home;
  - get ice and fuel into the vaults.
- **Asteroids:** Ceres is in the belt and its gravity is low, so it's the cheapest place to send mining rockets
  from: most asteroids pass close by.
- **Buildings:**
  - Solar Concentrators (mirrors for dim light)
  - Fission Reactors
  - Cryo Vaults
  - Point Defence
  - Observatory (it finds a metal-rich asteroid for the drones)
- **Gift to the network:** ships. Low gravity makes it the place to build big ones.
- **Great project:** the Orbital Shipyard. Finishing it opens Callisto.

### 6. Callisto, by Jupiter (every subject): far from the Sun

- **Limits:**
  - Sunlight is useless out here.
  - Wear is harsh.
  - Power comes from fission, from fusion (helium-3 skimmed from Jupiter's clouds by drone), and later from the Io
    flux tube.
- **Its event (planned): Jovian radiation storms.** Jupiter's magnetosphere flares now and then, wearing exposed
  machinery hard. Countermeasure: power down and shutter the most exposed buildings in time.
- **Buildings:**
  - Fusion Reactors
  - Flux Tube Tap
  - Observatory (it finds the helium-3 clouds and Europa's water)
- **Great project:** the Jovian Ring Station. Finishing it opens the Dyson Swarm and Europa.

### 7. Europa (Physics): radiation, and an ocean under the ice

- **Limits:**
  - **Radiation** wears out unshielded buildings.
  - You drill a borehole down through the ice shell, stage by stage, to reach the ocean.
- **Its event (planned): ice quakes.** The shell cracks along fault lines, with warning. Buildings on a cracking
  line are damaged unless braced in time.
- **Gift to the network:** deuterium from the ocean. Fusion reactors everywhere make more, and it fuels the Fusion
  Torch Fleet.
- **Great project:** the Ocean Habitat.

### 8. Io (Computer Science): volcanoes, and the Io flux tube

- **Limits:** volcanoes. Lava fields move between eruptions, and anything left on an active field is lost.
- **Its event: eruptions.** A field becomes active, with warning. The Weather Relay warns earlier still.
  Countermeasure: move or empty buildings off the field in time. Moving buildings is already in the game.
- **Gift to the network:** the Io flux tube, huge electric power for the Jupiter worlds.
- **Great project:** the Flux Tube Station.

### 9. Titan (Maths): −180 °C, and lakes of methane

- **Limits:**
  - **Cold.** Buildings need heating power, the reverse of Mercury.
  - The thick air lets drones fly twice as far.
- **Its event (planned): methane rain.** Rainstorms fill the low ground with methane, flooding low tiles. Raise or
  drain them in time. The rain can also be collected.
- **Gift to the network:** methane, which makes cheap rocket fuel, so every launch burns less.
- **Great project:** the Methane Refinery.

### 10. Enceladus (Physics): the geysers of the tiger stripes

- **Limits:**
  - Plume catchers only collect while the geysers erupt, so you plan around their rhythm.
  - Ice builds up on nearby buildings.
- **Its event: big eruptions.** Countermeasure: open the plume catchers in time to make the most of them, and
  clear the frost after.
- **Gift to the network:**
  - pure ice and organics, which are water for the outer worlds;
  - a research boost from life-detection labs.
- **Great project:** the Plume Observatory.

### 11. Triton (Computer Science): a long, fading Neptune season

- **Limits:** the season fades over your stay, so sunlight steadily declines. Plan for the power you'll have, not
  the power you have now.
- **Its event: nitrogen geysers.** They blow at random and blanket buildings with frost. With a warning you can
  shutter them.
- **Gift to the network:** nitrogen, for the starship's propellant and air.
- **Great project:** the Cryo Depot.

### 12. Pluto (every subject): the edge of the Solar System

- **Limits:**
  - Darkness: 1/1600 of Earth's sunlight, so no solar at all.
  - Distance: cargo is very slow.
- **Its event (planned): deep cold snaps.** Nitrogen ice freezes onto everything. Countermeasure: heat reserves
  stored ahead of time.
- **Gift to the network:** the launch site for the finale.

## System megastructures

Each one is built in stages from the Moon's Mass Driver, and each one *does* something.

### Relay Network (built)

The Relay Network is three relays, launched from the Moon's Mass Driver as soon as it's finished, one after another
in a set order. Each needs a lot of materials, including one other world's rare material, and is paid in that world's
subject, so each goes up some time after you reach that world:

| Relay | Subject | Needs | Its job |
|---|---|---|---|
| **Asteroid Tracker** | Physics | silicon (Mercury) | Spots asteroids passing through. Any world with a free rocket can send one; when it gets there you mine the asteroid with three right answers in its subject (each lands a charge; all three in blow it apart). One wrong and it escapes. Its kind (Mathsteroid, Physicoid, Computoid) is hidden until the rocket arrives. Inside: commons, sometimes a rare, and a little of its kind's epic. |
| **Transfer Relay** | Maths | carbon (Venus) | Sits high above the Sun, where it can see every world. A route or beam can go by way of it when the Sun is in the way. It pays for both legs: fuel, flight time, boil-off and beam losses. Each world's distance to it depends on its orbit, and going by the relay is always at least a step longer than going direct. |
| **Weather Relay** | Computer Science | argon (Mars) | Warns before each Mars dust storm, which comes at irregular times, and later worlds' events too. A storm front damages drones caught out and scours open Solar Arrays, so fold the arrays and call the drones home in time. |

Each relay has one upgrade, each with a different epic: the Tracker (Quantium) shows asteroid kinds early and spots
them twice as often; the Transfer Relay (Axiomite) removes the extra step; the Weather Relay (Logicite) warns twice
as early.

### Materials and rarity

- **Common** (grey): regolith, metal, ice, water, rocket fuel, helium-3.
- **Rare** (yellow): each subject world's own material: silicon (Mercury), carbon (Venus), argon (Mars).
- **Epic** (purple): Axiomite (Maths), Quantium (Physics), Logicite (Computer Science). Only found in asteroids, a few
  at a time, kept per base and shipped like anything else. They pay for every building's **final level** (each with
  its own strong ability), the relay upgrades and, later, the Dyson Swarm's upgrade (all three). Later worlds'
  megastructures should each have an epic upgrade too.

### Dyson Swarm (planned, after Callisto)

The Dyson Swarm is a **beamer**: a swarm of collectors round the Sun that beams its power to the world you aim it
at. You can re-aim it whenever you like, and each stage makes the beam stronger. A later stage might split the
beam between two worlds. Its upgrade takes all three epics (Axiomite, Quantium and Logicite).

### Fusion Torch Fleet (planned, needs Europa's deuterium and Titan's methane)

Fast ships you send yourself. An express run carries a load between any two worlds in a fraction of the usual
time. The fleet is small, so you choose where it goes.

### Interstellar Starship (the finale)

The starship needs one part from every world:
- the Moon's hull
- Mercury's sail lasers
- Venus's carbon frame
- the Mars AI core
- built in Ceres's shipyard
- Europa's deuterium
- Io's power
- Titan's fuel
- Enceladus's life support
- Triton's nitrogen

It launches from Pluto, and launching it ends the story.

## Still to decide

- Callisto's, Europa's, Titan's and Pluto's events above are suggestions. Confirm each one when its world is built.
- Whether the Dyson Swarm's last stage can split its beam.
- How many ships the Fusion Torch Fleet has, and what an express run costs.
- The Asteroid Tracker might later spot rarer asteroids with other materials (helium-3, say) once the outer worlds
  exist, and Ceres-launched rockets could get there faster.
