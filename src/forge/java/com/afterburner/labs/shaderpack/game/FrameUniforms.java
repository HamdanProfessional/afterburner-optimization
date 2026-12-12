package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.lod.Lod;
import com.afterburner.labs.shaderpack.CenterDepthMath;
import com.afterburner.labs.shaderpack.FrameMath;
import com.afterburner.labs.shaderpack.PackIdMaps;
import com.afterburner.labs.shaderpack.PackLoader;
import com.afterburner.labs.shaderpack.PackUniforms;
import com.afterburner.labs.shaderpack.TranslateTarget;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.EndFlashState;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class FrameUniforms implements PackUniforms.Inputs {
	public static Matrix4f toGl(boolean zeroToOne) {
		return zeroToOne
			? new Matrix4f(1, 0, 0, 0, 0, 1, 0, 0, 0, 0, -2, 0, 0, 0, 1, 1)
			: new Matrix4f(1, 0, 0, 0, 0, 1, 0, 0, 0, 0, -1, 0, 0, 0, 0, 1);
	}

	private static final boolean ITEM_IDS = PackIdMaps.ENABLED;
	private static final boolean REAL_FOG = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.realFog"));
	private static final boolean SHADOW_PARAMS = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.shadowParams"));

	private static final double SUN_STEPS = 3600.0;

	private final Map<String, double[]> values = new HashMap<>();
	private final Map<String, String> consts;
	private int frameCounter;
	private double frameTimeCounter;
	private long lastFrameNanos;
	private double wetness;
	private double eyeBlockSmooth;
	private double eyeSkySmooth;
	private boolean smoothStarted;
	private double endFlash;
	private final Matrix4f previousModelView = new Matrix4f();
	private final Matrix4f previousProjection = new Matrix4f();
	final Matrix4f dhProjection = new Matrix4f();
	private final Matrix4f previousDhProjection = new Matrix4f();
	private double[] previousCamera = {0, 0, 0};
	private boolean hasPrevious;
	final Matrix4f shadowView = new Matrix4f();
	final Matrix4f shadowProjection = new Matrix4f();
	boolean hasShadow;

	public FrameUniforms(Map<String, String> consts) {
		this.consts = consts;
	}

	@Override
	public double @Nullable [] get(String name) {
		return this.values.get(name);
	}

	public void put(String name, double... value) {
		this.values.put(name, value);
	}

	public void putMatrix(String name, Matrix4fc m) {
		this.values.put(name, matrix(m));
	}

	public void update(Minecraft mc, Camera camera, float partialTick, Matrix4fc projection, Matrix4fc viewRotation, boolean zeroToOne,
			int width, int height) {
		ClientLevel level = mc.level;
		LocalPlayer player = mc.player;
		this.hasShadow = false;
		long now = System.nanoTime();
		double frameTime = this.lastFrameNanos == 0 ? 0.0 : Math.min((now - this.lastFrameNanos) / 1e9, 1.0);
		this.lastFrameNanos = now;
		this.frameCounter = (this.frameCounter + 1) % 720720;
		this.frameTimeCounter = (this.frameTimeCounter + frameTime) % 3600.0;
		this.put("frameCounter", this.frameCounter);
		this.put("frameTime", frameTime);
		this.put("frameTimeCounter", this.frameTimeCounter);
		this.put("viewWidth", width);
		this.put("viewHeight", height);
		this.put("aspectRatio", (double) width / Math.max(1, height));
		this.put("near", 0.05);
		this.put("far", mc.options.getEffectiveRenderDistance() * 16.0);
		this.put("screenBrightness", mc.options.gamma().get());
		this.put("hideGUI", mc.gameRenderer.gameRenderState().guiRenderState.isHudHidden ? 1 : 0);

		Matrix4f modelView = new Matrix4f(viewRotation);
		Matrix4f glProjection = toGl(zeroToOne).mul(projection);
		this.putMatrix("gbufferModelView", modelView);
		this.putMatrix("gbufferModelViewInverse", new Matrix4f(modelView).invert());
		this.putMatrix("gbufferProjection", glProjection);
		this.putMatrix("gbufferProjectionInverse", new Matrix4f(glProjection).invert());
		this.putMatrix("gbufferPreviousModelView", this.hasPrevious ? this.previousModelView : modelView);
		this.putMatrix("gbufferPreviousProjection", this.hasPrevious ? this.previousProjection : glProjection);
		this.previousModelView.set(modelView);
		this.previousProjection.set(glProjection);
		this.farTerrain(mc, glProjection);

		var position = camera.position();
		double[] cameraPosition = {position.x, position.y, position.z};
		double[] previousCamera = this.hasPrevious ? this.previousCamera : cameraPosition;
		this.put("cameraPosition", cameraPosition);
		this.put("previousCameraPosition", previousCamera);
		this.put("cameraPositionInt", Math.floor(cameraPosition[0]), Math.floor(cameraPosition[1]), Math.floor(cameraPosition[2]));
		this.put("cameraPositionFract", frac(cameraPosition[0]), frac(cameraPosition[1]), frac(cameraPosition[2]));
		this.put("previousCameraPositionInt", Math.floor(previousCamera[0]), Math.floor(previousCamera[1]), Math.floor(previousCamera[2]));
		this.put("previousCameraPositionFract", frac(previousCamera[0]), frac(previousCamera[1]), frac(previousCamera[2]));
		this.previousCamera = cameraPosition;
		this.put("eyeAltitude", position.y);
		this.hasPrevious = true;

		if (level == null || player == null) return;
		var eyePosition = player.getEyePosition(partialTick);
		this.put("eyePosition", eyePosition.x, eyePosition.y, eyePosition.z);
		this.put("relativeEyePosition", position.x - eyePosition.x, position.y - eyePosition.y, position.z - eyePosition.z);
		EnvironmentAttributeProbe probe = camera.attributeProbe();

		long clock = level.dimensionType().defaultClock().isPresent() ? level.getDefaultClockTime() : level.getOverworldClockTime();
		this.put("worldTime", Math.floorMod(clock, 24000L));
		this.put("worldDay", Math.floorDiv(clock, 24000L));
		MoonPhase moonPhase = probe.getValue(EnvironmentAttributes.MOON_PHASE, partialTick);
		this.put("moonPhase", moonPhase.index());
		double skyAngle = frac(probe.getValue(EnvironmentAttributes.SUN_ANGLE, partialTick) / 360.0);
		double sunAngle = skyAngle < 0.75 ? skyAngle + 0.25 : skyAngle - 0.75;
		this.put("sunAngle", sunAngle);
		this.put("shadowAngle", sunAngle <= 0.5 ? sunAngle : sunAngle - 0.5);
		float sunPath = (float) number("sunPathRotation", 0.0);
		double[] sun = celestial(modelView, sunPath, probe.getValue(EnvironmentAttributes.SUN_ANGLE, partialTick));
		double[] moon = celestial(modelView, sunPath, probe.getValue(EnvironmentAttributes.MOON_ANGLE, partialTick));
		this.put("sunPosition", sun);
		this.put("moonPosition", moon);
		this.put("shadowLightPosition", sunAngle <= 0.5 ? sun : moon);

		double shadowAngle = sunAngle <= 0.5 ? sunAngle : sunAngle - 0.5;
		double shadowSky = shadowAngle < 0.25 ? shadowAngle + 0.75 : shadowAngle - 0.25;
		if (Shaderpacks.shadowUpdates() != Shaderpacks.ShadowUpdates.EVERY_FRAME) shadowSky = Math.floor(shadowSky * SUN_STEPS) / SUN_STEPS;
		float interval = (float) number("shadowIntervalSize", 2.0);
		float distance = (float) number("shadowDistance", 160.0);
		Matrix4f shadowView = new Matrix4f().translate(0, 0, -100).rotateX((float) Math.toRadians(90.0))
			.rotateZ((float) Math.toRadians(shadowSky * -360.0)).rotateX((float) Math.toRadians(number("sunPathRotation", 0.0)));
		if (interval > 0) {
			shadowView.translate((float) (camera.position().x % interval) - interval / 2, (float) (camera.position().y % interval) - interval / 2,
				(float) (camera.position().z % interval) - interval / 2);
		}
		Matrix4f shadowProjection;
		if (SHADOW_PARAMS) {
			float[] m = FrameMath.shadowProjection(distance, (float) number("shadowNearPlane", FrameMath.SHADOW_NEAR),
				(float) number("shadowFarPlane", FrameMath.SHADOW_FAR), (float) number("shadowMapFov", 0.0));
			shadowProjection = new Matrix4f().set(m);
			this.put("shadowDistanceRenderMul", number("shadowDistanceRenderMul", -1.0));
		} else {
			shadowProjection = new Matrix4f().setOrtho(-distance, distance, -distance, distance, 0.05F, 256.0F);
		}
		this.putMatrix("shadowModelView", shadowView);
		this.putMatrix("shadowModelViewInverse", new Matrix4f(shadowView).invert());
		this.putMatrix("shadowProjection", shadowProjection);
		this.putMatrix("shadowProjectionInverse", new Matrix4f(shadowProjection).invert());
		this.putMatrix(TranslateTarget.SHADOW_FROM_VIEW, new Matrix4f(shadowView).mul(new Matrix4f(modelView).invert()));
		this.putMatrix(TranslateTarget.SHADOW_PROJECTION, shadowProjection);
		this.shadowView.set(shadowView);
		this.shadowProjection.set(shadowProjection);
		this.hasShadow = true;
		Vector4f up = modelView.transform(new Vector4f(0, 100, 0, 0));
		this.put("upPosition", up.x, up.y, up.z);
		Vector3fc skyColor = probe.getValue(EnvironmentAttributes.SKY_COLOR, partialTick);
		this.put("skyColor", skyColor.x(), skyColor.y(), skyColor.z());
		Vector3fc fogColor = probe.getValue(EnvironmentAttributes.FOG_COLOR, partialTick);
		this.put("fogColor", fogColor.x(), fogColor.y(), fogColor.z());
		this.fog(mc, fogColor);

		double rain = level.getRainLevel(partialTick);
		this.put("rainStrength", rain);
		double halflife = rain > this.wetness ? number("wetnessHalflife", 600.0) : number("drynessHalflife", 200.0);
		this.wetness = smooth(this.wetness, rain, frameTime, halflife / 20.0);
		this.put("wetness", this.wetness);

		FogType fluid = camera.getFluidInCamera();
		this.put("isEyeInWater", switch (fluid) {
			case WATER -> 1;
			case LAVA -> 2;
			case POWDER_SNOW -> 3;
			default -> 0;
		});
		this.put("nightVision", player.hasEffect(MobEffects.NIGHT_VISION) ? GameRenderer.nightVisionScale(player, partialTick) : 0.0);
		this.put("blindness", player.getEffectBlendFactor(MobEffects.BLINDNESS, partialTick));
		double darknessScale = mc.options.darknessEffectScale().get();
		double darkness = player.getEffectBlendFactor(MobEffects.DARKNESS, partialTick) * darknessScale;
		this.put("darknessFactor", darkness);
		this.put("darknessLightFactor",
			Math.max(0.0, Mth.cos((player.tickCount - partialTick) * (float) Math.PI * 0.025F) * 0.45 * darkness) * darknessScale);
		this.put("playerMood", 0.0);
		this.put("bossBattle", 0);

		BlockPos eye = camera.blockPosition();
		int blockLight = level.getBrightness(LightLayer.BLOCK, eye);
		int skyLight = level.getBrightness(LightLayer.SKY, eye);
		this.put("eyeBrightness", blockLight * 16, skyLight * 16);
		if (!this.smoothStarted) {
			this.eyeBlockSmooth = blockLight * 16;
			this.eyeSkySmooth = skyLight * 16;
			this.smoothStarted = true;
		}
		double eyeHalflife = number("eyeBrightnessHalflife", 10.0) / 20.0;
		this.eyeBlockSmooth = smooth(this.eyeBlockSmooth, blockLight * 16, frameTime, eyeHalflife);
		this.eyeSkySmooth = smooth(this.eyeSkySmooth, skyLight * 16, frameTime, eyeHalflife);
		this.put("eyeBrightnessSmooth", Math.round(this.eyeBlockSmooth), Math.round(this.eyeSkySmooth));
		this.put("centerDepthSmooth", this.centerDepthSmooth(frameTime));

		this.held(player);
		this.date();
		this.world(level, player, partialTick, position, modelView, probe);
		this.player(mc, player, partialTick);
	}

	private void fog(Minecraft mc, Vector3fc skyFogColor) {
		double far = mc.options.getEffectiveRenderDistance() * 16.0;
		FrameMath.Fog fog;
		if (REAL_FOG) {
			FogData data = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.fogData;
			fog = FrameMath.fog(data.environmentalStart, data.environmentalEnd, -1.0F, data.color.x, data.color.y, data.color.z);
		} else {
			fog = new FrameMath.Fog(FrameMath.GL_LINEAR, 0, (float) (far * 0.9), (float) far, 1.0F, skyFogColor.x(), skyFogColor.y(), skyFogColor.z());
		}
		this.put("fogColor", fog.red(), fog.green(), fog.blue());
		this.put("fogMode", fog.mode());
		this.put("fogShape", fog.shape());
		this.put("fogStart", fog.start());
		this.put("fogEnd", fog.end());
		this.put("fogDensity", fog.density());
		this.put("ab_fogColor", fog.red(), fog.green(), fog.blue());
		this.put("ab_fogStart", fog.start());
		this.put("ab_fogEnd", fog.end());
		this.put("ab_fogDensity", fog.density());
	}

	private void held(LocalPlayer player) {
		ItemStack main = player.getMainHandItem(), off = player.getOffhandItem();
		PackLoader.Loaded pack = ITEM_IDS ? Shaderpacks.loaded() : null;
		PackIdMaps ids = pack != null ? pack.ids : PackIdMaps.NONE;
		this.put("heldItemId", ids.items.isEmpty() ? -1 : ids.item(itemName(main)));
		this.put("heldItemId2", ids.items.isEmpty() ? -1 : ids.item(itemName(off)));
		boolean old = ITEM_IDS && (pack == null || pack.properties.getBoolean("oldHandLight", true));
		this.put("heldBlockLightValue", FrameMath.heldLight(lightValue(main), lightValue(off), old));
		this.put("heldBlockLightValue2", lightValue(off));
		this.put("currentRenderedItemId", -1);
		this.put("atlasSize", atlasSize());
	}

	static String itemName(ItemStack stack) {
		Identifier model = stack.get(DataComponents.ITEM_MODEL);
		if (model == null) model = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return model.toString();
	}

	static double[] atlasSize() {
		try {
			GpuTexture texture = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTexture();
			return new double[] {texture.getWidth(0), texture.getHeight(0)};
		} catch (RuntimeException e) {
			return new double[] {0, 0};
		}
	}

	public static Map<String, double[]> drawDefaults() {
		double none = com.afterburner.labs.shaderpack.IdPalette.ENABLED ? -1 : 0;
		return Map.of("entityId", new double[] {none}, "blockEntityId", new double[] {none},
			"currentRenderedItemId", new double[] {ITEM_IDS ? -1 : 0}, "atlasSize", atlasSize());
	}

	private void date() {
		LocalDateTime now = LocalDateTime.now();
		int[] date = FrameMath.currentDate(now), time = FrameMath.currentTime(now), year = FrameMath.currentYearTime(now);
		this.put("currentDate", date[0], date[1], date[2]);
		this.put("currentTime", time[0], time[1], time[2]);
		this.put("currentYearTime", year[0], year[1]);
	}

	private void world(ClientLevel level, LocalPlayer player, float partialTick, Vec3 camera, Matrix4fc modelView, EnvironmentAttributeProbe probe) {
		DimensionType dimension = level.dimensionType();
		this.put("bedrockLevel", dimension.minY());
		this.put("heightLimit", dimension.height());
		this.put("logicalHeightLimit", dimension.logicalHeight());
		this.put("hasCeiling", flag(dimension.hasCeiling()));
		this.put("hasSkylight", flag(dimension.hasSkyLight()));
		this.put("ambientLight", dimension.ambientLight());
		this.put("seaLevel", level.getSeaLevel());
		this.put("cloudHeight", probe.getValue(EnvironmentAttributes.CLOUD_HEIGHT, partialTick));
		this.put("cloudTime", (Math.floorMod(level.getGameTime(), 256L * 400L) + partialTick) * 0.03);
		this.put("thunderStrength", Mth.clamp(level.getThunderLevel(partialTick), 0.0F, 1.0F));

		double[] bolt = {0, 0, 0, 0};
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof LightningBolt) {
				Vec3 p = entity.getPosition(partialTick);
				bolt = new double[] {p.x - camera.x, p.y - camera.y, p.z - camera.z, 1};
				break;
			}
		}
		this.put("lightningBoltPosition", bolt);

		EndFlashState flash = level.endFlashState();
		double intensity = flash != null ? flash.getIntensity(partialTick) : 0.0;
		this.put("previousEndFlashIntensity", this.endFlash);
		this.put("endFlashIntensity", intensity);
		this.endFlash = intensity;
		if (flash != null) {
			double x = Math.toRadians(flash.getXAngle()), y = Math.toRadians(flash.getYAngle());
			Vector4f p = modelView.transform(new Vector4f((float) (-100.0 * Math.cos(x) * Math.sin(y)), (float) (-100.0 * Math.sin(x)),
				(float) (100.0 * Math.cos(x) * Math.cos(y)), 0.0F), new Vector4f());
			this.put("endFlashPosition", p.x, p.y, p.z);
		} else {
			this.put("endFlashPosition", 0, 0, 0);
		}

		BlockPos feet = player.blockPosition();
		Holder<Biome> biome = level.getBiome(feet);
		this.put("biome", PackBiomes.id(biome));
		this.put("biome_category", PackBiomes.category(biome));
		this.put("biome_precipitation", switch (biome.value().getPrecipitationAt(feet, level.getSeaLevel())) {
			case NONE -> 0;
			case RAIN -> 1;
			case SNOW -> 2;
		});
		this.put("temperature", biome.value().getBaseTemperature());
		this.put("rainfall", biome.value().getModifiedClimateSettings().downfall());
	}

	private void player(Minecraft mc, LocalPlayer player, float partialTick) {
		GameType mode = mc.gameMode != null ? mc.gameMode.getPlayerMode() : null;
		boolean survival = mode != null && mode.isSurvival();
		this.put("currentPlayerHealth", survival ? player.getHealth() / player.getMaxHealth() : -1.0);
		this.put("maxPlayerHealth", survival ? player.getMaxHealth() : -1.0);
		this.put("currentPlayerHunger", survival ? player.getFoodData().getFoodLevel() / 20.0 : -1.0);
		this.put("maxPlayerHunger", 20.0);
		this.put("currentPlayerAir", survival ? (double) player.getAirSupply() / player.getMaxAirSupply() : -1.0);
		this.put("maxPlayerAir", survival ? player.getMaxAirSupply() : -1.0);
		this.put("currentPlayerArmor", survival ? player.getArmorValue() / 50.0 : -1.0);
		this.put("maxPlayerArmor", 50.0);

		this.put("firstPersonCamera", flag(mc.options.getCameraType().isFirstPerson()));
		this.put("isSpectator", flag(mode == GameType.SPECTATOR));
		this.put("isRightHanded", flag(mc.options.mainHand().get() == HumanoidArm.RIGHT));
		Entity camera = mc.getCameraEntity();
		Vec3 look = camera instanceof LivingEntity ? camera.getViewVector(partialTick) : Vec3.ZERO;
		this.put("playerLookVector", look.x, look.y, look.z);
		Vec3 body = camera != null ? camera.getForward() : Vec3.ZERO;
		this.put("playerBodyVector", body.x, body.y, body.z);

		this.put("is_alive", flag(player.isAlive()));
		this.put("is_sneaking", flag(player.isCrouching()));
		this.put("is_sprinting", flag(player.isSprinting()));
		this.put("is_hurt", flag(player.hurtTime > 0));
		this.put("is_invisible", flag(player.isInvisible()));
		this.put("is_burning", flag(player.isOnFire()));
		this.put("is_on_ground", flag(player.onGround()));
		this.put("isElytraFlying", flag(player.isFallFlying()));
		this.put("heavyFog", flag(mc.gui.hud.getBossOverlay().shouldCreateWorldFog()));
		this.put("isRiding", flag(player.isPassenger()));
		this.put("feetInWater", flag(player.isInShallowWater()));
	}

	private static double flag(boolean b) {
		return b ? 1.0 : 0.0;
	}

	private void farTerrain(Minecraft mc, Matrix4f glProjection) {
		float view = mc.options.getEffectiveRenderDistance() * 16.0F;
		float lod = Lod.packDistance();
		float near = 16.0F, far = Math.max(lod * 1.5F, lod + 512.0F);
		float a = -(far + near) / (far - near), b = -2.0F * far * near / (far - near);
		this.dhProjection.set(glProjection).m02(-a * glProjection.m03()).m12(-a * glProjection.m13()).m22(-a * glProjection.m23())
			.m32(-a * glProjection.m33() + b).determineProperties();
		this.put("dhNearPlane", lod > 0.0F ? near : view);
		this.put("dhFarPlane", far);
		this.put("dhRenderDistance", Math.round(Math.max(view, lod)));
		this.putMatrix("dhProjection", this.dhProjection);
		this.putMatrix("dhProjectionInverse", new Matrix4f(this.dhProjection).invert());
		this.putMatrix("dhPreviousProjection", this.hasPrevious ? this.previousDhProjection : this.dhProjection);
		this.previousDhProjection.set(this.dhProjection);
	}

	double number(String name, double fallback) {
		String value = this.consts.get(name);
		if (value == null) return fallback;
		try {
			return Double.parseDouble(value.replaceAll("[fF]$", ""));
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private double centerDepthRaw = Double.NaN, centerDepthValue = Double.NaN;

	void centerDepth(float depth) {
		this.centerDepthRaw = depth;
	}

	private double centerDepthSmooth(double frameTime) {
		if (Double.isNaN(this.centerDepthRaw)) return 0.0;
		this.centerDepthValue = CenterDepthMath.smooth(this.centerDepthValue, this.centerDepthRaw, frameTime,
			number("centerDepthHalflife", CenterDepthMath.DEFAULT_HALFLIFE));
		return this.centerDepthValue;
	}

	private static double smooth(double current, double target, double seconds, double halflife) {
		if (halflife <= 0.0) return target;
		return target + (current - target) * Math.pow(0.5, seconds / halflife);
	}

	private static int lightValue(ItemStack stack) {
		return stack.getItem() instanceof BlockItem item ? item.getBlock().defaultBlockState().getLightEmission() : 0;
	}

	private static double[] celestial(Matrix4fc modelView, float sunPathRotation, float angleDegrees) {
		Matrix4f m = new Matrix4f(modelView).rotateY((float) Math.toRadians(-90.0)).rotateZ((float) Math.toRadians(sunPathRotation))
			.rotateX((float) Math.toRadians(angleDegrees));
		Vector4f p = m.transform(new Vector4f(0, 100, 0, 0));
		return new double[] {p.x, p.y, p.z};
	}

	private static double frac(double x) {
		return x - Math.floor(x);
	}

	static double[] matrix(Matrix4fc m) {
		return new double[] {
			m.m00(), m.m01(), m.m02(), m.m03(),
			m.m10(), m.m11(), m.m12(), m.m13(),
			m.m20(), m.m21(), m.m22(), m.m23(),
			m.m30(), m.m31(), m.m32(), m.m33()};
	}
}
