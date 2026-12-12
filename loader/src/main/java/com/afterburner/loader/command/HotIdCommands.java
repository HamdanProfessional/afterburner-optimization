package com.afterburner.loader.command;

import com.afterburner.loader.AfterburnerLoader;
import com.afterburner.loader.content.ContentManager;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.resources.Identifier;
import net.minecraftforge.event.CommandEvent;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class HotIdCommands {
    private static final Pattern ID = Pattern.compile("(?<![\\w.:/#-])[a-z0-9_.-]+:[a-z0-9_./-]+");

    private HotIdCommands() {}

    public static void register() {
        CommandEvent.BUS.addListener(HotIdCommands::onCommand);
    }

    private static boolean onCommand(final CommandEvent event) {
        final ParseResults<CommandSourceStack> parsed = event.getParseResults();
        if (Commands.getParseException(parsed) == null) {
            return false;
        }
        final String command = parsed.getReader().getString();
        final String swapped = swap(command);
        if (swapped.equals(command)) {
            return false;
        }
        final CommandSourceStack source = parsed.getContext().getSource();
        final Commands commands = source.getServer().getCommands();
        final ParseResults<CommandSourceStack> reparsed = commands.getDispatcher().parse(swapped, source);
        if (Commands.getParseException(reparsed) != null) {
            return false;
        }
        AfterburnerLoader.LOGGER.debug("Running /{} as /{}", command, swapped);
        commands.performCommand(reparsed, swapped);
        return true;
    }

    static String swap(final String command) {
        final ContentManager content = ContentManager.get();
        final Matcher matcher = ID.matcher(command);
        final StringBuilder out = new StringBuilder(command.length());
        while (matcher.find()) {
            final Identifier typed = Identifier.tryParse(matcher.group());
            final Identifier resolved = content.resolveId(matcher.group());
            final boolean hot = typed != null && resolved != null && !resolved.equals(typed);
            matcher.appendReplacement(out, Matcher.quoteReplacement(hot ? resolved.toString() : matcher.group()));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
