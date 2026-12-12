package com.afterburner.mixin.entity;

import com.afterburner.Checks;
import com.afterburner.entity.TeamFree;
import com.google.common.base.Predicate;
import com.google.common.base.Predicates;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.EntitySelectors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntitySelectors.class)
public abstract class PushTeamMixin {
	@Unique
	private static final ThreadLocal<Boolean> AB$GAME = new ThreadLocal<>();

	@SuppressWarnings({"unchecked", "rawtypes"})
	@Inject(method = "getTeamCollisionPredicate", at = @At("HEAD"), cancellable = true)
	private static void ab$noTeams(Entity self, CallbackInfoReturnable cir) {
		if (!TeamFree.of(self) || !self.world.getScoreboard().getTeams().isEmpty()) return;
		if (Checks.PUSH.on && AB$GAME.get() != null) return;
		final boolean remote = self.world.isRemote;
		Predicate<Entity> pushable = other -> {
			if (!other.canBePushed()) return false;
			if (remote && !(other instanceof EntityPlayer && ((EntityPlayer) other).isUser())) return false;
			Team team = TeamFree.of(other) ? null : other.getTeam();
			Team.CollisionRule rule = team == null ? Team.CollisionRule.ALWAYS : team.getCollisionRule();
			return rule != Team.CollisionRule.NEVER && rule != Team.CollisionRule.HIDE_FOR_OTHER_TEAMS;
		};
		Predicate<Entity> result = Predicates.and(EntitySelectors.NOT_SPECTATING, pushable);
		if (Checks.PUSH.on) {
			Predicate<Entity> game;
			AB$GAME.set(Boolean.TRUE);
			try {
				game = EntitySelectors.getTeamCollisionPredicate(self);
			} finally {
				AB$GAME.remove();
			}
			Predicate<Entity> ours = result;
			result = other -> {
				boolean answer = ours.apply(other);
				boolean theGame = game.apply(other);
				Checks.PUSH.count(answer == theGame, self + " pushing " + other + ": " + answer + " vs " + theGame);
				return answer;
			};
		}
		cir.setReturnValue(result);
	}
}
