# The tower_crane showcase scene: /function create_construction_site:showcase/tower_crane
# Written by tools/showcase/generate_showcase.py: change the script, not this file.
execute unless entity @e[type=minecraft:marker,tag=ccs_studio] align xyz run summon minecraft:marker ~ ~ ~ {Tags:["ccs_studio"]}
execute at @e[type=minecraft:marker,tag=ccs_studio,limit=1] run function create_construction_site:showcase/_place {scene:"tower_crane",cx:3,cy:3,cz:27.5,fx:13,fy:6,fz:14}
