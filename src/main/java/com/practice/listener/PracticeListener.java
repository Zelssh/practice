package com.practice.listener;

import com.practice.PracticePlugin;
import com.practice.arena.Arena;
import com.practice.arena.ArenaType;
import com.practice.kit.Kit;
import com.practice.lobby.ClassMenu;
import com.practice.lobby.KitMenu;
import com.practice.lobby.MapMenu;
import com.practice.match.Match;
import com.practice.party.Party;
import com.practice.profile.PlayerState;
import com.practice.profile.Profile;
import com.practice.queue.QueueMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import com.practice.lobby.EditorMenu;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType.SlotType;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class PracticeListener implements Listener {

    private final PracticePlugin plugin;
    private final Map<UUID, Long> pearlCooldown = new HashMap<UUID, Long>();

    public PracticeListener(PracticePlugin plugin) {
        this.plugin = plugin;
    }

    private boolean frozen(Player p) {
        return plugin.getStaff().isFrozen(p.getUniqueId());
    }

    private boolean isBuilder(Player p) {
        return p.getGameMode() == GameMode.CREATIVE && p.hasPermission("practice.build");
    }

    /** Match UHC activo en el que el jugador esta vivo (donde se puede construir), o null. */
    private Match uhcMatch(Player p) {
        Profile pr = plugin.getProfiles().get(p);
        if (pr.getState() != PlayerState.MATCH) return null;
        Match m = pr.getMatch();
        if (m == null || !m.isAlive(p.getUniqueId()) || m.getState() != Match.State.ACTIVE) return null;
        return m.getArena().getType() == ArenaType.UHC ? m : null;
    }

    // ------------------------------------------------------------------ Join / Quit

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        final Player p = e.getPlayer();
        if (plugin.getConfig().getBoolean("hide-join-quit-messages", true)) e.setJoinMessage(null);
        plugin.getProfiles().get(p);
        plugin.getLobby().sendToLobby(p);
        new BukkitRunnable() {
            @Override
            public void run() {
                if (p.isOnline()) plugin.getLobby().refreshVisibility(p);
            }
        }.runTaskLater(plugin, 5L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (plugin.getConfig().getBoolean("hide-join-quit-messages", true)) e.setQuitMessage(null);
        Profile pr = plugin.getProfiles().get(p);
        plugin.getStaff().onQuit(p);

        plugin.getQueues().remove(p.getUniqueId());
        if (pr.getState() == PlayerState.QUEUE && pr.isQueueTeam()) {
            plugin.getQueues().cancelParty(plugin.getParties().get(p), true);
        }
        if (pr.getMatch() != null) pr.getMatch().handleQuit(p);

        Party party = plugin.getParties().get(p);
        if (party != null) {
            plugin.getParties().removeMember(party, p.getUniqueId(), p.getName() + " se desconecto y salio de la party.");
        }
        pearlCooldown.remove(p.getUniqueId());
        plugin.getClasses().clear(p.getUniqueId());
        plugin.getScoreboards().remove(p);
        plugin.getProfiles().unload(p.getUniqueId());
    }

    // ------------------------------------------------------------------ Dano / muerte

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        Player victim = (Player) e.getEntity();
        // Congelados: no reciben ni hacen dano
        if (frozen(victim)) {
            e.setCancelled(true);
            return;
        }
        if (e instanceof EntityDamageByEntityEvent) {
            Entity dm = ((EntityDamageByEntityEvent) e).getDamager();
            if (dm instanceof Projectile && ((Projectile) dm).getShooter() instanceof Player) dm = (Player) ((Projectile) dm).getShooter();
            if (dm instanceof Player && frozen((Player) dm)) {
                e.setCancelled(true);
                return;
            }
        }
        Profile pv = plugin.getProfiles().get(victim);
        Match m = pv.getMatch();

        // Fuera de un match vivo: sin dano
        if (pv.getState() != PlayerState.MATCH || m == null || !m.isAlive(victim.getUniqueId())) {
            e.setCancelled(true);
            if (e.getCause() == EntityDamageEvent.DamageCause.VOID) {
                if (m != null) victim.teleport(m.getArena().getSpawn1());
                else victim.teleport(plugin.getLobby().getLobbyLocation());
            }
            return;
        }
        if (m.getState() != Match.State.ACTIVE) {
            e.setCancelled(true);
            return;
        }

        // Atacante (directo o por proyectil)
        Player attacker = null;
        Entity damager = null;
        if (e instanceof EntityDamageByEntityEvent) {
            damager = ((EntityDamageByEntityEvent) e).getDamager();
            if (damager instanceof Player) {
                attacker = (Player) damager;
            } else if (damager instanceof Projectile) {
                Object shooter = ((Projectile) damager).getShooter();
                if (shooter instanceof Player) attacker = (Player) shooter;
            }
        }

        Kit.Rule rule = m.getRule();

        if (attacker != null && !attacker.equals(victim)) {
            Profile pa = plugin.getProfiles().get(attacker);
            if (pa.getMatch() != m || !m.isAlive(attacker.getUniqueId())
                    || m.getTeamIndex(attacker.getUniqueId()) == m.getTeamIndex(victim.getUniqueId())) {
                e.setCancelled(true); // espectador o friendly fire
                return;
            }
            m.recordDamage(victim.getUniqueId(), attacker.getUniqueId());

            if (rule == Kit.Rule.NORMAL) {
                // Rogue: backstab (solo melee)
                if (damager instanceof Player && plugin.getClasses().tryBackstab(attacker, victim, m, e)) {
                    return;
                }
                // Archer: tag con flecha
                if (damager instanceof Arrow && plugin.getClasses().isArcher(attacker.getUniqueId())) {
                    plugin.getClasses().tag(attacker, victim);
                }
            }
        }

        // Sumo / Boxing: no hay dano, solo knockback
        if (rule != Kit.Rule.NORMAL) {
            if (attacker == null || attacker.equals(victim)) {
                e.setCancelled(true); // sin dano ambiental
                return;
            }
            if (rule == Kit.Rule.BOXING && damager instanceof Player) m.registerHit(attacker);
            e.setDamage(0.0);
            return;
        }

        // Marca de archer: mas dano recibido
        double mult = plugin.getClasses().damageMultiplier(victim);
        if (mult != 1.0) e.setDamage(e.getDamage() * mult);

        // Dano letal -> en lugar de morir, pasa a espectador
        if (victim.getHealth() - e.getFinalDamage() <= 0) {
            e.setCancelled(true);
            m.handleDeath(victim, attacker);
        }
    }

    /** Por si algo mata al jugador igualmente (comando /kill, etc). */
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        e.setDeathMessage(null);
        e.getDrops().clear();
        e.setDroppedExp(0);
        Player p = e.getEntity();
        Profile pr = plugin.getProfiles().get(p);
        Match m = pr.getMatch();
        if (m != null && m.isAlive(p.getUniqueId())) m.handleDeath(p, p.getKiller());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        final Player p = e.getPlayer();
        Profile pr = plugin.getProfiles().get(p);
        final Match m = pr.getMatch();
        if (m != null) {
            e.setRespawnLocation(m.getArena().getSpawn1());
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (p.isOnline()) m.makeGhost(p, m.getArena().getSpawn1());
                }
            }.runTaskLater(plugin, 2L);
        } else {
            e.setRespawnLocation(plugin.getLobby().getLobbyLocation());
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (p.isOnline()) plugin.getLobby().sendToLobby(p);
                }
            }.runTaskLater(plugin, 2L);
        }
    }

    // ------------------------------------------------------------------ Movimiento

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        Profile pr = plugin.getProfiles().peek(p.getUniqueId());
        if (pr == null || pr.getState() != PlayerState.MATCH) return;
        Match m = pr.getMatch();
        if (m == null || !m.isAlive(p.getUniqueId())) return;

        Location from = e.getFrom();
        Location to = e.getTo();

        // Cuenta regresiva: congelado
        if (m.getState() == Match.State.COUNTDOWN) {
            if (from.getX() != to.getX() || from.getZ() != to.getZ()) {
                Location f = from.clone();
                f.setYaw(to.getYaw());
                f.setPitch(to.getPitch());
                e.setTo(f);
            }
            return;
        }

        // Sumo: pierde al tocar agua/lava o caer de la plataforma
        if (m.getState() == Match.State.ACTIVE && m.getRule() == Kit.Rule.SUMO) {
            if (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY()
                    && from.getBlockZ() == to.getBlockZ()) return;
            Material t = to.getBlock().getType();
            boolean liquid = t == Material.WATER || t == Material.STATIONARY_WATER
                    || t == Material.LAVA || t == Material.STATIONARY_LAVA;
            double minY = Math.min(m.getArena().getSpawn1().getY(), m.getArena().getSpawn2().getY())
                    - plugin.getConfig().getDouble("sumo.fall-depth", 6.0);
            if (liquid || to.getY() < minY) m.handleDeath(p, null);
        }
    }

    // ------------------------------------------------------------------ Interaccion

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (frozen(e.getPlayer())) {
            e.setCancelled(true);
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
            if (e.getAction() == Action.LEFT_CLICK_BLOCK || e.getAction() == Action.PHYSICAL) {
                Profile pr0 = plugin.getProfiles().get(e.getPlayer());
                if (pr0.getState() != PlayerState.MATCH && !isBuilder(e.getPlayer())) e.setCancelled(true);
            }
            return;
        }
        Player p = e.getPlayer();
        Profile pr = plugin.getProfiles().get(p);
        ItemStack item = e.getItem();

        // Lobby / party / cola / espectador
        if (pr.getState() != PlayerState.MATCH || pr.isGhost()) {
            String section = pr.getState() == PlayerState.LOBBY ? plugin.getLobby().lobbySection(p)
                    : pr.getState() == PlayerState.QUEUE ? "queue"
                    : pr.getState() == PlayerState.EDITOR ? "editor" : "spectate";
            String action = item != null ? plugin.getLobby().getAction(p, section) : null;
            // Un admin en creativo solo conserva su interaccion normal si NO es un item de la hotbar
            if (action == null && isBuilder(p)) return;
            e.setCancelled(true);
            if (action != null) plugin.getLobby().handleAction(p, action);

            // El cliente "adelanta" equipar la armadura al click derecho (ej. el peto de oro de TeamFight Kits).
            // Como el servidor lo cancela, hay que resincronizar el inventario para que no quede duplicado.
            p.updateInventory();
            final Player fp = p;
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (fp.isOnline()) fp.updateInventory();
                }
            }.runTaskLater(plugin, 2L);
            return;
        }

        // Dentro del match (vivo)
        Match m = pr.getMatch();
        if (m == null || item == null) return;

        if (item.getType() == Material.ENDER_PEARL) {
            if (m.getArena().getType() == ArenaType.CITADEL) {
                e.setCancelled(true);
                plugin.msg(p, "&cLas ender pearls estan deshabilitadas en Citadel.");
                p.updateInventory();
                return;
            }
            if (m.getState() != Match.State.ACTIVE) {
                e.setCancelled(true);
                return;
            }
            int cd = plugin.getConfig().getInt("ender-pearl-cooldown", 16);
            if (cd > 0) {
                long now = System.currentTimeMillis();
                Long until = pearlCooldown.get(p.getUniqueId());
                if (until != null && until > now) {
                    e.setCancelled(true);
                    plugin.msg(p, "&cEnder pearl en cooldown: &f" + ((until - now) / 1000 + 1) + "s");
                    p.updateInventory();
                    return;
                }
                pearlCooldown.put(p.getUniqueId(), now + cd * 1000L);
            }
            return;
        }

        if (plugin.getClasses().handleClick(p, m, item)) {
            e.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ Menus / inventario

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player)) return;
        Player p = (Player) e.getWhoClicked();
        Object holder = e.getInventory().getHolder();
        if (frozen(p)) {
            e.setCancelled(true);
            return;
        }

        // Editor de kits (menu con botones arriba, tu inventario abajo)
        if (holder instanceof EditorMenu) {
            int raw = e.getRawSlot();
            int topSize = e.getInventory().getSize();
            if (e.isShiftClick() || e.getClick() == ClickType.DOUBLE_CLICK || raw < 0) {
                e.setCancelled(true);
                return;
            }
            if (raw < topSize) {
                e.setCancelled(true);
                plugin.getKitEditor().handleClick(p, raw);
            }
            return; // clicks en tu inventario (abajo): permitidos
        }

        if (holder instanceof KitMenu) {
            e.setCancelled(true);
            KitMenu menu = (KitMenu) holder;
            int raw = e.getRawSlot();
            if (raw < 0 || raw >= e.getInventory().getSize()) return;
            Kit kit = menu.getSlots().get(raw);
            if (kit == null) return;
            p.closeInventory();
            if (menu.getMode() == QueueMode.EDIT) plugin.getKitEditor().open(p, kit);
            else if (menu.getMode() == QueueMode.DUO) plugin.getQueues().joinDuo(p, kit);
            else plugin.getQueues().join(p, kit, menu.getMode() == QueueMode.RANKED);
            return;
        }

        if (holder instanceof MapMenu) {
            e.setCancelled(true);
            MapMenu menu = (MapMenu) holder;
            int raw = e.getRawSlot();
            if (raw < 0 || raw >= e.getInventory().getSize()) return;
            Arena arena = menu.getSlots().get(raw);
            if (arena == null) return;
            p.closeInventory();
            plugin.getParties().startTeamFight(p, arena);
            return;
        }

        if (holder instanceof ClassMenu) {
            e.setCancelled(true);
            ClassMenu menu = (ClassMenu) holder;
            int raw = e.getRawSlot();
            if (raw < 0 || raw >= e.getInventory().getSize()) return;
            UUID target = menu.getSlots().get(raw);
            Party party = plugin.getParties().get(p);
            if (target == null || party == null || !party.isLeader(p.getUniqueId()) || !party.getMembers().contains(target)) return;
            plugin.getParties().cycleClass(party, target, !e.isRightClick());
            e.getInventory().setItem(raw, plugin.getLobby().buildHead(party, target));
            return;
        }

        Profile pr = plugin.getProfiles().get(p);

        // Editor de kits: solo se pueden mover items del inventario/hotbar
        if (pr.getState() == PlayerState.EDITOR) {
            SlotType st = e.getSlotType();
            if (e.isShiftClick() || st == SlotType.ARMOR || st == SlotType.CRAFTING
                    || st == SlotType.RESULT || st == SlotType.OUTSIDE) {
                e.setCancelled(true);
            }
            return;
        }

        if ((pr.getState() != PlayerState.MATCH || pr.isGhost()) && !isBuilder(p)) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player)) return;
        Player p = (Player) e.getWhoClicked();
        if (frozen(p)) {
            e.setCancelled(true);
            return;
        }
        if (e.getInventory().getHolder() instanceof EditorMenu) {
            for (Integer raw : e.getRawSlots()) {
                if (raw < e.getInventory().getSize()) {
                    e.setCancelled(true);
                    return;
                }
            }
            return;
        }
        Profile pr = plugin.getProfiles().get(p);
        if (pr.getState() == PlayerState.EDITOR) {
            for (Integer raw : e.getRawSlots()) {
                if (raw < 9) { // resultado/crafteo/armadura
                    e.setCancelled(true);
                    return;
                }
            }
        } else if ((pr.getState() != PlayerState.MATCH || pr.isGhost()) && !isBuilder(p)) {
            e.setCancelled(true);
        }
    }

    /**
     * Al cerrar un menu del plugin se resincroniza el inventario: el cliente "adelanta" equipar la armadura al
     * hacer click derecho a un item como el peto de oro de TeamFight Kits, y mientras el menu esta abierto el
     * servidor no puede corregirlo. Asi no queda el peto duplicado/equipado.
     */
    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player)) return;
        final Player p = (Player) e.getPlayer();
        Object h = e.getInventory().getHolder();
        boolean ours = h instanceof KitMenu || h instanceof MapMenu || h instanceof ClassMenu || h instanceof EditorMenu;
        if (!ours) return;

        if (h instanceof EditorMenu && !((EditorMenu) h).isDone()) {
            // cerro el menu sin guardar = cancelar
            ((EditorMenu) h).setDone(true);
            if (plugin.getProfiles().get(p).getState() == PlayerState.EDITOR) {
                plugin.msg(p, "&eEdicion cancelada (no se guardo nada).");
                plugin.getKitEditor().exit(p);
            }
        }
        new BukkitRunnable() {
            @Override
            public void run() {
                if (p.isOnline()) p.updateInventory();
            }
        }.runTaskLater(plugin, 1L);
    }

    /** En TeamFights no se pueden comer manzanas doradas. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onConsume(PlayerItemConsumeEvent e) {
        if (e.getItem() == null || e.getItem().getType() != Material.GOLDEN_APPLE) return;
        Player p = e.getPlayer();
        Profile pr = plugin.getProfiles().get(p);
        Match m = pr.getMatch();
        if (pr.getState() != PlayerState.MATCH || m == null) return;
        Kit k = m.getKitFor(p.getUniqueId());
        if (k != null && k.isTeamfight()) {
            e.setCancelled(true);
            plugin.msg(p, "&cLas manzanas doradas estan deshabilitadas en TeamFights.");
            p.updateInventory();
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (frozen(e.getPlayer())) {
            e.setCancelled(true);
            return;
        }
        Profile pr = plugin.getProfiles().get(e.getPlayer());
        if ((pr.getState() != PlayerState.MATCH || pr.isGhost()) && !isBuilder(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onPickup(PlayerPickupItemEvent e) {
        if (frozen(e.getPlayer())) {
            e.setCancelled(true);
            return;
        }
        Profile pr = plugin.getProfiles().get(e.getPlayer());
        if ((pr.getState() != PlayerState.MATCH || pr.isGhost()) && !isBuilder(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        Profile pr = plugin.getProfiles().get((Player) e.getEntity());
        if (pr.getState() != PlayerState.MATCH || pr.isGhost()) {
            e.setCancelled(true);
            return;
        }
        Match m = pr.getMatch();
        if (m != null && m.getRule() != Kit.Rule.NORMAL) e.setCancelled(true); // Sumo/Boxing sin hambre
    }

    // ------------------------------------------------------------------ Bloques (arenas UHC)

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        if (frozen(e.getPlayer())) {
            e.setCancelled(true);
            return;
        }
        Player p = e.getPlayer();
        if (isBuilder(p)) return;
        Match m = uhcMatch(p);
        if (m != null) {
            m.recordBlock(e.getBlockReplacedState()); // guarda el bloque original para reiniciar el mapa
            return;
        }
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        if (frozen(e.getPlayer())) {
            e.setCancelled(true);
            return;
        }
        Player p = e.getPlayer();
        if (isBuilder(p)) return;
        Match m = uhcMatch(p);
        // Solo se pueden romper bloques colocados durante el match
        if (m != null && m.isTracked(e.getBlock())) return;
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (frozen(e.getPlayer())) {
            e.setCancelled(true);
            return;
        }
        Player p = e.getPlayer();
        if (isBuilder(p)) return;
        Match m = uhcMatch(p);
        if (m != null) {
            Block target = e.getBlockClicked().getRelative(e.getBlockFace());
            m.recordBlock(target.getState());
            return;
        }
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (frozen(e.getPlayer())) {
            e.setCancelled(true);
            return;
        }
        Player p = e.getPlayer();
        if (isBuilder(p)) return;
        Match m = uhcMatch(p);
        if (m != null && m.isTracked(e.getBlockClicked())) return;
        e.setCancelled(true);
    }

    /** Agua/lava que se esparce: se registra para poder reiniciar el mapa UHC. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        Block to = e.getToBlock();
        Match m = plugin.getMatches().findUhcMatchAt(to.getLocation());
        if (m != null) m.recordBlock(to.getState());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        Match m = plugin.getMatches().findUhcMatchAt(e.getBlock().getLocation());
        if (m != null) m.recordBlock(e.getBlock().getState());
    }

    @EventHandler
    public void onBurn(BlockBurnEvent e) {
        if (plugin.getMatches().findUhcMatchAt(e.getBlock().getLocation()) != null) e.setCancelled(true);
    }
}
