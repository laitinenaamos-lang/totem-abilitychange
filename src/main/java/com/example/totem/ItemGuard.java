package com.example.totem;

import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Keeps the Totem of Life out of the world, containers and bundles. */
public final class ItemGuard implements Listener {
    public static final String MESSAGE = "The Totem Of Life can't be dropped or put in containers.";

    private final TotemItem totem;

    public ItemGuard(TotemItem totem) {
        this.totem = totem;
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (!totem.isTotemOfLife(event.getItemDrop().getItemStack())) {
            return;
        }
        event.setCancelled(true);
        event.getPlayer().sendActionBar(Component.text(MESSAGE, NamedTextColor.RED));
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        HumanEntity who = event.getWhoClicked();
        if (!(who instanceof Player player)) {
            return;
        }
        Inventory clicked = event.getClickedInventory();
        ItemStack cursor = event.getCursor();
        ItemStack current = event.getCurrentItem();
        boolean cursorIsTotem = totem.isTotemOfLife(cursor);
        boolean currentIsTotem = totem.isTotemOfLife(current);
        boolean clickedOwnInventory = clicked != null && clicked.getType() == InventoryType.PLAYER;
        boolean blocked = false;
        if (cursorIsTotem && clicked != null && !clickedOwnInventory) {
            blocked = true;
        }
        if (currentIsTotem && event.isShiftClick() && clickedOwnInventory
                && event.getInventory().getType() != InventoryType.CRAFTING) {
            blocked = true;
        }
        if (clicked != null && !clickedOwnInventory) {
            if (event.getClick() == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0
                    && totem.isTotemOfLife(player.getInventory().getItem(event.getHotbarButton()))) {
                blocked = true;
            }
            if (event.getClick() == ClickType.SWAP_OFFHAND
                    && totem.isTotemOfLife(player.getInventory().getItemInOffHand())) {
                blocked = true;
            }
        }
        if ((cursorIsTotem && isBundle(current)) || (currentIsTotem && isBundle(cursor))) {
            blocked = true;
        }
        if (blocked) {
            event.setCancelled(true);
            player.sendActionBar(Component.text(MESSAGE, NamedTextColor.RED));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (!totem.isTotemOfLife(event.getOldCursor())) {
            return;
        }
        int containerSlots = event.getInventory().getSize();
        Set<Integer> slots = event.getRawSlots();
        boolean touchesContainer = false;
        for (int slot : slots) {
            if (slot < containerSlots) {
                touchesContainer = true;
                break;
            }
        }
        if (!touchesContainer) {
            return;
        }
        event.setCancelled(true);
        if (event.getWhoClicked() instanceof Player player) {
            player.sendActionBar(Component.text(MESSAGE, NamedTextColor.RED));
        }
    }

    private boolean isBundle(ItemStack item) {
        return item != null && item.getType().name().endsWith("BUNDLE");
    }
}
