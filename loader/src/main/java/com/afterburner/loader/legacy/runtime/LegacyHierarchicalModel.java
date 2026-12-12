package com.afterburner.loader.legacy.runtime;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.AnimationState;

public abstract class LegacyHierarchicalModel<E> extends EntityModel<EntityRenderState> {
    public LegacyHierarchicalModel() {
        super(emptyRoot());
    }

    public LegacyHierarchicalModel(final Function<Identifier, RenderType> renderType) {
        super(emptyRoot(), renderType);
    }

    @Override
    public void setupAnim(final EntityRenderState state) {
    }

    public Optional<ModelPart> getAnyDescendantWithName(final String name) {
        final ModelPart part = root();
        return part.hasChild(name) ? Optional.of(part.getChild(name)) : Optional.empty();
    }

    protected void animate(final AnimationState state, final AnimationDefinition definition, final float ageInTicks) {
    }

    protected void animateWalk(final AnimationDefinition definition, final float limbSwing, final float limbSwingAmount,
            final float maxWalkSpeed, final float walkAnimationSpeed) {
    }

    protected void animate(final AnimationState state, final AnimationDefinition definition, final float ageInTicks,
            final float speed) {
    }

    protected void applyStatic(final AnimationDefinition definition) {
    }

    private static ModelPart emptyRoot() {
        return new ModelPart(List.of(), Map.of());
    }
}
