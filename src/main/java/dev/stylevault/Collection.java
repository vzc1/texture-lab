package dev.stylevault;

import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Sidebar entry. */
public enum Collection {
    CRYSTAL("Crystal", Items.END_CRYSTAL, Slot.CRYSTAL),
    OBSIDIAN("Obsidian", Items.OBSIDIAN, Slot.OBSIDIAN),
    ANCHOR("Anchor", Items.RESPAWN_ANCHOR, Slot.ANCHOR),
    GLOWSTONE("Glowstone", Items.GLOWSTONE, Slot.GLOWSTONE),
    ARMOR("Armor", Items.NETHERITE_CHESTPLATE, Slot.ARMOR_NETHERITE, Slot.ARMOR_DIAMOND),
    TOOLS("Tools", Items.NETHERITE_SWORD, Slot.SWORDS, Slot.AXES, Slot.PICKAXES, Slot.SHOVELS, Slot.BOWS),
    SPEARS("Spears", Items.NETHERITE_SPEAR, Slot.SPEARS),
    GAPS("Gaps & XP", Items.GOLDEN_APPLE, Slot.GAPS, Slot.XP),
    PEARLS("Pearls", Items.ENDER_PEARL, Slot.PEARLS),
    POTIONS("Potions", Items.POTION, Slot.POTIONS),
    TOTEM("Totem", Items.TOTEM_OF_UNDYING, Slot.TOTEM),
    HUD("HUD", Items.ITEM_FRAME, Slot.HOTBAR, Slot.HEARTS, Slot.CROSSHAIR),
    INVENTORY("Inventory", Items.CHEST, Slot.INVENTORY),
    FIRE("Fire", Items.FIRE_CHARGE, Slot.FIRE, Slot.SOUL_FIRE),
    SKY("Sky", Items.ELYTRA, Slot.SKY),
    DEEPSLATE("Deepslate", Items.DEEPSLATE, Slot.DEEPSLATE),
    STONE("Stone", Items.STONE, Slot.STONE),
    SNOW("Snow", Items.SNOW_BLOCK, Slot.SNOW),
    GRASS("Grass", Items.GRASS_BLOCK, Slot.GRASS),
    SHIELD("Shield", Items.SHIELD, Slot.SHIELD),
    MACE("Mace", Items.MACE, Slot.MACE),
    COBWEBS("Cobwebs", Items.COBWEB, Slot.COBWEB),
    OTHER("More textures", Items.PAINTING, Slot.OTHER);

    public final String label;
    public final Item icon;
    public final List<Slot> slots;

    Collection(String label, Item icon, Slot... slots) { this.label = label; this.icon = icon; this.slots = List.of(slots); }
}
