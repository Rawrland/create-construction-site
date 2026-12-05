# Changelog

## 0.2.0 — Retexture and Crane

**Create Aeronautics is now required** (with Simulated and Sable). Worlds from 0.1 open normally once it is installed.

### Crane
- **Telescopic Boom**, Double and Triple: boom blocks in a row join into one boom (up to 12 long, or 2 × 2 and up to 20 long). It extends out of itself like a Mechanical Piston: the Double to twice its length, the Triple to three times, one stage after the other.
  - Driven by rotation into its back. Redstone on the rearmost block passes the rotation through to the tip instead, like a Clutch.
  - The moving section is a Create Aeronautics physics body that slides in and out of the boom, in the world and on vehicles alike. When the boom sets off, the blocks in front of its tip join the section with everything stuck to them (Super Glue, slime, attached blocks), and ride out and back with it, like on a Sticky Mechanical Piston. A Rope Winch, Rope Connector or hook there keeps its rope.
  - Each section is its own body (a Triple boom has two), so all of it can be stood on and hit. Blocks it meets on the way are not pushed. Breaking a section or the boom pulls it in and drops whatever was on the tip.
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
