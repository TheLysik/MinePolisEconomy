package ru.minepolis.economy.metro;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import ru.minepolis.economy.MinePolisEconomy;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletionStage;

/** Operator commands for maintaining the live metro map. */
public final class MetroCommand implements CommandExecutor, TabCompleter {
    private static final String ADMIN = "minepolis.economy.admin";
    private final MinePolisEconomy plugin;

    public MetroCommand(MinePolisEconomy plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            help(sender);
            return true;
        }
        if (!sender.hasPermission(ADMIN)) {
            sender.sendMessage("§cНедостаточно прав. Требуется " + ADMIN + ".");
            return true;
        }
        try {
            if (args[0].equalsIgnoreCase("line")) return line(sender, args);
            if (args[0].equalsIgnoreCase("station")) return station(sender, args);
            sender.sendMessage("§cНеизвестная команда. Используй /metro help.");
        } catch (IllegalArgumentException ex) {
            sender.sendMessage("§c" + ex.getMessage());
        } catch (IllegalStateException ex) {
            sender.sendMessage("§c" + ex.getMessage());
        }
        return true;
    }

    private boolean line(CommandSender sender, String[] args) {
        if (args.length >= 5 && args[1].equalsIgnoreCase("add")) {
            String id = id(args[2], "ID ветки");
            if (!args[3].matches("#?[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Цвет должен быть HEX, например #E84A5F.");
            int color = Integer.parseInt(args[3].replace("#", ""), 16);
            String orientation = "HORIZONTAL";
            int nameStart = 4;
            if (args.length >= 6 && (args[4].equalsIgnoreCase("horizontal") || args[4].equalsIgnoreCase("vertical"))) {
                orientation = args[4].toUpperCase(Locale.ROOT);
                nameStart = 5;
            }
            String name = join(args, nameStart);
            requireLength(name, 48, "Название ветки");
            run(sender, plugin.getMetroRepository().addLine(id, name, color, orientation),
                    "Ветка «" + name + "» создана (" + orientation.toLowerCase(Locale.ROOT) + ").");
            return true;
        }
        if (args.length == 4 && args[1].equalsIgnoreCase("direction")) {
            String id = id(args[2], "ID ветки");
            String orientation = args[3].toUpperCase(Locale.ROOT);
            if (!orientation.equals("HORIZONTAL") && !orientation.equals("VERTICAL"))
                throw new IllegalArgumentException("Направление должно быть horizontal или vertical.");
            run(sender, plugin.getMetroRepository().updateLineOrientation(id, orientation),
                    "Направление ветки " + id + " изменено.");
            return true;
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("remove")) {
            String id = id(args[2], "ID ветки");
            run(sender, plugin.getMetroRepository().removeLine(id), "Ветка " + id + " удалена вместе со станциями.");
            return true;
        }
        throw new IllegalArgumentException("Использование: /metro line add <id> <HEX> <horizontal|vertical> <название> | direction <id> <horizontal|vertical> | remove <id>");
    }

    private boolean station(CommandSender sender, String[] args) {
        if (args.length >= 8 && args[1].equalsIgnoreCase("add")) {
            String line = id(args[2], "ID ветки");
            String id = id(args[3], "ID станции");
            int x = coordinate(args[4]), y = coordinate(args[5]), order = position(args[6]);
            String name = join(args, 7);
            requireLength(name, 48, "Название станции");
            run(sender, plugin.getMetroRepository().addStation(line, id, name, x, y, order),
                    "Станция «" + name + "» добавлена на ветку " + line + ".");
            return true;
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("remove")) {
            String id = id(args[2], "ID станции");
            run(sender, plugin.getMetroRepository().removeStation(id), "Станция " + id + " удалена со всех веток.");
            return true;
        }
        if (args.length >= 4 && args[1].equalsIgnoreCase("rename")) {
            String id = id(args[2], "ID станции");
            String name = join(args, 3);
            requireLength(name, 48, "Название станции");
            run(sender, plugin.getMetroRepository().renameStation(id, name), "Название станции обновлено.");
            return true;
        }
        if (args.length == 5 && args[1].equalsIgnoreCase("move")) {
            String id = id(args[2], "ID станции");
            int x = coordinate(args[3]), y = coordinate(args[4]);
            run(sender, plugin.getMetroRepository().moveStation(id, x, y), "Положение станции обновлено.");
            return true;
        }
        throw new IllegalArgumentException("Использование: /metro station add <ветка> <id> <x> <y> <порядок> <название> | remove <id> | rename <id> <название> | move <id> <x> <y>");
    }

    private void run(CommandSender sender, CompletionStage<Void> operation, String success) {
        operation.whenComplete((ignored, error) -> {
            try {
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (error == null) {
                        sender.sendMessage("§a" + success + " Обновление отправлено игрокам онлайн.");
                        plugin.broadcastMetroScheme();
                    }
                    else {
                        plugin.getLogger().warning("Metro operation failed: " + error.getMessage());
                        sender.sendMessage("§cНе удалось изменить метро. Подробности в консоли сервера.");
                    }
                });
            } catch (RuntimeException ignoredSchedule) {
                plugin.getLogger().fine("Could not schedule metro command response.");
            }
        });
    }

    private static String id(String value, String label) {
        if (!value.matches("[a-zA-Z0-9_-]{1,32}")) throw new IllegalArgumentException(label + ": допустимы латинские буквы, цифры, _ и - (до 32 символов).");
        return value.toLowerCase(Locale.ROOT);
    }
    private static int coordinate(String value) {
        try {
            int number = Integer.parseInt(value);
            if (number < 0 || number > 1000) throw new NumberFormatException();
            return number;
        } catch (NumberFormatException ex) { throw new IllegalArgumentException("Координаты и порядок должны быть числами от 0 до 1000."); }
    }
    private static int position(String value) {
        try {
            int number = Integer.parseInt(value);
            if (number < 0 || number > 10000) throw new NumberFormatException();
            return number;
        } catch (NumberFormatException ex) { throw new IllegalArgumentException("Порядок станции должен быть числом от 0 до 10000."); }
    }
    private static String join(String[] args, int start) {
        return String.join(" ", java.util.Arrays.copyOfRange(args, start, args.length)).trim();
    }
    private static void requireLength(String value, int max, String label) {
        if (value.isBlank() || value.length() > max) throw new IllegalArgumentException(label + ": от 1 до " + max + " символов.");
    }
    private static void help(CommandSender sender) {
        sender.sendMessage("§d§lMinePolis Metro §8— §fуправление схемой:");
        sender.sendMessage("§f/metro line add <id> <HEX> <horizontal|vertical> <название> §7— создать ветку с направлением");
        sender.sendMessage("§f/metro line direction <id> <horizontal|vertical> §7— изменить направление ветки");
        sender.sendMessage("§f/metro line remove <id> §7— удалить ветку");
        sender.sendMessage("§f/metro station add <ветка> <id> <x> <y> <порядок> <название>");
        sender.sendMessage("§f/metro station remove <id> §7— удалить станцию со всех веток");
        sender.sendMessage("§f/metro station rename <id> <название>");
        sender.sendMessage("§f/metro station move <id> <x> <y> §7— переместить станцию");
        sender.sendMessage("§7Координаты карты: 0–1000, порядок: 0–10000. Один ID станции на нескольких ветках означает пересадку и соединяет ветки.");
        sender.sendMessage("§7Для ответвления добавь станцию пересадки на обе ветки с одинаковым ID и координатами.");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(ADMIN)) return List.of();
        if (args.length == 1) return match(List.of("line", "station", "help"), args[0]);
        if (args.length == 2 && args[0].equalsIgnoreCase("line")) return match(List.of("add", "direction", "remove"), args[1]);
        if (args.length == 5 && args[0].equalsIgnoreCase("line") && args[1].equalsIgnoreCase("add"))
            return match(List.of("horizontal", "vertical"), args[4]);
        if (args.length == 2 && args[0].equalsIgnoreCase("station")) return match(List.of("add", "remove", "rename", "move"), args[1]);
        return List.of();
    }
    private static List<String> match(List<String> values, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return values.stream().filter(v -> v.startsWith(p)).toList();
    }
}
