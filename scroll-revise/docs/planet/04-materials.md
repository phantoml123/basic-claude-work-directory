# 4. Materials

## What it's for

Materials are what the bases are about: dug up, refined, stored, carried and built with. With many outposts they
need to be **easy to read** and **feel real**. The plan: few enough materials that each one matters; each with a
clear look and a physical form you can see in the world; and on screen, only what's relevant to where you're looking,
as icons, never as a wall of text.

## The materials

The current game's materials stay, with their rarities (grey common, yellow rare, purple epic). The planet version
adds a few so the chains are real and the logistics interesting. These are the Moon's; each world adds its own
(document 9).

| Material | Kind | Stored as | Comes from | Used for |
|---|---|---|---|---|
| **Regolith** | Raw | Bulk heap | Anywhere (excavators) | Bricks, helium-3 processing, shielding berms |
| **Ilmenite ore** *(new)* | Raw | Bulk heap | Ilmenite deposits | Smelting into metal, oxygen and titanium |
| **Ice** | Raw | Bulk, cold bins | Ice deposits | Water |
| **Water** | Refined | Liquid tank | Ice (melting and filtering) | Hydrogen and oxygen, cooling |
| **Oxygen** *(new)* | Refined | Gas or cryogenic tank | Smelting ilmenite (a by-product), splitting water | Rocket fuel (most of its mass), fuel cells |
| **Hydrogen** *(new)* | Refined | Cryogenic tank (boils off) | Splitting water | Rocket fuel, smelting (as the reducer, mostly recycled) |
| **Metal** | Refined | Bulk: stacked ingots | Smelting | Almost everything you build |
| **Bricks** *(new)* | Product | Bulk: stacked blocks | Sintering regolith | Foundations, roads and rail beds, blast walls, berms |
| **Components** | Product | Containers | Assemblers (metal) | Level 2 and up, advanced buildings, vehicles |
| **Rocket fuel** | Product | Cryogenic tank (boils off) | Liquefying hydrogen and oxygen | Hoppers, rockets, launches |
| **Helium-3** | Refined | Gas cylinders | Heating mature mare regolith | Fusion |
| **Thorium** *(new)* | Refined, rare | Shielded vault | KREEP ore | Fission reactors |
| **Titanium** | Rare | Vault | Rich ilmenite, refined further | Level 3 of extraction, storage, logistics |
| **Platinum** | Rare | Vault | Platinum-group ore from an old asteroid | Level 3 of refineries and special buildings |
| **Lithium** | Rare | Vault | Not on the Moon: traded in (document 12) | Level 3 of power |
| **Axiomite, Quantium, Logicite** | Epic | Vault | Asteroids | Final levels |

That's about fifteen on the Moon, and you meet them a few at a time:

1. regolith, ice and metal at the start;
2. oxygen, hydrogen and fuel when you make fuel;
3. bricks and components as you expand;
4. the rares and helium-3 later.

### Real chains, simply done

- **Ilmenite + hydrogen → metal (iron) + oxygen + titanium-rich slag**, with the hydrogen mostly coming back. This
  is how lunar oxygen is really planned to be made.
- **Ice → water → hydrogen + oxygen** (splitting water uses a lot of power).
- **Hydrogen + oxygen → rocket fuel.** Rocket fuel is mostly oxygen by mass, so a smelter's spare oxygen plus a
  little hydrogen from ice makes fuel. Linking an ore outpost and an ice outpost pays off.
- **Regolith → bricks** (sintered with heat: lots of power, no other inputs). Bricks are what roads, rail beds and
  foundations are made of, so expanding needs a steady supply of something you make anywhere.

## Storage: what kind of tank or heap

Each material has a **storage class**, and an outpost stores each class in its own kind of building. Capacity is
per class, not per material, so you choose what a site keeps.

| Class | Materials | Building | Looks like |
|---|---|---|---|
| **Bulk** | Regolith, ores, ice (cold bins), metal ingots, bricks | Stockyard (open heaps and bays), silos | Heaps that grow and shrink, stacked ingots and blocks |
| **Liquid** | Water | Tank farm | Tanks with glowing level gauges |
| **Gas and cryogenic** | Oxygen, hydrogen, rocket fuel, helium-3 | Pressure spheres and insulated cryo tanks | Frosted tanks, venting when full |
| **Containers** | Components | Warehouse | Stacks of containers that grow |
| **Vault** | Rares, epics, thorium | Vault | A low, armoured building with lit slots |

- **Boil-off:** hydrogen and rocket fuel slowly boil away unless the tank has **cryocoolers** (power). In a
  permanently shadowed crater (−230 °C) they barely boil off at all, a real reason to keep a fuel depot in the dark.
- Each class's vehicles and route cars are different too (tippers for bulk, tankers, container carriers;
  pipelines for liquids and gases), so a route has to suit what it carries (document 7).

## Seeing materials in the world

Immersion comes first. You should be able to tell how a base is doing by looking at it:

- Heaps in the stockyard grow as the excavators work, and shrink when trucks take loads away.
- Tank gauges glow along their length to show how full they are. Full tanks vent a little puff, and empty ones go
  dark.
- Containers stack up outside the warehouse.
- Trucks and trains carry visible loads: ore in tippers, frosted tankers, container flats. Hoppers carry pods
  marked with the material's colour.
- On the **Network** layer (document 1), routes are drawn in the colour of what they're carrying, with small
  material icons moving along them.

## Seeing materials on screen

The rules:

1. **Never a text list of materials under an outpost's name.** On the globe, an outpost's marker shows only its
   **role icons** (what it makes, e.g. ice and fuel) and one status light (fine, needs attention, in trouble).
2. **The materials bar** (as in the current game) shows the outpost you're looking at, named on its left. It shows
   only the materials that outpost holds or uses, as icons with an amount and a ▲/▼ trend, grouped by storage class
   with thin dividers. A material whose storage is full turns amber. It scrolls sideways if there are many, and is
   empty with a hint ("tap an outpost") when you're in orbit with nothing selected.
3. **Tap a material** for a small card:
   - amount against its storage class's space;
   - where it comes from and where it goes, as a tiny flow picture (icons of the buildings and routes feeding it
     on the left, and those using it on the right, with arrow thickness for the rate);
   - a ★ to add it to the saving list.
4. **The world-wide view** (an outpost-by-outpost grid of all materials) exists for planning, behind one button in
   the **Network** layer. It's never on screen by default.
5. Every material keeps a **3D icon** in the current game's style, with its rarity colour behind it.

## Ties to the other parts

- Where each raw material comes from: document 3.
- The buildings that make and store them: document 5.
- Moving them, and which vehicles carry which class: document 7.
- Other worlds' materials: document 9. Trading materials between worlds: document 12.
- How the bar and cards look: document 13.
