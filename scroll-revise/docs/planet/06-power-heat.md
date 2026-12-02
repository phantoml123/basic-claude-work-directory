# 6. Power and heat

## What it's for

Power is where the light is (or where the fuel is), and it's needed where the work is. On the Moon those are often
different places, and the night lasts two weeks. Getting power to the right place at the right time is one of the
main planning problems on every world.

## Each outpost has its own grid

- An outpost's buildings share one **grid**: everything it generates and stores, against everything it uses.
- The current game's power rules carry over per outpost:
  - power is a rate ("+5/s");
  - batteries fill with the spare;
  - when there isn't enough, the lowest-priority buildings switch off first (mark important ones as priority);
  - the energy bar shows stored against total, with ▲ charging and ▼ draining.
- Outposts are **separate** until you connect them (power lines and beams, below).

## Making power

| Source | Gives | Good for | Catch |
|---|---|---|---|
| **Solar Tower** | Vertical panels turning to follow a low Sun | Polar rims, lit most of the time | Only where it's lit; dark when the rim is shadowed |
| **Solar Field** | Tilting panels | Low latitudes, by day | Nothing during the 14-day night |
| **Fuel Cell Plant** | Hydrogen + oxygen → power + water | Getting through the night | Burns fuel you could launch with |
| **Fission Reactor** | Steady power, day and night | Any outpost | Needs thorium, radiators, a berm and a clear ring around it |
| **Fusion Reactor** | Big steady power (late) | The great projects | Needs helium-3 |
| **Power beams** | Power from another world or a distant outpost (the current transmitter and receiver) | Long distances | Losses; needs line of sight |

### Where the Sun shines

- **At the poles**, the Sun circles near the horizon all month. A spot's light depends on the terrain around it,
  from the real polar sunlight maps: rims can be lit 80 to 90% of the time, floors never. A solar tower's card shows
  its spot's share of light, and a forecast bar of when it will be shadowed in the coming hours.
- **At low latitudes**, about 14 days of sun then 14 of night (in the game, a few hours of play each; see
  document 15). Solar fields do well by day and nothing at night.
- **Seasons** at the poles are small on the Moon (a 1.5° tilt), but they shift which rims are lit over a long
  game.

## Getting through the night

A low-latitude outpost has to plan for it, and each way of doing so has its own cost:

1. **Batteries:** heavy, and they need daytime spare power to fill.
2. **Fuel cells:** burn hydrogen and oxygen, so they need a fuel supply (and give water back).
3. **A reactor:** steady, but needs thorium and takes space.
4. **A power line** from a polar rim that's lit right now (below).
5. **Night mode:** put non-essential buildings on low priority so they pause at dusk.

The status strip counts down to dusk and dawn at the outpost you're looking at, as it does now.

## Moving power between outposts

- **Power lines** run between outposts on pylons, following the terrain like roads (document 7). They carry up to a
  set amount and lose a little per 100 km (about 4%). A pylon line from a lit polar rim to a dark crater floor is
  the classic first link: power for the ice mine.
- **Beams** carry power over longer distances or between worlds: the current transmitters and receivers, needing
  line of sight. Mercury's Helios Array extends their reach (document 9).
- On the **Power and light** layer, lines glow with the power they carry, and outposts show green, amber or red for
  their balance.

## Heat

Every machine that uses power makes heat, and in a vacuum heat only leaves by radiating it.

- **Radiator Arrays** shed heat. Reactors, fuel plants (liquefying hydrogen) and smelters need them, sized to their
  heat. The building card shows heat made against heat shed.
- Radiators work better **in shadow or at night**. On the Moon's day side they lose a quarter of their capacity, and
  on Mercury's day side they barely work at all (document 9).
- Too hot means a building slows down, then wears faster, as with Mercury's heat rule now.
- On the Moon heat is a light constraint; on Mercury it's the main one.

## Why it's interesting

- The best power and the best resources are often in different places, so links are worth building.
- The night is predictable, so it's a planning problem rather than a surprise.
- Each power source has its own catch, so the right mix differs by outpost.

## On screen

- The **status strip** and **energy bar** as now, for the outpost you're looking at.
- The **Power and light** layer:
  - sunlight shading on the terrain (lit share at the poles, day and night elsewhere);
  - power lines glowing;
  - outposts' balance as coloured lights.
- A solar building's card has its lit-share figure and the shadow forecast.

## Ties to the other parts

- Sunlight comes from the real terrain: document 1. Thorium and helium-3: documents 3 and 4.
- Power lines are built like routes: document 7. Mercury's heat and Mars's dust: document 9.
- Solar storms and dust storms: document 11.
