package my.frost.shulker;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Main extends JavaPlugin implements Listener {

    @Override
    public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);

        Bukkit.getConsoleSender().sendMessage("§a[FrostShulkerAuto] Плагин включен.");

        runOptimizationTask();
    }

    private void runOptimizationTask() {
        new BukkitRunnable() {
            @Override
            public void run() {
                for (World world : Bukkit.getWorlds()) {
                    List<Entity> entities = world.getEntities();
                    Map<String, Integer> livingEntityCount = new HashMap<String, Integer>();

                    for (Entity entity : entities) {
                        if (entity instanceof LivingEntity && !(entity instanceof Player)) {
                            String chunkKey = entity.getLocation().getChunk().getX() + ","
                                    + entity.getLocation().getChunk().getZ();
                            Integer previousCount = livingEntityCount.get(chunkKey);
                            int count = previousCount == null ? 1 : previousCount + 1;
                            livingEntityCount.put(chunkKey, count);

                            if (count > 25) {
                                entity.remove();
                                continue;
                            }
                        }

                        if (entity instanceof Item && entity.isValid()) {
                            Item item = (Item) entity;
                            for (Entity nearby : item.getNearbyEntities(3.0, 3.0, 3.0)) {
                                if (nearby instanceof Item && nearby.isValid() && !nearby.equals(item)) {
                                    Item targetItem = (Item) nearby;
                                    if (targetItem.getItemStack().getType() == item.getItemStack().getType()) {
                                        int totalAmount = item.getItemStack().getAmount()
                                                + targetItem.getItemStack().getAmount();
                                        if (totalAmount <= 64) {
                                            item.getItemStack().setAmount(totalAmount);
                                            targetItem.remove();
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }.runTaskTimer(this, 200L, 200L);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        Item newItem = event.getEntity();

        for (Entity entity : newItem.getNearbyEntities(2.0, 2.0, 2.0)) {
            if (entity instanceof Item && entity.isValid()) {
                Item existingItem = (Item) entity;
                if (existingItem.getItemStack().getType() == newItem.getItemStack().getType()) {
                    int amount = existingItem.getItemStack().getAmount()
                            + newItem.getItemStack().getAmount();
                    if (amount <= 64) {
                        existingItem.getItemStack().setAmount(amount);
                        event.setCancelled(true);
                        break;
                    }
                }
            }
        }
    }
}
