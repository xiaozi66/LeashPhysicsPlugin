package com.example.leashphysics;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;

public class UnleashCommand implements CommandExecutor {
    
    private final LeashListener leashListener;
    
    public UnleashCommand(LeashListener leashListener) {
        this.leashListener = leashListener;
    }
    
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // 检查发送者是否是玩家
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "只有玩家可以使用此命令！");
            return true;
        }
        
        Player player = (Player) sender;
        UUID playerId = player.getUniqueId();
        
        // 检查玩家是否牵着任何拴绳
        int leashedCount = leashListener.getLeashedCountForPlayer(playerId);
        
        if (leashedCount == 0) {
            player.sendMessage(ChatColor.YELLOW + "你没有牵着任何拴绳。");
            return true;
        }
        
        // 解除玩家牵着的所有拴绳
        int unleashedCount = leashListener.unleashForPlayer(playerId);
        
        if (unleashedCount > 0) {
            player.sendMessage(ChatColor.GREEN + "已解除你牵着的 " + unleashedCount + " 个拴绳连接！");
        } else {
            player.sendMessage(ChatColor.RED + "解除拴绳时发生错误。");
        }
        
        return true;
    }
}