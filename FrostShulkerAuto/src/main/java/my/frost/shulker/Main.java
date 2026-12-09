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

        Bukkit.getConsoleSender().sendMessage("§a[FrostShulkerAuto] Плагин включен.");
    }

    private boolean isAutoPickupEnabled(Player player) {
        Boolean value = autoPickupEnabled.get(player.getUniqueId());
        if (value != null) {
            return value;
        }
        return getConfig().getBoolean("auto-pickup.enabled", true);
    }

    private boolean isShulker(ItemStack item) {
        return item != null && item.getType().name().endsWith("_SHULKER_BOX");
    }

    private void openShulker(Player player, ItemStack shulker, int slot) {
        if (!isShulker(shulker) || shulker.getItemMeta() == null
                || !(shulker.getItemMeta() instanceof BlockStateMeta)) {
            return;
        }

        BlockStateMeta meta = (BlockStateMeta) shulker.getItemMeta();
        BlockState blockState = meta.getBlockState();
        if (!(blockState instanceof ShulkerBox)) {
            return;
        }

        ShulkerBox box = (ShulkerBox) blockState;
        ShulkerHolder holder = new ShulkerHolder(shulker, slot);
        Inventory gui = Bukkit.createInventory(holder, 27, "§8Shulker Box");

        for (ItemStack content : box.getInventory().getContents()) {
            gui.addItem(content == null ? null : content.clone());
        }

        player.openInventory(gui);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getWhoClicked();
        if (event.getClickedInventory() == null
                || event.getClickedInventory().equals(player.getInventory())) {
            if (event.isRightClick()) {
                ItemStack clicked = event.getCurrentItem();
                if (isShulker(clicked)) {
                    event.setCancelled(true);
                    openShulker(player, clicked, event.getSlot());
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction().name().startsWith("RIGHT_CLICK")) {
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
        InventoryHolder holder = inventory.getHolder();
        if (!(holder instanceof ShulkerHolder)) {
            return;
        }

        ShulkerHolder shulkerHolder = (ShulkerHolder) holder;
        ItemStack original = shulkerHolder.shulker;
        ItemMeta itemMeta = original.getItemMeta();
        if (!(itemMeta instanceof BlockStateMeta)) {
            return;
        }

        BlockStateMeta meta = (BlockStateMeta) itemMeta;
        BlockState blockState = meta.getBlockState();
        if (!(blockState instanceof ShulkerBox)) {
            return;
        }

        ShulkerBox box = (ShulkerBox) blockState;
        box.getInventory().clear();
        for (ItemStack content : inventory.getContents()) {
            if (content != null) {
                box.getInventory().addItem(content.clone());
            }
        }

        meta.setBlockState(box);
        original.setItemMeta(meta);

        if (event.getPlayer() instanceof Player) {
            Player player = (Player) event.getPlayer();
            player.getInventory().setItem(shulkerHolder.slot, original);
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
            if (!isShulker(inventoryItem) || inventoryItem.getItemMeta() == null
                    || !(inventoryItem.getItemMeta() instanceof BlockStateMeta)) {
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

            remaining = null;
            for (ItemStack left : leftovers.values()) {
                remaining = left.clone();
                break;
            }

            if (remaining == null) {
                break;
            }
        }

        if (remaining == null) {
            event.setCancelled(true);
            event.getItem().remove();
            return;
        }

        if (remaining.getAmount() != picked.getAmount()) {
            event.setCancelled(true);
            picked.setAmount(remaining.getAmount());
        }
    }

    private static class ShulkerHolder implements InventoryHolder {
        private final ItemStack shulker;
        private final int slot;

        private ShulkerHolder(ItemStack shulker, int slot) {
            this.shulker = shulker;
            this.slot = slot;
        }

        @Override
        public Inventory getInventory() {
            return null;
        }
    }
}
