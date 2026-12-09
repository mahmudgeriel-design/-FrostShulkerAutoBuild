package my.frost.shulker;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class Main extends JavaPlugin implements Listener {

    private final Map<UUID, Boolean> autoPickupEnabled = new HashMap<UUID, Boolean>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Bukkit.getPluginManager().registerEvents(this, this);

        if (getCommand("frostshulker") != null) {
            getCommand("frostshulker").setExecutor((sender, command, label, args) -> {
                if (!(sender instanceof Player)) {
                    sender.sendMessage("§cКоманда доступна только игроку.");
                    return true;
                }

                Player player = (Player) sender;
                boolean enabled = !isAutoPickupEnabled(player);
                autoPickupEnabled.put(player.getUniqueId(), enabled);
                player.sendMessage(enabled
                        ? "§a[FrostShulkerAuto] Авто-сбор в шалкер включен."
                        : "§c[FrostShulkerAuto] Авто-сбор в шалкер выключен.");
                return true;
            });
        }

        getLogger().info("FrostShulkerAuto enabled.");
    }

    private boolean isAutoPickupEnabled(Player player) {
        Boolean value = autoPickupEnabled.get(player.getUniqueId());
        return value != null ? value : getConfig().getBoolean("auto-pickup.enabled", true);
    }

    private boolean isShulker(ItemStack item) {
        return item != null && item.getType().name().endsWith("_SHULKER_BOX");
    }

    private void openShulker(Player player, ItemStack shulker, int slot) {
        if (!isShulker(shulker) || !(shulker.getItemMeta() instanceof BlockStateMeta)) {
            player.sendMessage("§cНе удалось открыть шалкер.");
            return;
        }

        BlockStateMeta meta = (BlockStateMeta) shulker.getItemMeta();
        BlockState state = meta.getBlockState();
        if (!(state instanceof ShulkerBox)) {
            player.sendMessage("§cНе удалось прочитать содержимое шалкера.");
            return;
        }

        ShulkerBox box = (ShulkerBox) state;
        ShulkerHolder holder = new ShulkerHolder(shulker.clone(), slot);
        Inventory gui = Bukkit.createInventory(holder, 27, "§8Шалкер");
        holder.inventory = gui;

        // setContents preserves empty slots; addItem(null) can throw and prevent the GUI opening.
        ItemStack[] contents = box.getInventory().getContents();
        ItemStack[] copy = new ItemStack[27];
        for (int i = 0; i < Math.min(contents.length, copy.length); i++) {
            copy[i] = contents[i] == null ? null : contents[i].clone();
        }
        gui.setContents(copy);
        player.openInventory(gui);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        Inventory top = event.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();

        // Keep the source shulker in its original inventory slot while the GUI is open.
        if (holder instanceof ShulkerHolder) {
            ShulkerHolder shulkerHolder = (ShulkerHolder) holder;
            ItemStack current = event.getCurrentItem();
            boolean sourceSlotClicked = event.getClickedInventory() != null
                    && event.getClickedInventory().equals(player.getInventory())
                    && event.getSlot() == shulkerHolder.slot;
            boolean sourceSlotUsedAsHotbarSwap = event.getHotbarButton() == shulkerHolder.slot
                    && event.getHotbarButton() >= 0;

            if (sourceSlotClicked || sourceSlotUsedAsHotbarSwap || isShulker(current)
                    || (event.getCursor() != null && isShulker(event.getCursor()))) {
                event.setCancelled(true);
            }
            return;
        }

        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(player.getInventory())
                || !event.isRightClick()) {
            return;
        }

        ItemStack clicked = event.getCurrentItem();
        if (isShulker(clicked)) {
            event.setCancelled(true);
            openShulker(player, clicked, event.getSlot());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        // Only open from right-clicking air. Right-clicking a block must remain vanilla,
        // so the player can place the shulker normally.
        if (event.getAction().name().equals("RIGHT_CLICK_AIR")) {
            Player player = event.getPlayer();
            ItemStack mainHand = player.getInventory().getItemInMainHand();
            if (isShulker(mainHand)) {
                event.setCancelled(true);
                openShulker(player, mainHand, player.getInventory().getHeldItemSlot());
                return;
            }

            ItemStack offHand = player.getInventory().getItemInOffHand();
            if (isShulker(offHand)) {
                event.setCancelled(true);
                openShulker(player, offHand, 40);
            }
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        Inventory inventory = event.getInventory();
        InventoryHolder inventoryHolder = inventory.getHolder();
        if (!(inventoryHolder instanceof ShulkerHolder)) {
            return;
        }

        ShulkerHolder holder = (ShulkerHolder) inventoryHolder;
        ItemStack updated = holder.shulker.clone();
        ItemMeta itemMeta = updated.getItemMeta();
        if (!(itemMeta instanceof BlockStateMeta)) {
            return;
        }

        BlockStateMeta meta = (BlockStateMeta) itemMeta;
        BlockState state = meta.getBlockState();
        if (!(state instanceof ShulkerBox)) {
            return;
        }

        ShulkerBox box = (ShulkerBox) state;
        ItemStack[] contents = new ItemStack[box.getInventory().getSize()];
        ItemStack[] guiContents = inventory.getContents();
        for (int i = 0; i < Math.min(contents.length, guiContents.length); i++) {
            contents[i] = guiContents[i] == null ? null : guiContents[i].clone();
        }
        box.getInventory().setContents(contents);
        meta.setBlockState(box);
        updated.setItemMeta(meta);

        if (event.getPlayer() instanceof Player) {
            Player player = (Player) event.getPlayer();
            if (holder.slot == 40) {
                player.getInventory().setItemInOffHand(updated);
            } else if (holder.slot >= 0 && holder.slot < player.getInventory().getSize()) {
                player.getInventory().setItem(holder.slot, updated);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player) || !isAutoPickupEnabled((Player) event.getEntity())) {
            return;
        }

        Player player = (Player) event.getEntity();
        ItemStack picked = event.getItem().getItemStack();
        if (picked == null || picked.getAmount() <= 0) {
            return;
        }

        ItemStack remaining = picked.clone();
        for (ItemStack inventoryItem : player.getInventory().getContents()) {
            if (!isShulker(inventoryItem) || !(inventoryItem.getItemMeta() instanceof BlockStateMeta)) {
                continue;
            }

            BlockStateMeta meta = (BlockStateMeta) inventoryItem.getItemMeta();
            BlockState state = meta.getBlockState();
            if (!(state instanceof ShulkerBox)) {
                continue;
            }

            ShulkerBox box = (ShulkerBox) state;
            Map<Integer, ItemStack> leftovers = box.getInventory().addItem(remaining);
            meta.setBlockState(box);
            inventoryItem.setItemMeta(meta);

            if (leftovers.isEmpty()) {
                remaining = null;
                break;
            }
            // A dropped stack has at most 64 items, so it can leave at most one remainder stack.
            remaining = leftovers.values().iterator().next().clone();
        }

        if (remaining == null) {
            event.setCancelled(true);
            event.getItem().remove();
        } else if (remaining.getAmount() != picked.getAmount()) {
            event.setCancelled(true);
            event.getItem().setItemStack(remaining);
        }
    }

    private static final class ShulkerHolder implements InventoryHolder {
        private final ItemStack shulker;
        private final int slot;
        private Inventory inventory;

        private ShulkerHolder(ItemStack shulker, int slot) {
            this.shulker = shulker;
            this.slot = slot;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
