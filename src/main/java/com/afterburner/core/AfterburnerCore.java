package com.afterburner.core;

import java.util.Map;
import javax.annotation.Nullable;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;
import org.apache.logging.log4j.LogManager;

@IFMLLoadingPlugin.Name("Afterburner")
@IFMLLoadingPlugin.MCVersion("1.12.2")
public final class AfterburnerCore implements IFMLLoadingPlugin {
	private static boolean added;

	@Override
	public String[] getASMTransformerClass() {
		return new String[0];
	}

	@Override
	@Nullable
	public String getModContainerClass() {
		return null;
	}

	@Override
	@Nullable
	public String getSetupClass() {
		return null;
	}

	@Override
	public void injectData(Map<String, Object> data) {
		if (added) return;
		added = true;
		if (AfterburnerCore.class.getClassLoader().getResource("org/spongepowered/asm/mixin/Mixins.class") == null) {
			LogManager.getLogger("Afterburner").error("Afterburner needs MixinBooter, which isn't installed: no optimizations this time");
			return;
		}
		MixinSetup.addConfig();
	}

	@Override
	@Nullable
	public String getAccessTransformerClass() {
		return null;
	}
}
