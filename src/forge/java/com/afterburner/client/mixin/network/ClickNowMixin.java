package com.afterburner.client.mixin.network;

import com.afterburner.client.network.ClickNow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
public abstract class ClickNowMixin implements ClickNow {
	@Shadow
	@Final
	public Options options;
	@Shadow
	public Screen screen;
	@Shadow
	private Overlay overlay;
	@Shadow
	public LocalPlayer player;
	@Shadow
	public ClientLevel level;

	@Shadow
	protected abstract boolean startAttack();

	@Shadow
	protected abstract void startUseItem();

	@Shadow
	protected abstract void continueAttack(boolean down);

	@Unique
	private boolean afterburner$instantAttack;

	@Override
	public void afterburner$clickNow() {
		if (this.player == null || this.level == null || this.screen != null || this.overlay != null || this.player.isUsingItem()) return;
		while (this.options.keyAttack.consumeClick()) this.afterburner$instantAttack |= this.startAttack();
		while (this.options.keyUse.consumeClick()) this.startUseItem();
	}

	@Redirect(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;continueAttack(Z)V"))
	private void afterburner$continueAttack(Minecraft self, boolean down) {
		boolean early = this.afterburner$instantAttack;
		this.afterburner$instantAttack = false;
		this.continueAttack(down && !early);
	}
}
