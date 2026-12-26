package com.example.petcommands;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sittable;
import org.bukkit.entity.Tameable;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PetCommandsPlugin extends JavaPlugin implements CommandExecutor, TabCompleter {
    private static final double DEFAULT_RADIUS = 10.0;
    private static final double MAX_GROUP_RANGE = 10000.0;
    private static final String GROUP_TAG_PREFIX = "petgroup_";

    // 20 ticks per second: 8 minutes = 9600 ticks, 2 minutes = 2400 ticks
    private static final int EIGHT_MINUTES_TICKS = 8 * 60 * 20;
    private static final int TWO_MINUTES_TICKS = 2 * 60 * 20;

    @Override
    public void onEnable() {
        String[] commands = {"sit", "stand", "setgroup", "sitgroup", "standgroup", "come"};
        for (String cmd : commands) {
            if (getCommand(cmd) != null) {
                getCommand(cmd).setExecutor(this);
                getCommand(cmd).setTabCompleter(this);
            }
        }
        getLogger().info("PetCommands Paper plugin enabled!");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use this command.", NamedTextColor.RED));
            return true;
        }

        String cmdName = command.getName().toLowerCase();

        switch (cmdName) {
            case "sit" -> handleSitOrStand(player, true, args);
            case "stand" -> handleSitOrStand(player, false, args);
            case "setgroup" -> handleSetGroup(player, args);
            case "sitgroup" -> handleGroupSitOrStand(player, true, args);
            case "standgroup" -> handleGroupSitOrStand(player, false, args);
            case "come" -> handleCome(player, args);
        }
        return true;
    }

    private void handleSitOrStand(Player player, boolean shouldSit, String[] args) {
        double radius = DEFAULT_RADIUS;
        String ageFilter = "all";

        if (args.length >= 1) {
            try {
                radius = Double.parseDouble(args[0]);
                if (radius < 1.0 || radius > 250.0) {
                    player.sendMessage(Component.text("Radius must be between 1 and 250.", NamedTextColor.RED));
                    return;
                }
            } catch (NumberFormatException e) {
                player.sendMessage(Component.text("Invalid radius '" + args[0] + "'. Please enter a number.", NamedTextColor.RED));
                return;
            }
        }

        if (args.length >= 2) {
            ageFilter = args[1].toLowerCase();
            if (!ageFilter.equals("baby") && !ageFilter.equals("adult")) {
                player.sendMessage(Component.text("Invalid age filter '" + args[1] + "'. Use 'baby', 'adult', or leave blank.", NamedTextColor.RED));
                return;
            }
        }

        List<Tameable> pets = findOwnedPets(player, radius, ageFilter, null);
        if (pets.isEmpty()) {
            String ageLabel = ageFilter.equals("all") ? "tamed pets" : "tamed " + ageFilter + " pets";
            player.sendMessage(Component.text("No " + ageLabel + " found within " + (int) radius + " blocks.", NamedTextColor.RED));
            return;
        }

        for (Tameable pet : pets) {
            if (pet instanceof Sittable sittable) {
                sittable.setSitting(shouldSit);
            }
        }

        String action = shouldSit ? "sit" : "stand";
        String ageLabel = ageFilter.equals("all") ? "pet(s)" : ageFilter + " pet(s)";
        player.sendMessage(Component.text("Ordered " + pets.size() + " " + ageLabel + " within " + (int) radius + " blocks to " + action + ".", NamedTextColor.GREEN));
    }

    private void handleSetGroup(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(Component.text("Usage: /setgroup <radius> <name>", NamedTextColor.RED));
            return;
        }

        double radius;
        try {
            radius = Double.parseDouble(args[0]);
            if (radius < 1.0 || radius > 250.0) {
                player.sendMessage(Component.text("Radius must be between 1 and 250.", NamedTextColor.RED));
                return;
            }
        } catch (NumberFormatException e) {
            player.sendMessage(Component.text("Invalid radius '" + args[0] + "'.", NamedTextColor.RED));
            return;
        }

        String groupName = args[1];
        List<Tameable> pets = findOwnedPets(player, radius, "all", null);
        if (pets.isEmpty()) {
            player.sendMessage(Component.text("No tamed pets found within " + (int) radius + " blocks.", NamedTextColor.RED));
            return;
        }

        String newTag = GROUP_TAG_PREFIX + groupName.toLowerCase();
        for (Tameable pet : pets) {
            List<String> existingTags = new ArrayList<>(pet.getScoreboardTags());
            for (String oldTag : existingTags) {
                if (oldTag.startsWith(GROUP_TAG_PREFIX)) {
                    pet.removeScoreboardTag(oldTag);
                }
            }
            pet.addScoreboardTag(newTag);
        }

        player.sendMessage(Component.text("Assigned " + pets.size() + " pet(s) within " + (int) radius + " blocks to group '" + groupName + "'.", NamedTextColor.GREEN));
    }

    private void handleGroupSitOrStand(Player player, boolean shouldSit, String[] args) {
        if (args.length < 1) {
            player.sendMessage(Component.text("Usage: /" + (shouldSit ? "sitgroup" : "standgroup") + " <name>", NamedTextColor.RED));
            return;
        }

        String groupName = args[0];
        String tag = GROUP_TAG_PREFIX + groupName.toLowerCase();
        List<Tameable> pets = findOwnedPets(player, MAX_GROUP_RANGE, "all", tag);

        if (pets.isEmpty()) {
            player.sendMessage(Component.text("No loaded pets found in group '" + groupName + "'.", NamedTextColor.RED));
            return;
        }

        for (Tameable pet : pets) {
            if (pet instanceof Sittable sittable) {
                sittable.setSitting(shouldSit);
            }
        }

        String action = shouldSit ? "sit" : "stand";
        player.sendMessage(Component.text("Ordered " + pets.size() + " pet(s) in group '" + groupName + "' to " + action + ".", NamedTextColor.GREEN));
    }

    private void handleCome(Player player, String[] args) {
        if (args.length < 1) {
            player.sendMessage(Component.text("Usage: /come <name> [true|false]", NamedTextColor.RED));
            return;
        }

        boolean applyBuffs = false;
        if (args.length >= 2) {
            String buffArg = args[1].toLowerCase();
            if (buffArg.equals("true")) {
                applyBuffs = true;
            } else if (buffArg.equals("false")) {
                applyBuffs = false;
            } else {
                player.sendMessage(Component.text("Invalid option '" + args[1] + "'. Use 'true' or 'false'.", NamedTextColor.RED));
                return;
            }
        }

        String groupName = args[0];
        String tag = GROUP_TAG_PREFIX + groupName.toLowerCase();
        List<Tameable> pets = findOwnedPets(player, MAX_GROUP_RANGE, "all", tag);

        if (pets.isEmpty()) {
            player.sendMessage(Component.text("No loaded pets found in group '" + groupName + "'.", NamedTextColor.RED));
            return;
        }

        List<PotionEffect> combatBuffs = List.of(
            new PotionEffect(PotionEffectType.STRENGTH, EIGHT_MINUTES_TICKS, 1),
            new PotionEffect(PotionEffectType.SPEED, EIGHT_MINUTES_TICKS, 1),
            new PotionEffect(PotionEffectType.INVISIBILITY, EIGHT_MINUTES_TICKS, 0),
            new PotionEffect(PotionEffectType.FIRE_RESISTANCE, EIGHT_MINUTES_TICKS, 0),
            new PotionEffect(PotionEffectType.REGENERATION, TWO_MINUTES_TICKS, 1)
        );

        for (Tameable pet : pets) {
            if (pet instanceof Sittable sittable) {
                sittable.setSitting(false);
            }
            pet.teleport(player.getLocation());
            if (applyBuffs) {
                pet.addPotionEffects(combatBuffs);
            }
        }

        if (applyBuffs) {
            player.sendMessage(Component.text("Called and buffed " + pets.size() + " pet(s) from group '" + groupName + "'!", NamedTextColor.GREEN));
        } else {
            player.sendMessage(Component.text("Called " + pets.size() + " pet(s) from group '" + groupName + "' to you.", NamedTextColor.GREEN));
        }
    }

    private List<Tameable> findOwnedPets(Player player, double radius, String ageFilter, String requiredTag) {
        List<Tameable> result = new ArrayList<>();
        for (Entity entity : player.getNearbyEntities(radius, radius, radius)) {
            if (!(entity instanceof Tameable tameable) || !tameable.isTamed()) {
                continue;
            }
            if (tameable.getOwnerUniqueId() == null || !tameable.getOwnerUniqueId().equals(player.getUniqueId())) {
                continue;
            }
            if (requiredTag != null && !entity.getScoreboardTags().contains(requiredTag)) {
                continue;
            }
            if (entity instanceof Ageable ageable) {
                if (ageFilter.equals("baby") && ageable.isAdult()) {
                    continue;
                }
if (ageFilter.equals("adult") && !ageable.isAdult()) {
continue;
}
}
result.add(tameable);
}
return result;
}
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player)) {
            return List.of();
        }

        String cmdName = command.getName().toLowerCase();
        if ((cmdName.equals("sit") || cmdName.equals("stand")) && args.length == 2) {
            return List.of("baby", "adult").stream()
                .filter(s -> s.startsWith(args[1].toLowerCase()))
                .toList();
        }

        if (cmdName.equals("come") && args.length == 2) {
            return List.of("true", "false").stream()
                .filter(s -> s.startsWith(args[1].toLowerCase()))
                .toList();
        }

        if ((cmdName.equals("sitgroup") || cmdName.equals("standgroup") || cmdName.equals("come")) && args.length == 1) {
            Set<String> groupNames = new HashSet<>();
            for (Entity entity : player.getNearbyEntities(MAX_GROUP_RANGE, MAX_GROUP_RANGE, MAX_GROUP_RANGE)) {
                if (entity instanceof Tameable tameable && tameable.isTamed()
                    && player.getUniqueId().equals(tameable.getOwnerUniqueId())) {
                    for (String tag : entity.getScoreboardTags()) {
                        if (tag.startsWith(GROUP_TAG_PREFIX)) {
                            groupNames.add(tag.substring(GROUP_TAG_PREFIX.length()));
                        }
                    }
                }
            }
            return groupNames.stream()
                .filter(s -> s.startsWith(args[0].toLowerCase()))
                .toList();
        }

        return List.of();
    }
}
