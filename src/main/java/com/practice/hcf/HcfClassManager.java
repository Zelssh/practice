package com.practice.hcf;

import com.practice.PracticePlugin;
import com.practice.kit.Kit;
import com.practice.match.Match;
import com.practice.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Clases HCF: se detectan por la armadura completa que lleva el jugador.
 *  - diamond: sin habilidades
 *  - bard: energia + efectos al mantener/clickear items
 *  - rogue: backstab con espada dorada
 *  - archer: marca (tag) con flechas
 * Todo se configura en config.yml > classes.
 */
public class HcfClassManager {

    public static class EffectDef {
        PotionEffectType type;
        int level = 1;
        int duration = 5;     // segundos
        int energy = 0;
        int cooldown = 0;     // segundos
        String target = "SELF";
    }

    public static class ClassDef {
        String name;
        Material[] armor = new Material[4]; // casco, peto, pantalon, botas
        List<EffectDef> passive = new ArrayList<EffectDef>();
        Map<Material, EffectDef> hold = new LinkedHashMap<Material, EffectDef>();
        Map<Material, EffectDef> click = new LinkedHashMap<Material, EffectDef>();
        boolean usesEnergy;
        double maxEnergy = 100;
        double regen = 1.0;
        double range = 20;
        int holdDuration = 6;
        int sharedCooldown = 0;
    }

    private final PracticePlugin plugin;
    private final Map<String, ClassDef> defs = new LinkedHashMap<String, ClassDef>();

    private final Map<UUID, String> current = new HashMap<UUID, String>();
    private final Map<UUID, Double> energy = new HashMap<UUID, Double>();
    private final Map<String, Long> cooldowns = new HashMap<String, Long>();
    private final Map<UUID, Long> tagged = new HashMap<UUID, Long>();
    private int tickCount = 0;

