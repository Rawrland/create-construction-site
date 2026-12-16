# Changelog

## 0.3.1

### Fixes
- The "Sizes and the Wrench" Ponder scene of the Excavator Bucket now only gives the default bucket sizes, and says plainly that a higher or deeper bucket can get wider.

## 0.3.0 — Quality of Life

### New
- **Creative colour picker:** the creative tab now only shows the bare tools and plating; a small white plus marks the ones that come in colours. Right-click one to pick it in any of its 16 colours from a small palette; it closes when the mouse leaves it.
  - Click for one, Shift-click or middle-click for a full stack, or press 1–9 to put a full stack into the hotbar.
  - JEI, EMI and Ponder see the colour under the mouse, so recipes (R), uses (U), bookmarks and W work right in the palette.
  - The mouse button can be changed in the client config (right, left or middle). The colours can still be found through the creative search.
- **Door bucket:** the Wrench now switches an Excavator Bucket between the normal bucket and a square door bucket, like a mining shovel's dipper. While one of its blocks gets a redstone signal (a Redstone Link next to it works on vehicles; on Create's own contraptions, a block of redstone moving with it, or a signal in the world where the bucket is), its latch is released: tip it back and its door swings open like a Dump Body's tailgate, hanging plumb; the load streams out behind it and lands as a heap, and the emptier it is, the further you have to tip it. Tipped forward, it still empties over its lip like any bucket. New Ponder scene "Door Bucket".
- **Copycat tools:** every tool that comes in colours (bucket, blade, Dump Body, booms, Hydraulic Cylinder, hooks, Operator Console) also comes as a copycat version, like Create's copycats. Right-click it with a block and its brass parts take that block's look; click again with the same block to turn it.
  - One block is enough for a whole joined tool. The Wrench takes the look off and gives the block back; without a look, the Wrench does its usual job. If the tool breaks apart, the look comes off all of it and the block comes back.
  - Create's casings and the mod's own platings connect across the whole tool.
  - Crafted from the bare tool and a Zinc Ingot: one for one, or four tools with one ingot. Washing turns it back.
- **Dye Depot colours:** with Dye Depot installed, every painted block (tools, booms, cylinder, hooks, Operator Console, Brass Plating with its slabs and stairs, corrugated sheets) also comes in its 16 colours, painted and washed like the others. Without Dye Depot nothing changes.

### Changes
- **Hitboxes as drawn:** the Excavator Bucket, Dump Body and Bulldozer Blade now have the hitbox of what you see, also on joined tools. The bucket's open front and the Dump Body's open top have none; a door bucket's door and a tailgate have one while shut and none while they stand open to let the load out. The bucket's teeth stick out of the block and have none. The load inside a bucket or Dump Body has a hitbox too, where it is drawn, so you can stand on it. The new option "Tools collide as drawn" (`toolCollisionFollowsShape`, on by default) decides whether you and vehicles collide with that shape too, or with full blocks as before.
- **Free bucket sizes:** an Excavator Bucket's height and depth no longer depend on each other: each can be 1 up to the new "Bucket size limit" option (`bucketMaxSize`, 3 by default, up to 10). The bigger of the two sets the teeth, the edge and how wide the bucket may get: up to twice it plus one, never more than 10.
  - From 4 on, each block has one big tooth instead of several small ones; from 5 on, the teeth and the edge keep their size and a bigger bucket only gets more blocks.
  - Placing a bucket on any side of a joined bucket now adds the whole row there at once: wider at the ends, higher on top, deeper at the back or front (before, only the ends). Sneak to place a single block. The wrench while sneaking takes off the outer row on the side you click (before, always a slice across the width).
  - Joining big buckets is much faster.
- **Paint colours:** white is now a clean white instead of cream, the yellow is a little more yellow and less orange, and pink and light gray have calmer edges.
- **Excavator Bucket:** the mounting ears and pin are gone, and with them the Wrench's three mount positions. Buckets in existing worlds load as plain normal buckets.

### Fixes
- The Telescopic Boom no longer writes a test line to the log each time it starts moving.
- A Dump Body emptying over its open top no longer plays the sound of a gate opening and closing; only real side gates make it.

## 0.2.0 — Retexture and Crane

**Create Aeronautics is now required** (with Simulated and Sable). Worlds from 0.1 open normally once it is installed.

