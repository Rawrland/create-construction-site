# The big_dump_truck showcase scene: /function create_construction_site:showcase/big_dump_truck
# Written by tools/showcase/generate_showcase.py: change the script, not this file.
execute unless entity @e[type=minecraft:marker,tag=ccs_studio] align xyz run summon minecraft:marker ~ ~ ~ {Tags:["ccs_studio"]}
execute at @e[type=minecraft:marker,tag=ccs_studio,limit=1] run function create_construction_site:showcase/_place {scene:"big_dump_truck",cx:2,cy:10,cz:27.5,fx:13,fy:3,fz:14}
