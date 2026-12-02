# 7. Logistics

## What it's for

Each outpost has its own store and grid, so everything one outpost needs from another has to be carried there.
Logistics is where the colony becomes a network: you choose how outposts are linked, what moves where, and how to
keep it flowing as the colony grows. It's the system that makes **where** you build matter.

## The network

- **Outposts are the stops; routes are the links.** Materials travel along links, through other outposts if
  needed (an outpost in the middle becomes a depot).
- What moves is decided by **orders** (below), and the network finds the way. You don't drive the trucks, but you
  build the links, buy the vehicles and set the orders, and the limits are real.

## Kinds of link

| Link | Built from | Carries | Capacity | Terrain | Range | Running cost |
|---|---|---|---|---|---|---|
| **Road** | Bricks per km (a little metal) | Any class, in the right truck | Trucks you buy × load ÷ round trip | Up to 15° slopes | Any, but slow | Truck power (charging) |
| **Rail** | Bricks + metal per km, more on cuttings and bridges | Any class, in the right wagons | Trains you buy: high | Up to 3°: winds round hills, or needs cuttings | Any | Power |
| **Pipeline** | Metal per km, pump stations every ~100 km | Liquids and gases only | Fixed per pipe size; flows constantly | Up to 20° | Any | Pump power |
| **Power line** | Metal per km, pylons | Power (document 6) | Set per line | Up to 25° | Any | Losses per 100 km |
| **Hopper link** | A Hopper Port at each end | Any class, in pods | Hoppers you buy × payload ÷ turnaround | Ignores terrain | Anywhere on the world | **Rocket fuel per trip**, more for longer hops |
| *Later* | Mass driver to orbit, cable car over a canyon, tether | | | | | |

The trade-offs:

- **Roads** are cheap and quick to lay but slow.
- **Rail** costs a lot and needs gentle ground, but carries the most.
- **Pipelines** suit water and gases and need nothing to drive them but pumps.
- **Hoppers** go anywhere at once but burn fuel, so long hops are a luxury unless fuel is plentiful.

Speeds are sped up, like satellite passes, so trips take minutes, not days. They keep their order: trucks slow,
trains quicker, hoppers fastest.

## Building a link

1. Pick the link type in the build tray's Logistics tab, then **drag from one outpost to another** on the globe.
2. The game finds a path that respects the link's slope limit and shows it on the terrain, with:
   - its length;
   - its cost;
   - its build time;
   - its steepest part.
3. **Shape it** by dragging the line to add waypoints, e.g. through a pass instead of round a crater. For rail,
   choose a **cutting** or **bridge** across a steep bit (more bricks and metal) or a detour (longer).
4. Confirm, and a **construction crawler** builds it from one end, using bricks and metal delivered along it. You
   can see the line extend across the ground.

The first link from your first outpost is usually a short road or power line. The first long link is usually a
hopper link (quick to set up, fuel-hungry), replaced later by rail.

## Vehicles

- **Trucks** come in three kinds:
  - tippers for bulk;
  - tankers for liquids and cryogenics;
  - container carriers.

  They're bought at a **Truck Depot** and assigned to a road.
- **Trains** have a locomotive plus wagons of the right kinds, bought at a **Rail Terminal**.
- **Hoppers** are bought at a **Hopper Port**. Each carries a pod, and the pod's kind is set per trip.
- You choose **how many** vehicles work each link (a slider on the link's card); the card shows the capacity that
  gives against what's being asked of it.
- Vehicles are visible:
  - trucks kick up dust along roads;
  - trains run their lines;
  - hoppers arc between ports with a burn at each end.

  At night their lights trace the network.

## Orders: telling the network what to move

A few simple rules on an outpost's card, built from icons:

| Order | Means |
|---|---|
| **Keep stocked** | "Keep at least 300 metal here": the network fetches from wherever has spare |
| **Send out** | "Send all ice from here to the Ice Plant outpost" |
| **One delivery** | "Bring 120 components here once" (for a big build) |
| **Supply construction** (switch) | Anything being built here is supplied automatically |

- Each order has a **priority** (high, normal, low). When capacity runs short, high goes first.
- Sources keep a **reserve** of what they need themselves (like refineries now), unless you say otherwise.
- An outpost with **nothing to do** in an order shows nothing on screen. Only problems show.

## Bottlenecks and trouble

- Every link has a **load**: the share of its capacity in use. On the **Network** layer links are drawn thicker as
  they get busier, amber when nearly full and red when orders are waiting. Tap a red link and it says why: not
  enough trucks, the line's full, no fuel for hoppers, or the destination's store is full.
- Links **wear** with use and can be **cut**:
  - an impact gouging a road;
  - a moonquake cracking a rail bed;
  - a dust storm burying a line.

  Repair drones from a Maintenance Depot fix them (document 8). A network with a second path keeps going while one
  is cut.
- **Comms:** an outpost needs a radio link to the rest of the network to take new orders and construction. Hills
  and the horizon block radio, so far outposts need **Relay Towers** on high ground, or a satellite. A far-side
  outpost on the Moon needs one (it never sees the near side).

## Why it's interesting

- Where you put outposts decides how hard and expensive the links are.
- Every link type has a real catch, so the network evolves: hopper first, then rail; road to start, pipeline when the
  water flow is big.
- Bottlenecks are visible and fixable, with more trucks, a second line or a depot in between, which makes satisfying
  problems.
- A network you built yourself, with trains and lights running across a real Moon, is the payoff for all the
  planning.

## On screen

- **Network layer:** outposts as nodes with their role icons, links drawn on the terrain at their load, vehicles
  moving, and material icons travelling the busy links.
- **Link card** (tap a link):
  - its kind, length and load bar;
  - the vehicles slider;
  - what's moving now (material icons);
  - wear;
  - and if red, the reason.
- **Orders** on an outpost's card: a short list of rule chips ("Keep ≥ 300 [metal icon]"), each editable with two
  taps.
- Building a link: drag between outposts; the path and its figures appear; drag the line to reshape; confirm.

## Ties to the other parts

- Slope and line of sight from the terrain: document 1. Storage classes and vehicles: document 4.
- Power lines: document 6. Outposts, drones and repairs: document 8. Impacts, quakes and dust: document 11.
- Spaceports and cargo between worlds: document 12.
