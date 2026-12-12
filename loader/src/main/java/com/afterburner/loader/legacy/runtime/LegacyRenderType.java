package com.afterburner.loader.legacy.runtime;

public final class LegacyRenderType {
    private LegacyRenderType() {
    }

    public static final class CompositeState {
        private CompositeState() {
        }

        public static CompositeStateBuilder builder() {
            return new CompositeStateBuilder();
        }

        @Override
        public String toString() {
            return "legacy_composite_state";
        }

        public static final class CompositeStateBuilder {
            private CompositeStateBuilder() {
            }

            public CompositeStateBuilder setTextureState(final LegacyRenderStateShard.EmptyTextureStateShard state) {
                return this;
            }

            public CompositeStateBuilder setShaderState(final LegacyRenderStateShard.ShaderStateShard state) {
                return this;
            }

            public CompositeStateBuilder setTransparencyState(final LegacyRenderStateShard.TransparencyStateShard state) {
                return this;
            }

            public CompositeStateBuilder setDepthTestState(final LegacyRenderStateShard.DepthTestStateShard state) {
                return this;
            }

            public CompositeStateBuilder setCullState(final LegacyRenderStateShard.CullStateShard state) {
                return this;
            }

            public CompositeStateBuilder setLightmapState(final LegacyRenderStateShard.LightmapStateShard state) {
                return this;
            }

            public CompositeStateBuilder setOverlayState(final LegacyRenderStateShard.OverlayStateShard state) {
                return this;
            }

            public CompositeStateBuilder setLayeringState(final LegacyRenderStateShard.LayeringStateShard state) {
                return this;
            }

            public CompositeStateBuilder setOutputState(final LegacyRenderStateShard.OutputStateShard state) {
                return this;
            }

            public CompositeStateBuilder setTexturingState(final LegacyRenderStateShard.TexturingStateShard state) {
                return this;
            }

            public CompositeStateBuilder setWriteMaskState(final LegacyRenderStateShard.WriteMaskStateShard state) {
                return this;
            }

            public CompositeStateBuilder setLineState(final LegacyRenderStateShard.LineStateShard state) {
                return this;
            }

            public CompositeStateBuilder setColorLogicState(final LegacyRenderStateShard.ColorLogicStateShard state) {
                return this;
            }

            public CompositeState createCompositeState(final boolean outline) {
                return new CompositeState();
            }
        }
    }
}
