# Create: Construction Site

An addon for [Create](https://github.com/Creators-of-Create/Create) and [Create Aeronautics](https://github.com/Creators-of-Aeronautics/Simulated-Project) that brings construction work to your machines. You build the excavator, bulldozer, dump truck or crane yourself; the tools from this mod make it dig, push, carry, tip and lift real blocks in the world, on Create's contraptions and on physics vehicles.

Everything can be crafted in survival. Blocks with a Ponder scene explain themselves: hold W over the item (a painted one opens the bare block's scenes).

## What is in it

### Earthmoving tools

Work on Create's contraptions (bearings, pistons, carts, trains) and on Create Aeronautics vehicles.

**Excavator Bucket**
- Digs shovel-type blocks (dirt, sand, gravel, clay, snow and so on) when a machine pushes its open side into them. Which blocks count is the block tag `create_construction_site:bucket_diggable`, so data packs can change it.
- Keeps every dug block exactly as it was and holds one block per bucket block.
- Bucket blocks placed together join into one bigger bucket. Height and depth are each 1 to 3 blocks on their own (up to 10 with the `bucketMaxSize` config), and the bigger of the two sets how wide it may get: up to twice it plus one, at most 10. Placing a bucket on any side of a bucket adds the whole row there.
- Tip it to empty it; the fuller it is, the less you have to tip it. Dumped material falls, lands as blocks and forms a heap.
- Takes Create Aeronautics ropes at its teeth, so a machine can tow and lift.
- Create's wrench makes it a door bucket: with a redstone signal releasing its latch and tipped back, its back swings open like a Dump Body's tailgate and the load comes out behind it.

**Bulldozer Blade**
- Pushes loose material along as a pile and fills holes on the way; when the pile is full, the rest goes off its end.
- Leaves the pile behind when the machine backs away.
- Blade blocks placed together join into one bigger blade.
- Create's wrench moves the arms on its back to the middle or the ends, or hides them.

**Dump Body**
- Catches material that falls in and holds it, one block per Dump Body block.
- Tilt it to empty it over its lowest open side. Create's wrench opens and closes each side.
- Placing one on another adds a whole layer at once.

All three: Create's wrench while sneaking picks up a whole slice (on a bucket, the outer row on the side you click), Create's goggles show what is inside, and dye paints them (wash them bare in a water cauldron or with a fan).

### Colours and copycats

- Everything that can be painted comes in the 16 vanilla colours. With [Dye Depot](https://modrinth.com/mod/dye-depot) installed, it also comes in Dye Depot's 16.
- The creative tab shows only the bare version, with a small white plus. Right-click it to pick a colour from a palette (the mouse button can be changed in the client config).
- Every tool that comes in colours also has a **copycat version**: right-click it with a block, and its brass parts take that block's look. One block is enough for a whole joined tool; Create's wrench takes the look off and gives the block back. Craft it from the bare tool and a Zinc Ingot (four tools need only one).

### Crane

**Telescopic Boom** (Double and Triple)
- Boom blocks in a row join into one boom, up to 12 long; four side by side make a 2 × 2 boom, up to 20 long.
- Extends out of itself like a Mechanical Piston: the Double to twice its length, the Triple to three times, one stage after the other. It is driven by rotation into its back; redstone on the rearmost block passes the rotation through to the tip instead, like a Clutch.
- Pushes what is in front of it and pulls back what sticks to its tip, like a Sticky Mechanical Piston. The moving sections are solid, and blocks glued to them ride along.
- On a 2 × 2 boom the wrench moves the shaft; placing a boom on its end adds a whole slice, and the wrench while sneaking takes one off.
- Bare and in 16 colours.

**Release Hook**, **Crane Hook** and **Lifting Eye**
- A hook hangs on a Create Aeronautics rope (from a Rope Winch, for example), built into its own small physics body with a weight block or two. It also works fixed straight to a Gantry or another moving Create contraption (it then listens to its Redstone Link channel, or to redstone moving along right next to it, such as a Redstone Block), or as a plain block, for example under a frame.
- Put Lifting Eyes on a load before assembling it. While a hook gets a redstone signal, it catches an eye that comes within a block of it; when the signal goes off, it lets go and the load drops.
- **Release Hook:** a bolt shoots through the ring and a red lamp shows it is locked. The load swings only about the bolt, like a door on its hinge, and turns itself into line.
- **Crane Hook:** the classic hook with a latch. The load hangs from one point, swings any way and turns freely, and the hook turns with it under its swivel.
- Each hook has its own Redstone Link channel: right-click the two slots in the recess of its cheek with items, as on a Redstone Link, and a link on the same channel in the cab lets the operator catch and release from the seat. Redstone right next to the hook (a lever on its body) works too. Create's goggles show whether a hook is holding a load.
- A rope is tied to the bar in the hook's top with a Rope Coupling; a knot shows there while it is tied.
- Both hooks come bare and in 16 colours (only the brass hook block is painted).

### Hydraulic Cylinder

- Place two **Cylinder Mounts** and link them with a **Hydraulic Cylinder**; the cylinder is drawn between their pins. The wrench turns a mount's pin by 90 degrees.
- An empty hand on a mount opens its settings: decorative or driven, tube length, speed and redstone direction.
- Bare and in 16 colours (only the brass collars are painted).
- **Driven**: redstone at the barrel's mount sets the length, 0 fully in and 15 fully out. The cylinder pushes the parts its mounts sit on with their real weight and holds hard end stops, so it can raise a boom or tip a bucket arm.

### Operator Console

A control desk for vehicles, a brass casing with a dark steel deck: a cross of four buttons, four bonus buttons and five levers. Bare and in 16 colours.
- Every control has its own Redstone Link frequency (two items each, set in the console's window). Buttons send 15 while held; levers send 0 to 15 and stay where you leave them, so a lever position becomes a cylinder position.
- Right-click to take control: your keys work the console (by default W A S D, Space Q E C, and R/F, T/G, Y/H, U/J, I/K for the levers; all of them are in Controls under "Create: Construction Site"). Sneak to leave. Scrolling on a lever moves it one step.

### Site barriers and building blocks

- **Traffic Cone** (stacks as high as you like), **Warning Flasher** and **Warning Beacon** (on any block or on top of a cone), **Delineator Post**, **Barrier Board** (joins into long barriers) and **Site Fence** (two blocks tall, connects like iron bars, takes a coloured tarp from a carpet).
- Metal building blocks: Brass Plating in 16 colours, Dark Steel and Polished Iron Plating, Tread Plate, Grating, Hazard Stripes, Hazard Plate and Corrugated Brass Sheet, several with slabs and stairs.

## Requirements

| | Version | |
| --- | --- | --- |
| Minecraft | 1.21.1 | required |
| NeoForge | any 1.21.1 version (21.1.x) | required |
| Create | 6.0.10 or newer | required |
| Create Aeronautics (with Simulated and Sable) | 1.3.0 or newer | required |
| Dye Depot | any 1.21.1 version | optional, adds 16 paint colours |

## Building from source

```
gradlew build
```

The jar is written to `build/libs`. To start a test game with all dependencies, run `gradlew runClient`.

## Licence

MIT, see [LICENSE](LICENSE).

The mod depends on Create, Create Aeronautics and Sable, but contains none of their code or assets.
