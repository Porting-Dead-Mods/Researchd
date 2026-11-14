package com.portingdeadmods.researchd.compat.kubejs.example;

import com.portingdeadmods.portingdeadlibs.utils.Result;
import com.portingdeadmods.researchd.Researchd;
import dev.latvian.mods.kubejs.KubeJSPaths;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class KubeJSExample {
    public static final String CODE = """
            ResearchdEvents.registerResearchPacks(event => {
                event.create('rd_example_js:test_pack')
                    .translatableName("research_pack.rd_example_js.test_pack")
                    .literalDescription("Testing...")
                    .color(120, 150, 90)
                    .sortingValue(0);
            });

            ResearchdEvents.registerResearches(event => {
                event.create('rd_example_js:wood')
                    .icon('minecraft:oak_log')
                    .literalName("Oak log")
                    .method(ResearchMethodHelper.and(
                        ResearchMethodHelper.consumeItem('minecraft:wheat_seeds', 1),
                        ResearchMethodHelper.consumeItem('minecraft:dirt', 8)
                    ))
                    .effect(ResearchEffectHelper.unlockRecipe('minecraft:oak_planks'));

                event.create('rd_example_js:iron')
                    .icon('minecraft:iron_ingot')
                    .translatableDescription("research.rd_example_js.iron_desc")
                    .parents('rd_example_js:wood', 'rd_example_js:furnace')
                    .method(ResearchMethodHelper.or(
                        ResearchMethodHelper.consumeItem('minecraft:furnace', 1),
                        ResearchMethodHelper.consumeItem('minecraft:cobblestone', 8)
                    ))
                    .effect(ResearchEffectHelper.unlockRecipe('minecraft:iron_pickaxe'));

                event.create('rd_example_js:stone')
                    .icon('minecraft:stone')
                    .literalName("Stone")
                    .parents('rd_example_js:wood')
                    .method(ResearchMethodHelper.consumeItem('minecraft:cobblestone', 8))
                    .effect(ResearchEffectHelper.unlockRecipe('minecraft:stone_pickaxe'));

                event.create('rd_example_js:nether_dim')
                    .icon('minecraft:netherrack')
                    .parents('rd_example_js:iron', 'rd_example_js:obsidian')
                    .method(ResearchMethodHelper.consumePack('rd_example_js:test_pack', 50, 20))
                    .effect(ResearchEffectHelper.and(
                        ResearchEffectHelper.unlockRecipe('minecraft:gold_block'),
                        ResearchEffectHelper.unlockRecipe('minecraft:netherite_ingot')
                    ));

                // ---------------------------------------------------------------
                // Layout stress test: lots of nodes with fan-outs, multi-parent
                // diamonds, long edges across many layers, several disconnected
                // roots and isolated nodes.
                // ---------------------------------------------------------------
                const rd = (id, icon, name, parents) => {
                    const b = event.create('rd_example_js:' + id)
                        .icon('minecraft:' + icon)
                        .literalName(name)
                        .consumeItem('minecraft:' + icon, 1);
                    (parents || []).forEach(p => b.parent('rd_example_js:' + p));
                    return b;
                };

                // Wood age
                rd('planks', 'oak_planks', 'Planks', ['wood']);
                rd('sticks', 'stick', 'Sticks', ['planks']);
                rd('crafting_table', 'crafting_table', 'Crafting Table', ['planks']);
                rd('chest', 'chest', 'Chest', ['planks', 'crafting_table']);
                rd('boat', 'oak_boat', 'Boat', ['planks']);
                rd('door', 'oak_door', 'Door', ['planks', 'crafting_table']);
                rd('fence', 'oak_fence', 'Fence', ['planks', 'sticks']);
                rd('torch', 'torch', 'Torch', ['sticks']);
                rd('ladder', 'ladder', 'Ladder', ['sticks']);
                rd('wooden_tools', 'wooden_pickaxe', 'Wooden Tools', ['sticks', 'crafting_table']);

                // Stone age
                rd('furnace', 'furnace', 'Furnace', ['stone']);
                rd('stone_tools', 'stone_pickaxe', 'Stone Tools', ['stone', 'wooden_tools']);
                rd('stone_bricks', 'stone_bricks', 'Stone Bricks', ['stone']);
                rd('glass', 'glass', 'Glass', ['furnace']);
                rd('glass_bottle', 'glass_bottle', 'Glass Bottle', ['glass']);

                // Iron age
                rd('iron_tools', 'iron_pickaxe', 'Iron Tools', ['iron', 'stone_tools']);
                rd('bucket', 'bucket', 'Bucket', ['iron']);
                rd('shears', 'shears', 'Shears', ['iron']);
                rd('rails', 'rail', 'Rails', ['iron', 'sticks']);
                rd('hopper', 'hopper', 'Hopper', ['iron', 'chest']);
                rd('anvil', 'anvil', 'Anvil', ['iron']);
                rd('iron_armor', 'iron_chestplate', 'Iron Armor', ['iron']);
                rd('gold', 'gold_ingot', 'Gold', ['iron']);

                // Redstone
                rd('redstone', 'redstone', 'Redstone', ['iron_tools']);
                rd('repeater', 'repeater', 'Repeater', ['redstone', 'torch']);
                rd('comparator', 'comparator', 'Comparator', ['repeater', 'quartz']);
                rd('piston', 'piston', 'Piston', ['redstone', 'planks']);
                rd('sticky_piston', 'sticky_piston', 'Sticky Piston', ['piston', 'slime']);
                rd('observer', 'observer', 'Observer', ['piston', 'comparator']);
                rd('dispenser', 'dispenser', 'Dispenser', ['redstone']);
                rd('dropper', 'dropper', 'Dropper', ['dispenser']);
                rd('powered_rail', 'powered_rail', 'Powered Rail', ['rails', 'redstone', 'gold']);
                rd('detector_rail', 'detector_rail', 'Detector Rail', ['rails']);

                // Diamond
                rd('diamond', 'diamond', 'Diamond', ['iron_tools']);
                rd('diamond_tools', 'diamond_pickaxe', 'Diamond Tools', ['diamond']);
                rd('enchanting', 'enchanting_table', 'Enchanting', ['diamond', 'obsidian', 'book']);
                rd('jukebox', 'jukebox', 'Jukebox', ['diamond']);
                rd('obsidian', 'obsidian', 'Obsidian', ['diamond_tools', 'bucket']);

                // Nether
                rd('blaze_rods', 'blaze_rod', 'Blaze Rods', ['nether_dim']);
                rd('quartz', 'quartz', 'Nether Quartz', ['nether_dim']);
                rd('nether_wart', 'nether_wart', 'Nether Wart', ['nether_dim']);
                rd('glowstone', 'glowstone_dust', 'Glowstone', ['nether_dim']);
                rd('brewing', 'brewing_stand', 'Brewing', ['blaze_rods', 'nether_wart', 'glass_bottle']);
                rd('soul_sand', 'soul_sand', 'Soul Sand', ['nether_dim']);
                rd('wither_skull', 'wither_skeleton_skull', 'Wither Skull', ['nether_dim']);
                rd('nether_star', 'nether_star', 'Nether Star', ['soul_sand', 'wither_skull']);
                rd('beacon', 'beacon', 'Beacon', ['nether_star', 'obsidian', 'glass']);
                rd('ancient_debris', 'ancient_debris', 'Ancient Debris', ['nether_dim', 'diamond_tools']);
                rd('netherite', 'netherite_ingot', 'Netherite', ['ancient_debris', 'gold', 'diamond_tools']);

                // End
                rd('ender_pearl', 'ender_pearl', 'Ender Pearl', ['iron_armor']);
                rd('eye_of_ender', 'ender_eye', 'Eye of Ender', ['ender_pearl', 'blaze_rods']);
                rd('stronghold', 'end_portal_frame', 'Stronghold', ['eye_of_ender']);
                rd('end_dim', 'end_stone', 'The End', ['stronghold']);
                rd('dragon', 'dragon_head', 'Ender Dragon', ['end_dim']);
                rd('elytra', 'elytra', 'Elytra', ['dragon']);
                rd('end_crystal', 'end_crystal', 'End Crystal', ['dragon', 'glass']);
                rd('shulker', 'shulker_shell', 'Shulker Shell', ['dragon']);
                rd('shulker_box', 'shulker_box', 'Shulker Box', ['shulker', 'chest']);

                // Farming tree (separate root)
                rd('seeds', 'wheat_seeds', 'Seeds', []);
                rd('wheat', 'wheat', 'Wheat', ['seeds']);
                rd('bread', 'bread', 'Bread', ['wheat']);
                rd('hay', 'hay_block', 'Hay Bale', ['wheat']);
                rd('pumpkin', 'pumpkin', 'Pumpkin', ['seeds']);
                rd('pumpkin_pie', 'pumpkin_pie', 'Pumpkin Pie', ['pumpkin', 'sugar']);
                rd('melon', 'melon_slice', 'Melon', ['seeds']);
                rd('sugar_cane', 'sugar_cane', 'Sugar Cane', ['seeds']);
                rd('sugar', 'sugar', 'Sugar', ['sugar_cane']);
                rd('paper', 'paper', 'Paper', ['sugar_cane']);
                rd('book', 'book', 'Book', ['paper', 'leather']);
                rd('bookshelf', 'bookshelf', 'Bookshelf', ['book', 'planks']);

                // Animals tree (separate root) with a wide fan-out
                rd('animals', 'beef', 'Animals', []);
                rd('leather', 'leather', 'Leather', ['animals']);
                rd('slime', 'slime_ball', 'Slime', ['animals']);
                rd('wool', 'white_wool', 'Wool', ['animals', 'shears']);
                rd('bed', 'white_bed', 'Bed', ['wool', 'planks']);
                rd('carpet', 'white_carpet', 'Carpet', ['wool']);
                rd('dyes', 'red_dye', 'Dyes', ['wool']);
                ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray',
                 'light_gray', 'cyan', 'purple', 'blue', 'brown', 'green', 'red', 'black']
                    .forEach(c => rd(c + '_dye', c + '_dye', c + ' dye', ['dyes']));

                // Long linear chain (separate root)
                rd('chain_1', 'coal', 'Chain 1', []);
                for (let i = 2; i <= 12; i++) {
                    rd('chain_' + i, 'coal', 'Chain ' + i, ['chain_' + (i - 1)]);
                }
                // Long edge from the start of the chain to its end
                rd('chain_skip', 'charcoal', 'Chain Skip', ['chain_1', 'chain_12']);

                // Isolated nodes (no parents, no children)
                rd('lone_a', 'bedrock', 'Lonely A', []);
                rd('lone_b', 'dragon_egg', 'Lonely B', []);
                rd('lone_c', 'barrier', 'Lonely C', []);
            });

            """;

    /**
     * @return The rootPath the file was created or Exception if it failed
     */
    public static Result<Path, Exception> createExample() {
        Path directory = KubeJSPaths.SERVER_SCRIPTS;
        try {
            if (Files.exists(directory)) {
                Path exampleFile = directory.resolve("research_examples.js");
                if (Files.notExists(exampleFile)) {
                    Files.writeString(exampleFile, CODE);
                    return Result.ok(exampleFile);
                } else {
                    return Result.err(new Exception("File already exists"));
                }
            } else {
                return Result.err(new Exception("KubeJS server_scripts directory doesn't exist"));
            }
        } catch (IOException e) {
            Researchd.LOGGER.error("Failed to create KubeJS Examples", e);
            return Result.err(new Exception("File creation failed"));
        }
    }
}
