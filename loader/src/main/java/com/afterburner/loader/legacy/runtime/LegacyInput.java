package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

public final class LegacyInput {
    private static final int[] GLFW_TO_SDL = new int[349];
    private static final int[] SDL_TO_GLFW = new int[512];

    static {
        java.util.Arrays.fill(GLFW_TO_SDL, -1);
        java.util.Arrays.fill(SDL_TO_GLFW, -1);
        for (int i = 0; i < 26; i++) {
            pair(65 + i, 4 + i);
        }
        for (int i = 1; i <= 9; i++) {
            pair(48 + i, 29 + i);
        }
        pair(48, 39);
        int[][] pairs = {
                {32, 44}, {39, 52}, {44, 54}, {45, 45}, {46, 55}, {47, 56}, {59, 51}, {61, 46}, {91, 47}, {92, 49}, {93, 48}, {96, 53},
                {161, 50}, {162, 100}, {256, 41}, {257, 40}, {258, 43}, {259, 42}, {260, 73}, {261, 76}, {262, 79}, {263, 80}, {264, 81},
                {265, 82}, {266, 75}, {267, 78}, {268, 74}, {269, 77}, {280, 57}, {281, 71}, {282, 83}, {283, 70}, {284, 72},
                {330, 99}, {331, 84}, {332, 85}, {333, 86}, {334, 87}, {335, 88}, {336, 103}, {340, 225}, {341, 224}, {342, 226},
                {343, 227}, {344, 229}, {345, 228}, {346, 230}, {347, 231}, {348, 101},
        };
        for (final int[] p : pairs) {
            pair(p[0], p[1]);
        }
        for (int i = 0; i < 12; i++) {
            pair(290 + i, 58 + i);
        }
        for (int i = 0; i < 12; i++) {
            pair(302 + i, 104 + i);
        }
        for (int i = 1; i <= 9; i++) {
            pair(320 + i, 88 + i);
        }
        pair(320, 98);
    }

    private LegacyInput() {
    }

    private static void pair(final int glfw, final int sdl) {
        GLFW_TO_SDL[glfw] = sdl;
        SDL_TO_GLFW[sdl] = glfw;
    }

    private static final int UNKNOWN = 0;

    public static int toGame(final int glfwKey) {
        final int key = glfwKey >= 0 && glfwKey < GLFW_TO_SDL.length ? GLFW_TO_SDL[glfwKey] : -1;
        return key > 0 ? key : UNKNOWN;
    }

    public static int toLegacy(final int key) {
        return key >= 0 && key < SDL_TO_GLFW.length ? SDL_TO_GLFW[key] : -1;
    }

    public static int buttonToGame(final int glfwButton) {
        return switch (glfwButton) {
            case 0 -> 1;
            case 1 -> 3;
            case 2 -> 2;
            default -> glfwButton < 0 ? glfwButton : glfwButton + 1;
        };
    }

    public static int buttonToLegacy(final int button) {
        return switch (button) {
            case 1 -> 0;
            case 3 -> 1;
            case 2 -> 2;
            default -> button <= 0 ? button : button - 1;
        };
    }

    public static int modifiersToGame(final int glfw) {
        int out = 0;
        if ((glfw & 1) != 0) {
            out |= 0x1;
        }
        if ((glfw & 2) != 0) {
            out |= 0x40;
        }
        if ((glfw & 4) != 0) {
            out |= 0x100;
        }
        if ((glfw & 8) != 0) {
            out |= 0x400;
        }
        if ((glfw & 16) != 0) {
            out |= 0x2000;
        }
        if ((glfw & 32) != 0) {
            out |= 0x1000;
        }
        return out;
    }

    public static int modifiersToLegacy(final int sdl) {
        int out = 0;
        if ((sdl & 0x3) != 0) {
            out |= 1;
        }
        if ((sdl & 0xC0) != 0) {
            out |= 2;
        }
        if ((sdl & 0x300) != 0) {
            out |= 4;
        }
        if ((sdl & 0xC00) != 0) {
            out |= 8;
        }
        if ((sdl & 0x2000) != 0) {
            out |= 16;
        }
        if ((sdl & 0x1000) != 0) {
            out |= 32;
        }
        return out;
    }

    public static KeyEvent keyEvent(final int glfwKey, final int scancode, final int modifiers) {
        final int key = toGame(glfwKey);
        return new KeyEvent(key, key, modifiersToGame(modifiers));
    }

    public static int key(final KeyEvent event) {
        return toLegacy(event.key());
    }

    public static int scancode(final KeyEvent event) {
        return event.key();
    }

    public static int modifiers(final KeyEvent event) {
        return modifiersToLegacy(event.modifiers());
    }

    public static MouseButtonEvent mouseEvent(final double x, final double y, final int glfwButton) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(buttonToGame(glfwButton), 0));
    }

    public static double mouseX(final MouseButtonEvent event) {
        return event.x();
    }

    public static double mouseY(final MouseButtonEvent event) {
        return event.y();
    }

    public static int button(final MouseButtonEvent event) {
        return buttonToLegacy(event.button());
    }

    public static MouseButtonEvent clickAt(final double x, final double y) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(1, 0));
    }

    public static boolean noDoubleClick() {
        return false;
    }

    public static CharacterEvent charEvent(final char c, final int modifiers) {
        return new CharacterEvent(c);
    }

    public static char character(final CharacterEvent event) {
        final int cp = event.codepoint();
        return cp <= Character.MAX_VALUE ? (char) cp : '?';
    }

    public static int charModifiers(final CharacterEvent event) {
        return 0;
    }

    public static boolean isKeyDown(final long window, final int glfwKey) {
        final int key = toGame(glfwKey);
        return key != UNKNOWN && InputConstants.isKeyDown(key);
    }

    public static InputConstants.Key getKey(final int glfwKey, final int scancode) {
        return InputConstants.Type.KEYBOARD.getOrCreate(toGame(glfwKey));
    }

    public static InputConstants.Key getOrCreate(final InputConstants.Type type, final int code) {
        return type.getOrCreate(type == InputConstants.Type.MOUSE ? buttonToGame(code) : toGame(code));
    }

    public static int keyValue(final InputConstants.Key key) {
        return key.getType() == InputConstants.Type.MOUSE ? buttonToLegacy(key.getValue()) : toLegacy(key.getValue());
    }
}
