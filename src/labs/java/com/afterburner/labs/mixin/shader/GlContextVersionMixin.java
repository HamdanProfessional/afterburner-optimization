package com.afterburner.labs.mixin.shader;

import com.afterburner.Mobile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import java.util.Locale;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Window.class)
public class GlContextVersionMixin {
	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", remap = false,
			target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J"))
	private long afterburner$newerContext(int width, int height, CharSequence title, long monitor, long share, Operation<Long> original) {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		if (os.contains("mac") || Mobile.ACTIVE || !Boolean.parseBoolean(System.getProperty("afterburner.gl46", "true"))) return original.call(width, height, title, monitor, share);
		int[][] versions = {{4, 6}, {4, 5}, {4, 3}};
		GLFWErrorCallback game = GLFW.glfwSetErrorCallback(null);
		try {
			for (int[] v : versions) {
				GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, v[0]);
				GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, v[1]);
				long window = original.call(width, height, title, monitor, share);
				if (window != 0L) {
					LoggerFactory.getLogger("afterburner").info("[Afterburner] OpenGL {}.{} context (the game asks for 3.2)", v[0], v[1]);
					return window;
				}
			}
		} finally {
			GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
			GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 2);
			GLFW.glfwSetErrorCallback(game);
		}
		return original.call(width, height, title, monitor, share);
	}
}
