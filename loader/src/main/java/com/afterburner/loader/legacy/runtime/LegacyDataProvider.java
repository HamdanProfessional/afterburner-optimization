package com.afterburner.loader.legacy.runtime;

import java.util.function.Function;

import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.data.DataAccessor;

public interface LegacyDataProvider {
    DataAccessor access(CommandContext<CommandSourceStack> context) throws CommandSyntaxException;

    ArgumentBuilder<CommandSourceStack, ?> wrap(ArgumentBuilder<CommandSourceStack, ?> builder,
            Function<ArgumentBuilder<CommandSourceStack, ?>, ArgumentBuilder<CommandSourceStack, ?>> function);
}
