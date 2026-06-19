package com.modforge.voidstep;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

public final class VoidstepDaggersPlugin extends JavaPlugin implements Listener, CommandExecutor {
    private static final long BLINK_COOLDOWN_MS = 4_000;
    private static final double BLINK_RANGE = 7.0;

    private NamespacedKey daggerKey;
    private NamespacedKey recipeKey;
    private final Map<UUID, Long> cooldowns = new HashMap<>();

    @Override
    public void onEnable() {
        daggerKey = new NamespacedKey(this, "voidstep_dagger");
        recipeKey = new NamespacedKey(this, "voidstep_daggers_recipe");

        Bukkit.getPluginManager().registerEvents(this, this);
        registerRecipe();

        if (getCommand("voidstep") != null) {
            getCommand("voidstep").setExecutor(this);
        }
    }

    @Override
    public void onDisable() {
        cooldowns.clear();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can receive Voidstep Daggers.");
            return true;
        }

        player.getInventory().addItem(createDagger());
        player.getInventory().addItem(createDagger());
        player.sendMessage(ChatColor.DARK_PURPLE + "Voidstep Daggers added to your inventory.");
        return true;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }

        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();
        if (!isDagger(player.getInventory().getItemInMainHand())) {
            return;
        }

        event.setCancelled(true);
        long now = System.currentTimeMillis();
        long lastBlink = cooldowns.getOrDefault(player.getUniqueId(), 0L);
        long remaining = BLINK_COOLDOWN_MS - (now - lastBlink);

        if (remaining > 0) {
            player.sendActionBar(ChatColor.RED + "Voidstep recharging: " + String.format("%.1f", remaining / 1000.0) + "s");
            return;
        }

        cooldowns.put(player.getUniqueId(), now);
        blink(player);
    }

    @EventHandler
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) {
            return;
        }

        if (!(event.getEntity() instanceof LivingEntity target)) {
            return;
        }

        if (!isDagger(player.getInventory().getItemInMainHand())) {
            return;
        }

        Vector targetFacing = target.getLocation().getDirection().normalize();
        Vector attackerDirection = player.getLocation().toVector().subtract(target.getLocation().toVector()).normalize();
        boolean behindTarget = targetFacing.dot(attackerDirection) < -0.35;

        if (behindTarget) {
            event.setDamage(event.getDamage() + 6.0);
            player.getWorld().spawnParticle(Particle.SQUID_INK, target.getLocation().add(0, 1.0, 0), 20, 0.3, 0.4, 0.3, 0.02);
            player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.5f);
            player.sendActionBar(ChatColor.DARK_PURPLE + "Backstab!");
        }
    }

    private void blink(Player player) {
        Location start = player.getLocation();
        Location destination = start.clone().add(start.getDirection().normalize().multiply(BLINK_RANGE));
        destination.setY(Math.max(destination.getWorld().getMinHeight() + 1, destination.getY()));

        player.getWorld().spawnParticle(Particle.SQUID_INK, start.add(0, 0.8, 0), 45, 0.45, 0.45, 0.45, 0.04);
        player.teleport(destination);
        player.getWorld().spawnParticle(Particle.PORTAL, player.getLocation().add(0, 0.8, 0), 70, 0.45, 0.6, 0.45, 0.08);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.85f, 1.25f);

        for (Entity nearby : player.getNearbyEntities(2.5, 2.5, 2.5)) {
            if (nearby instanceof LivingEntity target && !target.equals(player)) {
                target.damage(5.0, player);
            }
        }
    }

    private void registerRecipe() {
        ItemStack result = createDagger();
        result.setAmount(2);
        ShapedRecipe recipe = new ShapedRecipe(recipeKey, result);
        recipe.shape(" E ", " N ", " S ");
        recipe.setIngredient('E', Material.ENDER_PEARL);
        recipe.setIngredient('N', Material.NETHERITE_SCRAP);
        recipe.setIngredient('S', Material.STICK);
        Bukkit.addRecipe(recipe);
    }

    private ItemStack createDagger() {
        ItemStack item = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.DARK_PURPLE + "" + ChatColor.BOLD + "Voidstep Dagger");
        meta.setLore(java.util.List.of(
                ChatColor.GRAY + "Right-click to blink forward.",
                ChatColor.GRAY + "Strike from behind for bonus backstab damage.",
                ChatColor.DARK_GRAY + "Craftable ModForge weapon"));
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        meta.getPersistentDataContainer().set(daggerKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isDagger(ItemStack item) {
        if (item == null || item.getType() != Material.NETHERITE_SWORD || !item.hasItemMeta()) {
            return false;
        }

        Byte marker = item.getItemMeta().getPersistentDataContainer().get(daggerKey, PersistentDataType.BYTE);
        return marker != null && marker == (byte) 1;
    }
}