### Crane
- **Telescopic Boom**, Double and Triple: boom blocks in a row join into one boom (up to 12 long, or 2 × 2 and up to 20 long). It extends out of itself like a Mechanical Piston: the Double to twice its length, the Triple to three times, one stage after the other.
  - Driven by rotation into its back. Redstone on the rearmost block passes the rotation through to the tip instead, like a Clutch.
  - Its moving sections are Create Aeronautics physics bodies, in the world and on vehicles alike (a Triple boom has two). You can stand on them, and they collide with everything around.
  - Like a Sticky Mechanical Piston, it carries the blocks in front of its tip out and back, with everything glued or attached to them (Super Glue, Honey Glue, slime). A Rope Winch, Rope Connector or hook there keeps its rope.
  - It stops when something is in its way, instead of pushing it (on a vehicle, pressing hard into the ground moves the vehicle; on a frozen vehicle the tip can push into the ground).
  - Breaking it pulls it in and drops whatever was on its tip.
  - The wrench moves the shaft on a 2 × 2 boom; placing a boom on the end of a 2 × 2 boom adds a whole slice, and the wrench while sneaking takes one off.
  - Bare and in 16 colours; works on contraptions and on Create Aeronautics vehicles.
- **Release Hook**, **Crane Hook** and **Lifting Eye**: the hooks hang on a Create Aeronautics rope. While a hook gets a redstone signal, it catches a Lifting Eye on a load; when the signal goes off, it lets go and the load drops. Each hook has its own Redstone Link channel (two slots in the recess of one cheek, on a red and a blue pad like a Redstone Link's), so one Redstone Link in the cab is enough; redstone right next to the hook works too. A hook works in its own physics body on a rope, fixed to a Gantry or another moving Create contraption, or as a plain block.
  - The Release Hook shoots a bolt through the ring (a red lamp shows it is locked); the load swings only about the bolt, like a hinge.
  - The Crane Hook is the classic hook with a latch; the load swings any way and turns freely, and the hook turns with it under its swivel.
  - A rope knot shows on the bar in the hook's top while a rope is tied on.
  - Both hooks come bare and in 16 colours (only the brass hook block is painted).
- Ponder scenes for the boom, the hooks (both hooks on a Gantry, the channel, hooks on a rope), the Hydraulic Cylinder and the Operator Console; recipes for all of it.

### New look
- Brass Plating has a new soft diagonal sheen, and so do its 16 colours, Dark Steel Plating and Polished Iron Plating.
- The tools, the boom, the hydraulic cylinder and the Operator Console are drawn from the same platings, so they match the building blocks.
- The Hydraulic Cylinder comes in 16 colours (only its brass collars are painted).
- The Operator Console has its own look: a brass casing with a dark steel deck, bare and in 16 colours.

### Changes
- Blocks with a Ponder scene no longer have a Shift tooltip; hold W over the item instead.
- The Ponder index has three groups: Construction Tools, Earthmoving, and Cranes & Hydraulics.
- Pondering a painted block opens the bare block's scenes, with its groups.

### Thanks
- Thanks to Tartarusgamer for his help with the updated Brass Plating textures.

## 0.1.1

- Recipes for every item: the tools, the hydraulic cylinder and its mounts, the Operator Console, the site barriers, and Polished Iron and Dark Steel Plating. Nothing is creative-only any more.
- Brass Plating comes from the stonecutter (1 Brass Ingot → 2); Dark Steel Plating by haunting Polished Iron Plating.
- Small fixes from testing.

## 0.1.0

The first release.

- **Earthmoving tools:** Excavator Bucket, Bulldozer Blade and Dump Body. They dig, push, carry and tip real blocks, join into bigger tools when placed together, can be painted, and work on Create's contraptions and on Create Aeronautics vehicles.
- **Hydraulic Cylinder:** Cylinder Mounts linked by a Hydraulic Cylinder, with a settings window (decorative or driven, tube length, speed, redstone direction). Driven cylinders push physics vehicles' parts by redstone, with hard end stops (needs Create Aeronautics).
- **Operator Console:** a vehicle control desk with a cross of four buttons, four bonus buttons and five levers, each on its own Redstone Link frequency; taken over with the keyboard or worked by scrolling.
- **Site barriers:** Traffic Cone, Warning Flasher, Warning Beacon, Delineator Post, Barrier Board and Site Fence.
- **Building blocks:** Brass Plating in 16 colours, Dark Steel and Polished Iron Plating, Tread Plate, Grating, Hazard Stripes, Hazard Plate, Corrugated Brass Sheet, several with slabs and stairs.
- Create Aeronautics, Simulated and Sable are optional.
- No recipes yet for the tools, the cylinder, the console and the site barriers: they are creative-only for now.
