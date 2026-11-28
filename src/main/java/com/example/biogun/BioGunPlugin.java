package com.example.biogun;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public class BioGunPlugin extends JavaPlugin implements Listener, CommandExecutor {

    private NamespacedKey bioGunKey;
    private NamespacedKey bioArrowKey;

    @Override
    public void onEnable() {
        bioGunKey = new NamespacedKey(this, "biogun_bow");
        bioArrowKey = new NamespacedKey(this, "biogun_arrow");
        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("biogun") != null) {
            getCommand("biogun").setExecutor(this);
        }
        getLogger().info("BioGunPlugin для 1.21.1 успешно запущен!");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cЭту команду может использовать только игрок!");
            return true;
        }

        ItemStack bow = createBioGun();
        HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(bow);
        if (!leftover.isEmpty()) {
            player.getWorld().dropItemNaturally(player.getLocation(), bow);
        }

        player.sendMessage("§2Вы получили §a«Био-лук»§2! Стреляйте, чтобы разливать ядовитую слизь.");
        player.playSound(player.getLocation(), Sound.ENTITY_SLIME_SQUISH, 1.0f, 1.2f);
        return true;
    }

    private ItemStack createBioGun() {
        ItemStack bow = new ItemStack(Material.BOW, 1);
        bow.addEnchantment(Enchantment.INFINITY, 1);
        ItemMeta meta = bow.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§2Био-лук");
            meta.setLore(Arrays.asList(
                    "§7При попадании разливает ядовитую слизь",
                    "§7в области §a4x4 блока§7.",
                    "§8• Прикосновение отравляет на 3 секунды"
            ));
            meta.getPersistentDataContainer().set(bioGunKey, PersistentDataType.BYTE, (byte) 1);
            bow.setItemMeta(meta);
        }
        return bow;
    }

    private boolean isBioGun(ItemStack item) {
        if (item == null || item.getType() != Material.BOW || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(bioGunKey, PersistentDataType.BYTE);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBowShoot(EntityShootBowEvent event) {
        if (isBioGun(event.getBow()) && event.getProjectile() instanceof AbstractArrow arrow) {
            arrow.getPersistentDataContainer().set(bioArrowKey, PersistentDataType.BYTE, (byte) 1);
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        }
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)) return;
        if (!arrow.getPersistentDataContainer().has(bioArrowKey, PersistentDataType.BYTE)) return;

        Location hitLoc = arrow.getLocation();
        World world = hitLoc.getWorld();
        if (world == null) return;

        arrow.remove();

        // Опускаем центр лужи на поверхность ближайшего твердого блока под точкой попадания
        Location groundLoc = findGround(hitLoc);
        spawnSlimePuddle(groundLoc);
    }

    private Location findGround(Location loc) {
        World world = loc.getWorld();
        if (world == null) return loc;
        Location check = loc.clone();
        for (int i = 0; i < 6; i++) {
            Block blockBelow = check.clone().subtract(0, 0.2, 0).getBlock();
            if (blockBelow.getType().isSolid()) {
                check.setY(blockBelow.getY() + 1.0);
                return check;
            }
            check.subtract(0, 1.0, 0);
        }
        return loc;
    }

    private void spawnSlimePuddle(Location center) {
        World world = center.getWorld();
        if (world == null) return;

        world.playSound(center, Sound.ENTITY_SLIME_SQUISH, 1.5f, 0.7f);
        world.playSound(center, Sound.BLOCK_SLIME_BLOCK_PLACE, 1.2f, 0.9f);

        List<Location> puddlePoints = new ArrayList<>();
        double baseX = Math.floor(center.getX()) - 1.5;
        double baseZ = Math.floor(center.getZ()) - 1.5;
        double y = center.getY() + 0.1;

        for (int dx = 0; dx < 4; dx++) {
            for (int dz = 0; dz < 4; dz++) {
                puddlePoints.add(new Location(world, baseX + dx, y, baseZ + dz));
            }
        }

        new BukkitRunnable() {
            int ticks = 0;
            final int maxTicks = 200;

            @Override
            public void run() {
                if (ticks >= maxTicks) {
                    cancel();
                    return;
                }

                for (Location point : puddlePoints) {
                    world.spawnParticle(Particle.ITEM_SLIME, point, 2, 0.25, 0.05, 0.25, 0);
                }

                // Проверяем всех живых существ в области 4x4 (радиус 2.0 от центра по X и Z)
                for (Entity entity : world.getNearbyEntities(center, 2.0, 2.0, 2.0)) {
                    if (entity instanceof LivingEntity target) {
                        target.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 60, 0, true, true, true));
                    }
                }

                ticks += 5;
            }
        }.runTaskTimer(this, 0L, 5L);
    }
}
