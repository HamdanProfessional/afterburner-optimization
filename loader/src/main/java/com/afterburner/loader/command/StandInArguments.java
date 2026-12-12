package com.afterburner.loader.command;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class StandInArguments {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    private static final Set<Class<?>> TOLD = ConcurrentHashMap.newKeySet();

    private StandInArguments() {
    }

    @SuppressWarnings("unchecked")
    public static <A extends ArgumentType<?>> ArgumentTypeInfo.Template<A> template(final A argument) {
        if (TOLD.add(argument.getClass())) {
            LOGGER.warn("The command argument type {} was never registered with the game (its mod was likely loaded while the game"
                    + " ran); players are sent it as plain text, and the server still reads it as the mod meant", argument.getClass().getName());
        }
        return (ArgumentTypeInfo.Template<A>) (Object) ArgumentTypeInfos.unpack(StringArgumentType.greedyString());
    }
}
