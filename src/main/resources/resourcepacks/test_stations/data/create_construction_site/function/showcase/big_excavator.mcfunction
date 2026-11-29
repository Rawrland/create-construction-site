# The big_excavator showcase scene: /function create_construction_site:showcase/big_excavator
# Written by tools/showcase/generate_showcase.py: change the script, not this file.
execute unless entity @e[type=minecraft:marker,tag=ccs_studio] align xyz run summon minecraft:marker ~ ~ ~ {Tags:["ccs_studio"]}
execute at @e[type=minecraft:marker,tag=ccs_studio,limit=1] run function create_construction_site:showcase/_place {scene:"big_excavator",cx:2.5,cy:8.5,cz:27.5,fx:14,fy:3,fz:14}
