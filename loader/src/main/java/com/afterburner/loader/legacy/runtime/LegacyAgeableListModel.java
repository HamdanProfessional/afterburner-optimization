package com.afterburner.loader.legacy.runtime;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

public abstract class LegacyAgeableListModel<E> extends EntityModel<EntityRenderState> {
    private final boolean scaleHead;
    private final float babyYHeadOffset;
    private final float babyZHeadOffset;
    private final float babyHeadScale;
    private final float babyBodyScale;
    private final float bodyYOffset;

    protected LegacyAgeableListModel() {
        this(false, 5.0F, 2.0F);
    }

    protected LegacyAgeableListModel(final boolean scaleHead, final float babyYHeadOffset,
            final float babyZHeadOffset) {
        this(scaleHead, babyYHeadOffset, babyZHeadOffset, 2.0F, 2.0F, 24.0F);
    }

    protected LegacyAgeableListModel(final boolean scaleHead, final float babyYHeadOffset,
            final float babyZHeadOffset, final float babyHeadScale, final float babyBodyScale,
            final float bodyYOffset) {
        super(emptyRoot());
        this.scaleHead = scaleHead;
        this.babyYHeadOffset = babyYHeadOffset;
        this.babyZHeadOffset = babyZHeadOffset;
        this.babyHeadScale = babyHeadScale;
        this.babyBodyScale = babyBodyScale;
        this.bodyYOffset = bodyYOffset;
    }

    protected LegacyAgeableListModel(final Function<Identifier, RenderType> renderType, final boolean scaleHead,
            final float babyYHeadOffset, final float babyZHeadOffset, final float babyHeadScale,
            final float babyBodyScale, final float bodyYOffset) {
        super(emptyRoot(), renderType);
        this.scaleHead = scaleHead;
        this.babyYHeadOffset = babyYHeadOffset;
        this.babyZHeadOffset = babyZHeadOffset;
        this.babyHeadScale = babyHeadScale;
        this.babyBodyScale = babyBodyScale;
        this.bodyYOffset = bodyYOffset;
    }

    @Override
    public void setupAnim(final EntityRenderState state) {
    }

    protected abstract Iterable<ModelPart> headParts();

    protected abstract Iterable<ModelPart> bodyParts();

    private static ModelPart emptyRoot() {
        return new ModelPart(List.of(), Map.of());
    }
}
