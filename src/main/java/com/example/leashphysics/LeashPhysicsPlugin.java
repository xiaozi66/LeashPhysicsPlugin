package com.example.leashphysics;

import org.bukkit.plugin.java.JavaPlugin;

public class LeashPhysicsPlugin extends JavaPlugin {
    
    private LeashListener leashListener;
    
    @Override
    public void onEnable() {
        // 检查是否支持Folia
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            getLogger().info("检测到Folia服务器，启用区域化支持");
        } catch (ClassNotFoundException e) {
            getLogger().info("检测到Paper服务器，使用标准调度器");
        }
        
        leashListener = new LeashListener(this);
        getServer().getPluginManager().registerEvents(leashListener, this);
        
        // 注册/unleash命令
        getCommand("unleash").setExecutor(new UnleashCommand(leashListener));
        
        getLogger().info("拴绳物理插件已启用！");
        getLogger().info("使用 /unleash 命令可以解除你牵着的所有拴绳");
    }
    
    @Override
    public void onDisable() {
        if (leashListener != null) {
            leashListener.cleanup();
        }
        getLogger().info("拴绳物理插件已禁用");
    }
}