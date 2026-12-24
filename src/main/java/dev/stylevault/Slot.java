package dev.stylevault;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** One independently selectable texture group, for example "Swords" inside the "Tools" collection. */
public enum Slot {
    CRYSTAL("Crystal", Kind.CRYSTAL, "entity/end_crystal/end_crystal|item/end_crystal|entity/end_crystal/end_crystal_beam", ""),
    OBSIDIAN("Obsidian", Kind.BLOCK, "block/obsidian", "block/obsidian"),
    ANCHOR("Anchors", Kind.BLOCK, "block/respawn_anchor_side4|block/respawn_anchor_top|block/respawn_anchor_top_off|block/respawn_anchor_bottom|block/respawn_anchor_side0|block/respawn_anchor_side1|block/respawn_anchor_side2|block/respawn_anchor_side3", "block/respawn_anchor(_\\d)?"),
    GLOWSTONE("Glowstone", Kind.BLOCK, "block/glowstone", "block/glowstone"),
    ARMOR_NETHERITE("Netherite armor", Kind.ARMOR, armor("netherite"), "item/netherite_(helmet|chestplate|leggings|boots)"),
    ARMOR_DIAMOND("Diamond armor", Kind.ARMOR, armor("diamond"), "item/diamond_(helmet|chestplate|leggings|boots)"),
    SWORDS("Swords", Kind.ITEM, tool("sword"), "item/(netherite|diamond|iron|golden|stone|wooden|copper)_sword"),
    AXES("Axes", Kind.ITEM, tool("axe"), "item/(netherite|diamond|iron|golden|stone|wooden|copper)_axe"),
    PICKAXES("Pickaxes", Kind.ITEM, tool("pickaxe"), "item/(netherite|diamond|iron|golden|stone|wooden|copper)_pickaxe"),
    SHOVELS("Shovels", Kind.ITEM, tool("shovel"), "item/(netherite|diamond|iron|golden|stone|wooden|copper)_shovel"),
    SPEARS("Spears", Kind.ITEM, tool("spear") + "|" + tool("spear_in_hand"), "item/(netherite|diamond|iron|golden|stone|wooden|copper)_spear(_in_hand)?"),
    BOWS("Bows & crossbows", Kind.ITEM, "item/bow|item/bow_pulling_0|item/bow_pulling_1|item/bow_pulling_2|item/crossbow_standby|item/crossbow_pulling_0|item/crossbow_pulling_1|item/crossbow_pulling_2|item/crossbow_arrow|item/crossbow_firework", "item/(bow|crossbow)(_.*)?"),
    GAPS("Golden apples", Kind.ITEM, "item/golden_apple", "item/(enchanted_)?golden_apple"),
    PEARLS("Pearls", Kind.ITEM, "item/ender_pearl", "item/ender_pearl"),
    POTIONS("Potions", Kind.POTION, "item/potion|item/splash_potion|item/lingering_potion|item/potion_overlay", "item/(splash_|lingering_)?potion"),
    XP("XP bottles", Kind.ITEM, "item/experience_bottle|entity/experience_orb", "item/experience_bottle"),
    TOTEM("Totem", Kind.ITEM, "item/totem_of_undying", "item/totem_of_undying"),
    HOTBAR("Hotbar", Kind.HOTBAR, "gui/sprites/hud/hotbar|gui/sprites/hud/hotbar_selection|gui/sprites/hud/hotbar_offhand_left|gui/sprites/hud/hotbar_offhand_right|gui/sprites/hud/experience_bar_background|gui/sprites/hud/experience_bar_progress", ""),
    HEARTS("Hearts, food & armor", Kind.HEARTS, hearts(), ""),
    CROSSHAIR("Crosshair", Kind.CROSSHAIR, "gui/sprites/hud/crosshair", ""),
    INVENTORY("Containers", Kind.INVENTORY, "gui/container/inventory|gui/container/generic_54|gui/container/shulker_box|gui/container/crafting_table|gui/container/anvil|gui/container/enchanting_table|gui/container/smithing|gui/container/hopper|gui/container/furnace|gui/container/blast_furnace|gui/container/smoker|gui/container/brewing_stand|gui/container/dispenser|gui/container/grindstone", ""),
    FIRE("Fire", Kind.FIRE, "block/fire_1|block/fire_0", "block/fire_.*"),
    SOUL_FIRE("Soul fire", Kind.FIRE, "block/soul_fire_1|block/soul_fire_0", ""),
    SKY("Sky", Kind.SKY, "", ""),
    DEEPSLATE("Deepslate", Kind.BLOCK, "block/deepslate|block/deepslate_top|block/cobbled_deepslate|block/polished_deepslate|block/deepslate_bricks|block/deepslate_tiles|block/cracked_deepslate_bricks|block/cracked_deepslate_tiles|block/chiseled_deepslate", "block/(cobbled_|polished_)?deepslate"),
    STONE("Stone", Kind.BLOCK, "block/stone|block/cobblestone|block/stone_bricks|block/andesite|block/diorite|block/granite", "block/(stone|cobblestone)"),
    SNOW("Snow", Kind.BLOCK, "block/snow|block/powder_snow", "block/snow.*"),
    GRASS("Grass", Kind.GRASS, "block/grass_block_top|block/grass_block_side|block/grass_block_side_overlay|colormap/grass|block/dirt", "block/(grass_block|dirt)"),
    SHIELD("Shield", Kind.SHIELD, "entity/shield_base_nopattern|entity/shield_base", "item/shield(_blocking)?"),
    MACE("Mace", Kind.ITEM, "item/mace", "item/mace.*"),
    COBWEB("Cobwebs", Kind.ITEM, "block/cobweb", "block/cobweb|item/cobweb"),
    /** Every texture no other slot covers; styles here belong to a {@link Library.Group}. */
    OTHER("More textures", Kind.TEXTURE, "", "");

