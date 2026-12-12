package com.afterburner.labs;

import com.afterburner.labs.worldgen.FarLandCommand;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

public class Labs implements ModInitializer {
	@Override
	public void onInitialize() {
		if (FabricLoader.getInstance().isModLoaded("afterburner_bench")) CommandRegistrationCallback.EVENT.register(FarLandCommand::register);
	}
}