    public HcfClassManager(PracticePlugin plugin) {
        this.plugin = plugin;
        load();
        new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, 10L, 10L);
    }

    // ------------------------------------------------------------------ Carga de config

    public void load() {
        defs.clear();
        ConfigurationSection root = plugin.getConfig().getConfigurationSection("classes");
        if (root == null) return;
        for (String name : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(name);
            ClassDef d = new ClassDef();
            d.name = name.toLowerCase();
            String prefix = s.getString("armor", "DIAMOND").toUpperCase();
            d.armor[0] = Material.getMaterial(prefix + "_HELMET");
            d.armor[1] = Material.getMaterial(prefix + "_CHESTPLATE");
            d.armor[2] = Material.getMaterial(prefix + "_LEGGINGS");
            d.armor[3] = Material.getMaterial(prefix + "_BOOTS");
            d.range = s.getDouble("range", 20);
            d.holdDuration = s.getInt("hold-duration", 6);
            d.sharedCooldown = s.getInt("shared-cooldown", 0);
            if (s.isConfigurationSection("energy")) {
                d.usesEnergy = true;
                d.maxEnergy = s.getDouble("energy.max", 100);
                d.regen = s.getDouble("energy.regen", 1.0);
            }
            for (String str : s.getStringList("passive")) {
                String[] p = str.split(":");
                PotionEffectType t = PotionEffectType.getByName(p[0].toUpperCase());
                if (t == null) continue;
                EffectDef e = new EffectDef();
                e.type = t;
                e.level = p.length > 1 ? parseInt(p[1], 1) : 1;
                d.passive.add(e);
            }
            readItems(s.getConfigurationSection("hold-items"), d.hold);
            readItems(s.getConfigurationSection("click-items"), d.click);
            defs.put(d.name, d);
        }
    }

    private void readItems(ConfigurationSection s, Map<Material, EffectDef> out) {
        if (s == null) return;
        for (String key : s.getKeys(false)) {
            Material m = Material.matchMaterial(key);
            PotionEffectType t = PotionEffectType.getByName(s.getString(key + ".effect", "SPEED").toUpperCase());
            if (m == null || t == null) {
                plugin.getLogger().warning("Item/efecto invalido en classes: " + key);
                continue;
            }
            EffectDef e = new EffectDef();
            e.type = t;
            e.level = s.getInt(key + ".level", 1);
            e.duration = s.getInt(key + ".duration", 5);
            e.energy = s.getInt(key + ".energy", 0);
            e.cooldown = s.getInt(key + ".cooldown", 0);
            e.target = s.getString(key + ".target", "SELF").toUpperCase();
            out.put(m, e);
        }
    }

    private int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    // ------------------------------------------------------------------ Deteccion

    private ClassDef detect(Player p) {
        ItemStack[] a = new ItemStack[]{p.getInventory().getHelmet(), p.getInventory().getChestplate(),
                p.getInventory().getLeggings(), p.getInventory().getBoots()};
        for (ClassDef d : defs.values()) {
            boolean ok = true;
            for (int i = 0; i < 4; i++) {
                if (a[i] == null || d.armor[i] == null || a[i].getType() != d.armor[i]) {
                    ok = false;
                    break;
                }
            }
            if (ok) return d;
        }
        return null;
    }

    public String getClassName(UUID u) {
        String c = current.get(u);
        return c == null ? "-" : Character.toUpperCase(c.charAt(0)) + c.substring(1);
    }

    public int getEnergy(UUID u) {
        Double e = energy.get(u);
        return e == null ? 0 : (int) Math.floor(e);
    }

    public void clear(UUID u) {
        current.remove(u);
        energy.remove(u);
        tagged.remove(u);
        String prefix = u.toString();
        Iterator<String> it = cooldowns.keySet().iterator();
        while (it.hasNext()) {
            if (it.next().startsWith(prefix)) it.remove();
        }
    }

    // ------------------------------------------------------------------ Tick (cada 10 ticks)

    private void tick() {
        tickCount++;
        boolean second = tickCount % 2 == 0;
        for (Match m : plugin.getMatches().all()) {
            if (m.getState() == Match.State.ENDED) continue;
            for (UUID u : new ArrayList<UUID>(m.getAlive())) {
                Player p = Bukkit.getPlayer(u);
                if (p == null) continue;
                // Las clases solo funcionan con kits marcados como "teamfight" (Diamond, Bard, Rogue, Archer...)
                Kit playerKit = m.getKitFor(u);
                ClassDef d = (playerKit != null && playerKit.isTeamfight()) ? detect(p) : null;
                String name = d == null ? null : d.name;
                String old = current.get(u);
                if (old == null ? name != null : !old.equals(name)) {
                    if (old != null && defs.get(old) != null) removePassive(p, defs.get(old));
                    if (name == null) {
                        current.remove(u);
                        energy.remove(u);
                    } else {
                        current.put(u, name);
                        energy.put(u, 0.0);
                        p.sendMessage(Util.color("&aClase activada: &f" + getClassName(u)));
                    }
                }
                if (d == null) continue;

                for (EffectDef e : d.passive) give(p, e.type, e.level, 60);

                if (second) {
                    if (d.usesEnergy) {
                        Double en = energy.get(u);
                        energy.put(u, Math.min(d.maxEnergy, (en == null ? 0 : en) + d.regen));
                    }
                    if (!d.hold.isEmpty()) applyHold(p, d, m);
                }
            }
        }
        // limpiar marcas expiradas
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Long>> it = tagged.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue() < now) it.remove();
        }
    }

    private void removePassive(Player p, ClassDef d) {
        for (EffectDef e : d.passive) p.removePotionEffect(e.type);
    }

    /** Aplica un efecto sin pisar uno mas fuerte que ya tenga el jugador. */
    private void give(Player p, PotionEffectType type, int level, int durationTicks) {
        int amp = Math.max(0, level - 1);
        for (PotionEffect ex : p.getActivePotionEffects()) {
            if (ex.getType().equals(type)) {
                if (ex.getAmplifier() > amp) return;
                if (ex.getAmplifier() == amp && ex.getDuration() >= durationTicks) return;
                break;
            }
        }
        p.addPotionEffect(new PotionEffect(type, durationTicks, amp), true);
    }

    private void applyHold(Player p, ClassDef d, Match m) {
        ItemStack hand = p.getItemInHand();
        if (hand == null) return;
        EffectDef e = d.hold.get(hand.getType());
        if (e == null) return;
        for (Player t : teammates(m, p, d.range)) {
            give(t, e.type, e.level, d.holdDuration * 20);
        }
    }

    private List<Player> teammates(Match m, Player p, double range) {
        List<Player> out = new ArrayList<Player>();
        int team = m.getTeamIndex(p.getUniqueId());
        if (team < 0) return out;
        for (UUID u : m.getTeam(team)) {
            if (!m.isAlive(u)) continue;
            Player t = Bukkit.getPlayer(u);
            if (t == null) continue;
            if (t.equals(p) || (t.getWorld().equals(p.getWorld())
                    && t.getLocation().distanceSquared(p.getLocation()) <= range * range)) {
                out.add(t);
            }
        }
        return out;
    }

    private List<Player> enemies(Match m, Player p, double range) {
        List<Player> out = new ArrayList<Player>();
        int team = m.getTeamIndex(p.getUniqueId());
        if (team < 0) return out;
        for (UUID u : m.getTeam(1 - team)) {
            if (!m.isAlive(u)) continue;
            Player t = Bukkit.getPlayer(u);
            if (t == null) continue;
            if (t.getWorld().equals(p.getWorld())
                    && t.getLocation().distanceSquared(p.getLocation()) <= range * range) {
                out.add(t);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ Click (Bard / Rogue / Archer)

    /** @return true si el item era un item de clase (el evento debe cancelarse). */
    public boolean handleClick(final Player p, final Match m, ItemStack item) {
        final UUID u = p.getUniqueId();
        ClassDef d = defs.get(current.get(u));
        if (d == null || item == null) return false;
        EffectDef e = d.click.get(item.getType());
        if (e == null) return false;
        if (m.getState() != Match.State.ACTIVE) return true;

        long now = System.currentTimeMillis();
        if (d.sharedCooldown > 0) {
            Long until = cooldowns.get(u + ":shared");
            if (until != null && until > now) {
                p.sendMessage(Util.color("&cEspera &f" + ((until - now) / 1000 + 1) + "s &cpara usar otro efecto."));
                return true;
            }
        }
        String itemKey = u + ":" + item.getType().name();
        if (e.cooldown > 0) {
            Long until = cooldowns.get(itemKey);
            if (until != null && until > now) {
                p.sendMessage(Util.color("&cEspera &f" + ((until - now) / 1000 + 1) + "s &cpara volver a usarlo."));
                return true;
            }
        }
        if (d.usesEnergy && e.energy > 0) {
            Double en = energy.get(u);
            double have = en == null ? 0 : en;
            if (have < e.energy) {
                p.sendMessage(Util.color("&cEnergia insuficiente: &f" + (int) have + "&c/&f" + e.energy));
                return true;
            }
            energy.put(u, have - e.energy);
        }

        List<Player> targets;
        if ("TEAM".equals(e.target)) targets = teammates(m, p, d.range);
        else if ("ENEMY".equals(e.target)) targets = enemies(m, p, d.range);
        else {
            targets = new ArrayList<Player>();
            targets.add(p);
        }
        for (Player t : targets) {
            give(t, e.type, e.level, e.duration * 20);
            if (!t.equals(p) && "TEAM".equals(e.target)) {
                t.sendMessage(Util.color("&a" + p.getName() + " &7te dio &f" + e.type.getName() + " " + e.level));
            }
        }
        p.sendMessage(Util.color("&aUsaste &f" + e.type.getName() + " " + e.level + " &7(" + targets.size() + " jugadores)"
                + (d.usesEnergy ? " &8| &eEnergia: " + getEnergy(u) : "")));

        if (item.getAmount() <= 1) p.setItemInHand(null);
        else item.setAmount(item.getAmount() - 1);
        p.updateInventory();

        if (d.sharedCooldown > 0) cooldowns.put(u + ":shared", now + d.sharedCooldown * 1000L);
        if (e.cooldown > 0) cooldowns.put(itemKey, now + e.cooldown * 1000L);

        // Aviso por chat (solo para este jugador) cuando el efecto vuelve a estar disponible
        int cdSecs = Math.max(d.sharedCooldown, e.cooldown);
        if (cdSecs > 0) {
            p.sendMessage(Util.color("&7Cooldown: &c" + cdSecs + "s"));
            final Material mat = item.getType();
            final String label = prettify(mat);
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (!p.isOnline() || m.getState() == Match.State.ENDED || !m.isAlive(u)) return;
                    if (!defs.containsKey(current.get(u))) return;
                    if (getCooldownLeft(u, mat) > 0) return; // lo volvio a usar / sigue en cooldown
                    p.sendMessage(Util.color("&a¡Ya podes usar &f" + label + " &anuevamente!"));
                }
            }.runTaskLater(plugin, cdSecs * 20L + 2L);
        }
        return true;
    }

    private static String prettify(Material m) {
        String[] parts = m.name().toLowerCase().split("_");
        StringBuilder sb = new StringBuilder();
        for (String s : parts) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(s.charAt(0))).append(s.substring(1));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ Datos para el scoreboard

    /** Id de la clase actual (bard, rogue, archer, diamond) o null. */
    public String getClassId(UUID u) {
        return current.get(u);
    }

    public int getMaxEnergy(UUID u) {
        ClassDef d = defs.get(current.get(u));
        return d == null ? 0 : (int) d.maxEnergy;
    }

    /** Segundos de cooldown restantes de un item de la clase actual (0 = listo). */
    public int getCooldownLeft(UUID u, Material mat) {
        ClassDef d = defs.get(current.get(u));
        if (d == null) return 0;
        EffectDef e = d.click.get(mat);
        if (e == null) return 0;
        long now = System.currentTimeMillis();
        long left = 0;
        if (d.sharedCooldown > 0) {
            Long s = cooldowns.get(u + ":shared");
            if (s != null) left = Math.max(left, s - now);
        }
        Long i = cooldowns.get(u + ":" + mat.name());
        if (i != null) left = Math.max(left, i - now);
        return left <= 0 ? 0 : (int) Math.ceil(left / 1000.0);
    }

    // ------------------------------------------------------------------ Rogue: backstab

    /**
     * @return true si fue un backstab (el evento original ya se cancelo y el dano ya se aplico)
     */
    public boolean tryBackstab(final Player attacker, final Player victim, final Match m,
                               org.bukkit.event.entity.EntityDamageEvent event) {
        if (!"rogue".equals(current.get(attacker.getUniqueId()))) return false;
        ConfigurationSection cfg = plugin.getConfig().getConfigurationSection("classes.rogue.backstab");
        if (cfg == null) return false;
        Material sword = Material.matchMaterial(cfg.getString("item", "GOLD_SWORD"));
        final ItemStack hand = attacker.getItemInHand();
        if (hand == null || sword == null || hand.getType() != sword) return false;

        double dot = victim.getLocation().getDirection().dot(attacker.getLocation().getDirection());
        if (dot < cfg.getDouble("behind-dot", 0.35)) return false;

        event.setCancelled(true);
        final int slot = attacker.getInventory().getHeldItemSlot();
        final ItemStack back = hand.clone();
        back.setAmount(1);
        attacker.setItemInHand(null);
        attacker.updateInventory();

        Location l = victim.getLocation();
        victim.getWorld().playEffect(l.clone().add(0, 1, 0), Effect.STEP_SOUND, Material.REDSTONE_BLOCK.getId());

        double dmg = cfg.getDouble("damage", 8.0);
        double newHp = victim.getHealth() - dmg;
        attacker.sendMessage(Util.color("&a¡Backstab a &f" + victim.getName() + "&a!"));
        victim.sendMessage(Util.color("&c¡" + attacker.getName() + " te hizo backstab!"));
        if (newHp <= 0) {
            m.handleDeath(victim, attacker);
        } else {
            victim.setHealth(newHp);
        }

        long delay = cfg.getInt("return-delay-ticks", 60);
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!attacker.isOnline() || !m.isAlive(attacker.getUniqueId())) return;
                ItemStack cur = attacker.getInventory().getItem(slot);
                if (cur == null || cur.getType() == Material.AIR) attacker.getInventory().setItem(slot, back);
                else attacker.getInventory().addItem(back);
                attacker.updateInventory();
            }
        }.runTaskLater(plugin, delay);
        return true;
    }

    // ------------------------------------------------------------------ Archer: tag

    public boolean isArcher(UUID u) {
        return "archer".equals(current.get(u));
    }

    public void tag(Player archer, Player victim) {
        int secs = plugin.getConfig().getInt("classes.archer.archer-tag.duration", 10);
        tagged.put(victim.getUniqueId(), System.currentTimeMillis() + secs * 1000L);
        victim.sendMessage(Util.color("&c¡" + archer.getName() + " te marco! Recibis mas dano por " + secs + "s."));
        archer.sendMessage(Util.color("&aMarcaste a &f" + victim.getName() + " &apor " + secs + "s."));
    }

    public double damageMultiplier(Player victim) {
        Long until = tagged.get(victim.getUniqueId());
        if (until == null || until < System.currentTimeMillis()) return 1.0;
        return plugin.getConfig().getDouble("classes.archer.archer-tag.multiplier", 1.25);
    }
}