    public enum Kind { CRYSTAL, BLOCK, GRASS, ITEM, POTION, ARMOR, HOTBAR, HEARTS, CROSSHAIR, INVENTORY, FIRE, SHIELD, SKY, TEXTURE }

    public final String label;
    public final Kind kind;
    /** Paths below assets/minecraft/textures, most important first. */
    public final List<String> textures;
    /** Model / blockstate / item-definition names that belong to the slot. */
    public final Pattern models;

    Slot(String label, Kind kind, String textures, String models) {
        this.label = label;
        this.kind = kind;
        List<String> l = new ArrayList<>();
        for (String s : textures.split("\\|")) if (!s.isEmpty()) l.add(s);
        this.textures = List.copyOf(l);
        this.models = models.isEmpty() ? null : Pattern.compile(models);
    }

    /** True when a texture ("block/obsidian") already has its own page. */
    static boolean owned(String t) {
        for (Slot s : values()) if (s.textures.contains(t) || s.models != null && s.models.matcher(t).matches()) return true;
        return false;
    }

    private static String tool(String n) {
        StringBuilder b = new StringBuilder();
        for (String m : new String[]{"netherite", "diamond", "iron", "golden", "copper", "stone", "wooden"}) b.append(b.isEmpty() ? "" : "|").append("item/").append(m).append('_').append(n);
        return b.toString();
    }

    private static String armor(String m) {
        return "entity/equipment/humanoid/" + m + "|entity/equipment/humanoid_leggings/" + m
            + "|item/" + m + "_helmet|item/" + m + "_chestplate|item/" + m + "_leggings|item/" + m + "_boots";
    }

    private static String hearts() {
        StringBuilder b = new StringBuilder("gui/sprites/hud/heart/full|gui/sprites/hud/heart/half|gui/sprites/hud/heart/container|gui/sprites/hud/heart/container_blinking|gui/sprites/hud/heart/full_blinking|gui/sprites/hud/heart/half_blinking");
        for (String t : new String[]{"absorbing", "poisoned", "withered", "frozen"})
            for (String s : new String[]{"full", "half", "full_blinking", "half_blinking"}) b.append("|gui/sprites/hud/heart/").append(t).append('_').append(s);
        for (String s : new String[]{"food_empty", "food_full", "food_half", "food_empty_hunger", "food_full_hunger", "food_half_hunger", "armor_empty", "armor_full", "armor_half"}) b.append("|gui/sprites/hud/").append(s);
        return b.toString();
    }
}
