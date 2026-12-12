package com.afterburner.loader.client;

import com.afterburner.loader.api.HotModKeybind;
import com.afterburner.loader.api.KeyModifiers;
import com.afterburner.loader.api.KeybindDefinition;
import com.afterburner.loader.hot.HotModManager;
import com.afterburner.loader.hot.KeybindService;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientKeybindManager implements KeybindService {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader/Keybinds");
    private static final ClientKeybindManager INSTANCE = new ClientKeybindManager();
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.parse("afterburner_loader:hotmods"));
    private static final Map<String, String> TRANSLATIONS = new ConcurrentHashMap<>();

    private final Map<String, ClientKeybind> bindings = new LinkedHashMap<>();
    private final Map<String, HotModKeyMapping> activeMappings = new LinkedHashMap<>();
    private final Map<String, HotModKeyMapping> mappingPool = new LinkedHashMap<>();
    private final Set<Integer> mouseDown = new HashSet<>();
    private final KeybindStorage storage = new KeybindStorage();
    private int nextOrder;
    private boolean installed;

    private ClientKeybindManager() {}

    public static ClientKeybindManager get() {
        return INSTANCE;
    }

    public void init() {
        if (installed) {
            return;
        }
        installed = true;
        HotModManager.get().setKeybindService(this);
    }

    @Override
    public HotModKeybind register(final String modId, final KeybindDefinition definition) {
        final ClientKeybind binding = new ClientKeybind(this, storage, modId, definition);
        synchronized (bindings) {
            if (bindings.containsKey(binding.id())) {
                throw new IllegalArgumentException("Keybind already registered: " + binding.id());
            }
            bindings.put(binding.id(), binding);
        }
        runOnClient(() -> attachMapping(binding.id()));
        return binding;
    }

    @Override
    public void unregister(final String modId, final String actionId) {
        final ClientKeybind binding;
        synchronized (bindings) {
            binding = bindings.get(modId + ":" + actionId);
        }
        if (binding != null) {
            unregister(binding);
        }
    }

    void unregister(final ClientKeybind binding) {
        synchronized (bindings) {
            bindings.remove(binding.id());
        }
        runOnClient(() -> detachMapping(binding.id()));
    }

    @Override
    public void unregisterMod(final String modId) {
        final List<ClientKeybind> removed = new ArrayList<>();
        synchronized (bindings) {
            bindings.values().removeIf(binding -> {
                if (binding.modId().equals(modId)) {
                    removed.add(binding);
                    return true;
                }
                return false;
            });
        }
        for (final ClientKeybind binding : removed) {
            runOnClient(() -> detachMapping(binding.id()));
        }
    }

    @Override
    public void releaseAll() {
        for (final ClientKeybind binding : snapshot()) {
            binding.releaseNow();
        }
    }

    private List<ClientKeybind> snapshot() {
        synchronized (bindings) {
            return List.copyOf(bindings.values());
        }
    }

    public void prepareKeyBindsScreen() {
        ensureTranslations();
        injectMappings();
    }

    public void syncFromMappings() {
        for (final HotModKeyMapping mapping : List.copyOf(activeMappings.values())) {
            mapping.syncToBindingNow();
        }
    }

    public void ensureTranslations() {
        for (final HotModKeyMapping mapping : List.copyOf(activeMappings.values())) {
            mapping.injectTranslation();
        }
        OverlayLanguage.install(TRANSLATIONS);
    }

    static void setTranslation(final String key, final String value) {
        TRANSLATIONS.put(key, value);
        OverlayLanguage.install(TRANSLATIONS);
    }

    private void attachMapping(final String id) {
        final ClientKeybind binding;
        synchronized (bindings) {
            binding = bindings.get(id);
        }
        if (binding == null) {
            return;
        }

        HotModKeyMapping mapping = mappingPool.get(id);
        if (mapping == null) {
            mapping = new HotModKeyMapping(binding, CATEGORY, nextOrder++);
            mappingPool.put(id, mapping);
        } else {
            mapping.attach(binding);
        }
        activeMappings.put(id, mapping);
        injectMappings();
    }

    private void detachMapping(final String id) {
        final HotModKeyMapping mapping = activeMappings.remove(id);
        if (mapping != null) {
            mapping.detach();
            injectMappings();
        }
    }

    private void injectMappings() {
        final Options options = Minecraft.getInstance().options;
        if (options == null || options.keyMappings == null) {
            return;
        }

        final List<KeyMapping> next = new ArrayList<>(options.keyMappings.length + activeMappings.size());
        for (final KeyMapping mapping : options.keyMappings) {
            if (!(mapping instanceof HotModKeyMapping)) {
                next.add(mapping);
            }
        }
        next.addAll(activeMappings.values());
        options.keyMappings = next.toArray(new KeyMapping[0]);
    }

    void onBindingChanged(final ClientKeybind binding) {
        runOnClient(() -> {
            final HotModKeyMapping mapping = activeMappings.get(binding.id());
            if (mapping != null) {
                mapping.applyFromBinding();
            }
        });
    }

    public void tick() {
        final List<ClientKeybind> current = snapshot();
        final Minecraft client = Minecraft.getInstance();

        if (client.player == null) {
            for (final ClientKeybind binding : current) {
                binding.releaseNow();
            }
            return;
        }

        final boolean windowActive = client.isWindowActive();
        if (!windowActive) {
            synchronized (mouseDown) {
                mouseDown.clear();
            }
        }
        final boolean guiOpen = client.gui.screen() != null;
        final boolean editingBinds =
                client.gui.screen() instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
        final int modifiers = currentModifiers();

        for (final ClientKeybind binding : current) {
            binding.update(windowActive, guiOpen, editingBinds, modifiers);
        }
    }

    public void onMouseButton(final int button, final int action) {
        synchronized (mouseDown) {
            if (action == InputConstants.PRESS) {
                mouseDown.add(button);
            } else if (action == InputConstants.RELEASE) {
                mouseDown.remove(button);
            }
        }
    }

    boolean isMouseDown(final int button) {
        synchronized (mouseDown) {
            return mouseDown.contains(button);
        }
    }

    private static int currentModifiers() {
        int mask = 0;
        if (isDown(InputConstants.KEY_LSHIFT) || isDown(InputConstants.KEY_RSHIFT)) {
            mask |= KeyModifiers.SHIFT;
        }
        if (isDown(InputConstants.KEY_LCONTROL) || isDown(InputConstants.KEY_RCONTROL)) {
            mask |= KeyModifiers.CONTROL;
        }
        if (isDown(InputConstants.KEY_LALT) || isDown(InputConstants.KEY_RALT)) {
            mask |= KeyModifiers.ALT;
        }
        return mask;
    }

    static int heldModifier() {
        if (isDown(InputConstants.KEY_LCONTROL) || isDown(InputConstants.KEY_RCONTROL)) {
            return KeyModifiers.CONTROL;
        }
        if (isDown(InputConstants.KEY_LSHIFT) || isDown(InputConstants.KEY_RSHIFT)) {
            return KeyModifiers.SHIFT;
        }
        if (isDown(InputConstants.KEY_LALT) || isDown(InputConstants.KEY_RALT)) {
            return KeyModifiers.ALT;
        }
        return KeyModifiers.NONE;
    }

    private static boolean isDown(final int key) {
        return InputConstants.isKeyDown(key);
    }

    private static void runOnClient(final Runnable task) {
        final Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }
        try {
            client.execute(task);
        } catch (final Throwable t) {
            LOGGER.debug("Could not schedule keybind update", t);
        }
    }
}
