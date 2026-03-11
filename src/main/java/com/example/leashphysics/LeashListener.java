package com.example.leashphysics;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class LeashListener implements Listener {
    
    private final LeashPhysicsPlugin plugin;
    private final Map<UUID, RabbitData> leashRabbits = new HashMap<>();
    private Object physicsTask;
    
    public LeashListener(LeashPhysicsPlugin plugin) {
        this.plugin = plugin;
        startPhysicsLoop();
    }
    
    @EventHandler
    public void onPlayerRightClickWithLeash(PlayerInteractEntityEvent event) {
        try {
            // 只处理主手交互
            if (event.getHand() != EquipmentSlot.HAND) return;
            
            Player player1 = event.getPlayer();
            ItemStack item = player1.getInventory().getItemInMainHand();
            
            // 检查是否是拴绳
            if (item.getType() != Material.LEAD) return;
            
            // 检查目标是否是玩家
            if (!(event.getRightClicked() instanceof Player player2)) return;
            
            event.setCancelled(true);
            
            // 使用合适的调度器创建兔子（避免在事件线程中直接操作实体）
            if (isFolia()) {
                player1.getScheduler().run(plugin, task -> {
                    createInvisibleRabbit(player1, player2);
                }, null);
            } else {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    createInvisibleRabbit(player1, player2);
                });
            }
        } catch (Exception e) {
            plugin.getLogger().warning("处理拴绳事件时出错: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    private void createInvisibleRabbit(Player player1, Player player2) {
        Location playerLoc = player2.getLocation();
        

        
        // 在玩家2的碰撞箱内生成兔子
        Rabbit rabbit = player2.getWorld().spawn(playerLoc, Rabbit.class, r -> {
            r.setAI(false);
            r.setSilent(true);
            r.setGravity(false);
            r.setInvulnerable(true);
            r.setCollidable(false);
            r.setInvisible(true);
            
            // 应用隐身效果（无粒子）
            r.addPotionEffect(new PotionEffect(
                PotionEffectType.INVISIBILITY, 
                Integer.MAX_VALUE, 
                1, 
                false,  // 环境效果
                false   // 无粒子
            ));
            
            // 调整兔子位置使其完全在玩家内部（使用异步传送）
            // 将兔子放在玩家碰撞箱的中心位置（大约在玩家脚部上方0.9格）
            Location finalLoc = playerLoc.clone().add(0, 0.9, 0);
            if (isFolia()) {
                r.teleportAsync(finalLoc);
            } else {
                r.teleport(finalLoc);
            }
        });
        
        // 玩家1用拴绳拴住兔子
        // 注意：setLeashHolder只有一个参数（Entity），没有异步版本
        rabbit.setLeashHolder(player1);
        
        // 存储数据
        RabbitData data = new RabbitData(rabbit.getUniqueId(), player2.getUniqueId(), player1.getUniqueId());
        leashRabbits.put(rabbit.getUniqueId(), data);
        
        // 给玩家发送提示
        player1.sendMessage("§a已将拴绳连接到" + player2.getName() + "！");
        player2.sendMessage("§e" + player1.getName() + "用拴绳连接了你！");
    }
    
    private void startPhysicsLoop() {
        // 使用合适的调度器（Folia或Paper）
        if (isFolia()) {
            // Folia：使用全局调度器，但在每个实体的区域线程中执行物理计算
            physicsTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, task -> {
                // 在全局调度器中只收集数据，不访问实体
                for (RabbitData data : leashRabbits.values()) {
                    // 获取实体的位置（如果实体存在）
                    Entity rabbit = Bukkit.getEntity(data.rabbitId);
                    Player player2 = Bukkit.getPlayer(data.player2Id);
                    Player player1 = Bukkit.getPlayer(data.player1Id);
                    
                    if (rabbit == null || player2 == null || player1 == null) {
                        // 清理无效数据（在正确的线程中）
                        if (rabbit != null) {
                            rabbit.getScheduler().run(plugin, cleanupTask -> {
                                rabbit.remove();
                            }, null);
                        }
                        continue;
                    }
                    
                    // 在兔子的区域线程中执行物理计算
                    rabbit.getScheduler().run(plugin, physicsTask -> {
                        applyPhysicsForEntity(rabbit, player1, player2, data);
                    }, null);
                }
            }, 1L, 1L);
        } else {
            // Paper使用标准调度器
            physicsTask = Bukkit.getScheduler().runTaskTimer(plugin, this::applyPhysics, 1L, 1L);
        }
    }
    
    private void applyPhysics() {
        // Paper版本：直接访问实体
        for (RabbitData data : leashRabbits.values()) {
            Entity rabbit = Bukkit.getEntity(data.rabbitId);
            Player player2 = Bukkit.getPlayer(data.player2Id);
            Player player1 = Bukkit.getPlayer(data.player1Id);
            
            if (rabbit == null || player2 == null || player1 == null) {
                // 清理无效数据
                if (rabbit != null) rabbit.remove();
                continue;
            }
            
            // 检查兔子是否是LivingEntity
            if (!(rabbit instanceof org.bukkit.entity.LivingEntity)) {
                rabbit.remove();
                leashRabbits.remove(data.rabbitId);
                continue;
            }
            
            org.bukkit.entity.LivingEntity livingRabbit = (org.bukkit.entity.LivingEntity) rabbit;
            
            // 检查拴绳是否还存在
            if (!livingRabbit.isLeashed()) {
                rabbit.remove();
                leashRabbits.remove(data.rabbitId);
                continue;
            }
            
            // 检查拴绳持有者是否为null
            if (livingRabbit.getLeashHolder() == null) {
                rabbit.remove();
                leashRabbits.remove(data.rabbitId);
                continue;
            }
            
            // 胡克定律物理计算
            applyHookeLawPhysics(rabbit, player1, player2, data);
        }
    }
    
    private void applyPhysicsForEntity(Entity rabbit, Player player1, Player player2, RabbitData data) {
        // Folia版本：在正确的区域线程中执行
        if (rabbit == null || player2 == null || player1 == null) {
            // 清理无效数据
            if (rabbit != null) rabbit.remove();
            leashRabbits.remove(data.rabbitId);
            return;
        }
        
        // 检查兔子是否是LivingEntity
        if (!(rabbit instanceof org.bukkit.entity.LivingEntity)) {
            rabbit.remove();
            leashRabbits.remove(data.rabbitId);
            return;
        }
        
        org.bukkit.entity.LivingEntity livingRabbit = (org.bukkit.entity.LivingEntity) rabbit;
        
        // 检查拴绳是否还存在
        if (!livingRabbit.isLeashed()) {
            rabbit.remove();
            leashRabbits.remove(data.rabbitId);
            return;
        }
        
        // 检查拴绳持有者是否为null
        if (livingRabbit.getLeashHolder() == null) {
            rabbit.remove();
            leashRabbits.remove(data.rabbitId);
            return;
        }
        
        // 胡克定律物理计算
        applyHookeLawPhysics(rabbit, player1, player2, data);
    }
    
    private void applyHookeLawPhysics(Entity rabbit, Player player1, Player player2, RabbitData data) {
        Location player2Loc = player2.getLocation();
        
        // 让兔子始终保持在player2的碰撞箱内（跟随player2同步运动）
        // 计算player2的碰撞箱中心位置（大约在玩家脚部上方0.9格）
        // 使用player2的精确位置，确保兔子完全在玩家内部
        Location rabbitTargetLoc = player2Loc.clone().add(0, 0.9, 0);
        
        // 立即将兔子传送到player2的位置（保持同步）
        // 使用异步传送避免阻塞
        if (isFolia()) {
            rabbit.teleportAsync(rabbitTargetLoc);
        } else {
            rabbit.teleport(rabbitTargetLoc);
        }
        
        // 直接检测拴着兔子的拴绳另一端拴在哪个实体上
        Entity leashHolder = null;
        if (rabbit instanceof LivingEntity) {
            LivingEntity livingRabbit = (LivingEntity) rabbit;
            leashHolder = livingRabbit.getLeashHolder();
        }
        
        // 如果无法获取拴绳持有者，使用玩家1作为默认目标
        if (leashHolder == null) {
            leashHolder = player1;
        }
        
        // 计算兔子和拴绳持有者的距离（拴绳长度）
        Location leashHolderLoc = leashHolder.getLocation();
        double distance = rabbitTargetLoc.distance(leashHolderLoc);
        
        // 胡克定律参数
        double restLength = 6.0; // 绳子自然长度（方块） - 从3格改为6格
        double k = 0.5; // 弹性系数（增加一些力度）
        
        // 如果距离小于6格，不施加力
        if (distance < restLength) return;
        
        // 计算方向向量（从兔子指向拴绳持有者）
        Vector direction = leashHolderLoc.toVector().subtract(rabbitTargetLoc.toVector()).normalize();
        
        // 胡克定律：F = -k * (x - restLength)
        double forceMagnitude = k * (distance - restLength);
        
        // 限制最大力
        forceMagnitude = Math.min(forceMagnitude, 2.0);
        
        // 应用力到player2（通过兔子传递拉力）
        Vector force = direction.multiply(forceMagnitude);
        
        // 给player2一个速度（模拟拉力）
        Vector currentVelocity = player2.getVelocity();
        Vector newVelocity = currentVelocity.add(force.multiply(0.15)); // 缩放因子
        
        // 限制最大速度
        if (newVelocity.length() > 1.2) {
            newVelocity.normalize().multiply(1.2);
        }
        
        player2.setVelocity(newVelocity);
        
        // 显示绳子拉伸粒子效果（当绳子被拉伸时） - 已移除粒子特效
        // if (distance > restLength + 1) {
        //     // 在兔子和拴绳持有者之间显示粒子
        //     Vector particleDir = leashHolderLoc.toVector().subtract(rabbitTargetLoc.toVector());
        //     double particleDistance = particleDir.length();
        //     particleDir.normalize();
        //     
        //     // 沿着绳子显示多个粒子
        //     for (int i = 0; i < 5; i++) {
        //         double ratio = (i + 1) / 6.0;
        //         Location particleLoc = rabbitTargetLoc.clone().add(particleDir.clone().multiply(particleDistance * ratio));
        //         player2.getWorld().spawnParticle(
        //             Particle.CRIT,
        //             particleLoc,
        //             1,
        //             0, 0, 0,
        //             0
        //         );
        //     }
        // }
    }
    
    private boolean isFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
    
    /**
     * 清理所有兔子数据
     */
    public void cleanup() {
        if (physicsTask != null) {
            if (physicsTask instanceof BukkitTask) {
                ((BukkitTask) physicsTask).cancel();
            } else if (physicsTask instanceof ScheduledTask) {
                ((ScheduledTask) physicsTask).cancel();
            }
        }
        
        // 清理所有兔子
        for (RabbitData data : leashRabbits.values()) {
            Entity rabbit = Bukkit.getEntity(data.rabbitId);
            if (rabbit != null) {
                // 直接移除实体，不注册新任务（插件可能已禁用）
                rabbit.remove();
            }
        }
        leashRabbits.clear();
    }
    
    /**
     * 解除玩家牵着的所有拴绳（玩家作为player1时）
     * @param playerId 玩家的UUID
     * @return 解除的拴绳数量
     */
    public int unleashForPlayer(UUID playerId) {
        int count = 0;
        List<UUID> rabbitsToRemove = new ArrayList<>();
        
        // 遍历所有兔子数据，找到被该玩家牵着的兔子
        for (Map.Entry<UUID, RabbitData> entry : leashRabbits.entrySet()) {
            RabbitData data = entry.getValue();
            
            // 检查这个兔子是否被指定玩家牵着（player1）
            if (data.player1Id.equals(playerId)) {
                Entity rabbit = Bukkit.getEntity(data.rabbitId);
                if (rabbit != null && rabbit instanceof org.bukkit.entity.LivingEntity) {
                    org.bukkit.entity.LivingEntity livingRabbit = (org.bukkit.entity.LivingEntity) rabbit;
                    
                    // 解除拴绳
                    livingRabbit.setLeashHolder(null);
                    
                    // 移除兔子实体
                    rabbit.remove();
                }
                
                rabbitsToRemove.add(entry.getKey());
                count++;
            }
        }
        
        // 清理数据
        for (UUID rabbitId : rabbitsToRemove) {
            leashRabbits.remove(rabbitId);
        }
        
        return count;
    }
    
    /**
     * 获取玩家牵着的兔子数量
     * @param playerId 玩家的UUID
     * @return 牵着的兔子数量
     */
    public int getLeashedCountForPlayer(UUID playerId) {
        int count = 0;
        for (RabbitData data : leashRabbits.values()) {
            if (data.player1Id.equals(playerId)) {
                count++;
            }
        }
        return count;
    }
    
    /**
     * 玩家死亡事件处理
     */
    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        UUID playerId = player.getUniqueId();
        
        // 检查玩家是否参与任何拴绳连接
        boolean hasLeashConnection = false;
        
        // 玩家可能是player1（牵着别人）或player2（被别人牵着）
        for (RabbitData data : leashRabbits.values()) {
            if (data.player1Id.equals(playerId) || data.player2Id.equals(playerId)) {
                hasLeashConnection = true;
                break;
            }
        }
        
        if (hasLeashConnection) {
            // 清理所有与该玩家相关的拴绳连接
            cleanupForPlayer(playerId);
            
            // 发送消息给玩家
            player.sendMessage(ChatColor.YELLOW + "由于你死亡，所有相关的拴绳连接已被解除。");
        }
    }
    
    /**
     * 玩家退出游戏事件处理
     */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        
        // 检查玩家是否参与任何拴绳连接
        boolean hasLeashConnection = false;
        
        for (RabbitData data : leashRabbits.values()) {
            if (data.player1Id.equals(playerId) || data.player2Id.equals(playerId)) {
                hasLeashConnection = true;
                break;
            }
        }
        
        if (hasLeashConnection) {
            // 清理所有与该玩家相关的拴绳连接
            cleanupForPlayer(playerId);
            
            // 通知其他在线玩家
            for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                if (onlinePlayer.getUniqueId().equals(playerId)) continue;
                
                // 检查这个在线玩家是否与被退出玩家有拴绳连接
                for (RabbitData data : leashRabbits.values()) {
                    if ((data.player1Id.equals(onlinePlayer.getUniqueId()) && data.player2Id.equals(playerId)) ||
                        (data.player2Id.equals(onlinePlayer.getUniqueId()) && data.player1Id.equals(playerId))) {
                        onlinePlayer.sendMessage(ChatColor.YELLOW + "玩家 " + player.getName() + " 已退出游戏，拴绳连接已解除。");
                    }
                }
            }
        }
    }
    
    /**
     * 清理与指定玩家相关的所有拴绳连接
     * @param playerId 玩家的UUID
     */
    private void cleanupForPlayer(UUID playerId) {
        List<UUID> rabbitsToRemove = new ArrayList<>();
        
        // 遍历所有兔子数据，找到与该玩家相关的连接
        for (Map.Entry<UUID, RabbitData> entry : leashRabbits.entrySet()) {
            RabbitData data = entry.getValue();
            
            // 检查玩家是否是player1或player2
            if (data.player1Id.equals(playerId) || data.player2Id.equals(playerId)) {
                Entity rabbit = Bukkit.getEntity(data.rabbitId);
                if (rabbit != null && rabbit instanceof org.bukkit.entity.LivingEntity) {
                    org.bukkit.entity.LivingEntity livingRabbit = (org.bukkit.entity.LivingEntity) rabbit;
                    
                    // 解除拴绳
                    livingRabbit.setLeashHolder(null);
                    
                    // 移除兔子实体
                    rabbit.remove();
                }
                
                rabbitsToRemove.add(entry.getKey());
                
                // 通知另一个玩家（如果在线）
                UUID otherPlayerId = data.player1Id.equals(playerId) ? data.player2Id : data.player1Id;
                Player otherPlayer = Bukkit.getPlayer(otherPlayerId);
                if (otherPlayer != null && otherPlayer.isOnline()) {
                    Player player = Bukkit.getPlayer(playerId);
                    String playerName = player != null ? player.getName() : "未知玩家";
                    otherPlayer.sendMessage(ChatColor.YELLOW + "与玩家 " + playerName + " 的拴绳连接已断开。");
                }
            }
        }
        
        // 清理数据
        for (UUID rabbitId : rabbitsToRemove) {
            leashRabbits.remove(rabbitId);
        }
        
        plugin.getLogger().info("已清理玩家 " + playerId + " 的所有拴绳连接，共 " + rabbitsToRemove.size() + " 个连接。");
    }
    
    private static class RabbitData {
        final UUID rabbitId;
        final UUID player2Id;
        final UUID player1Id;
        
        RabbitData(UUID rabbitId, UUID player2Id, UUID player1Id) {
            this.rabbitId = rabbitId;
            this.player2Id = player2Id;
            this.player1Id = player1Id;
        }
    }
}