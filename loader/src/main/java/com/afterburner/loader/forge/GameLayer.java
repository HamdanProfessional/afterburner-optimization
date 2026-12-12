package com.afterburner.loader.forge;

import cpw.mods.jarhandling.SecureJar;
import java.lang.instrument.Instrumentation;
import java.lang.module.Configuration;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReference;
import java.lang.module.ResolvedModule;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.securemodules.SecureModuleClassLoader;
import net.minecraftforge.securemodules.SecureModuleFinder;
import net.minecraftforge.securemodules.SecureModuleReference;

final class GameLayer {
    private static final Object LOCK = new Object();
    private static final List<ModuleLayer> LIVE_LAYERS = new ArrayList<>();

    private static final Map<ModuleLayer, Set<Module>> MODULES = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    private GameLayer() {}

    static Set<Module> modules(final ModuleLayer layer) {
        final Set<Module> modules = MODULES.get(layer);
        return modules != null ? modules : layer.modules();
    }

    static ClassLoader gameClassLoader() {
        return GameLayer.class.getClassLoader();
    }

    static Set<String> knownPackages() {
        final ClassLoader loader = gameClassLoader();
        final Set<String> packages = new java.util.HashSet<>();
        final Map<String, ?> own = Access.get(loader, SecureModuleClassLoader.class, "packageToOurModules");
        final Map<String, ?> parents = Access.get(loader, SecureModuleClassLoader.class, "packageToParentLoader");
        packages.addAll(own.keySet());
        packages.addAll(parents.keySet());
        return packages;
    }

    static boolean isClassLoaded(final String className) {
        return loadedClass(className) != null;
    }

    static @org.jspecify.annotations.Nullable Class<?> loadedClass(final String className) {
        final ClassLoader loader = gameClassLoader();
        try {
            final java.lang.reflect.Method method = loader.getClass().getMethod("getLoadedClass", String.class);
            return (Class<?>) method.invoke(loader, className);
        } catch (final ReflectiveOperationException e) {
            return null;
        }
    }

    static ModuleLayer add(final List<SecureJar> jars) {
        synchronized (LOCK) {
            final ModuleLayer game = FMLLoader.getGameLayer();
            final ClassLoader loader = gameClassLoader();
            final Set<String> defined = new java.util.HashSet<>();
            LIVE_LAYERS.forEach(live -> live.modules().forEach(module -> defined.add(module.getName())));
            final List<SecureJar> fresh = jars.stream().filter(jar -> !defined.contains(jar.name())).toList();
            if (fresh.size() < jars.size()) {
                LiveForgeMods.LOGGER.info("Using the modules {} defined by an earlier load", jars.stream().map(SecureJar::name)
                        .filter(defined::contains).toList());
            }
            final Set<String> roots = fresh.stream().map(SecureJar::name).collect(Collectors.toSet());
            final ModuleFinder finder = SecureModuleFinder.of(fresh);
            final List<ModuleLayer> parents = new ArrayList<>();
            parents.add(game);
            parents.addAll(LIVE_LAYERS);
            final Configuration configuration = Configuration.resolve(finder, parents.stream().map(ModuleLayer::configuration).toList(),
                    ModuleFinder.of(), roots);

            final Map<String, ?> parentPackages = Access.get(loader, SecureModuleClassLoader.class, "packageToParentLoader");
            final Map<String, ?> ownPackages = Access.get(loader, SecureModuleClassLoader.class, "packageToOurModules");
            for (final ResolvedModule module : configuration.modules()) {
                for (final String pkg : module.reference().descriptor().packages()) {
                    if (ownPackages.containsKey(pkg) || parentPackages.containsKey(pkg)) {
                        throw new IllegalStateException("Package " + pkg + " of " + module.name()
                                + " is already provided by another loaded mod or library");
                    }
                }
            }

            final ModuleLayer layer = ModuleLayer.defineModules(configuration, parents, name -> loader).layer();
            register(loader, configuration);
            final Set<Module> modules = new java.util.LinkedHashSet<>(layer.modules());
            for (final SecureJar jar : jars) {
                layer.findModule(jar.name()).ifPresent(modules::add);
            }
            MODULES.put(layer, Set.copyOf(modules));
            LIVE_LAYERS.add(layer);
            readNewModules(layer, parents);
            return layer;
        }
    }

    private static void readNewModules(final ModuleLayer layer, final List<ModuleLayer> parents) {
        final Set<Module> added = layer.modules();
        if (added.isEmpty()) {
            return;
        }
        final Instrumentation instrumentation;
        try {
            instrumentation = LiveInstrumentation.get();
        } catch (final RuntimeException | LinkageError e) {
            LiveForgeMods.LOGGER.debug("Could not let the loaded mods read {}", added, e);
            return;
        }
        int count = 0;
        for (final ModuleLayer parent : parents) {
            for (final Module module : parent.modules()) {
                final java.lang.module.ModuleDescriptor descriptor = module.getDescriptor();
                if (descriptor == null || !descriptor.isAutomatic() || !instrumentation.isModifiableModule(module)) {
                    continue;
                }
                try {
                    instrumentation.redefineModule(module, added, Map.of(), Map.of(), Set.of(), Map.of());
                    count++;
                } catch (final RuntimeException e) {
                    LiveForgeMods.LOGGER.debug("Could not let {} read {}", module.getName(), added, e);
                }
            }
        }
        LiveForgeMods.LOGGER.debug("{} loaded modules now read {}", count, added);
    }

    private static void register(final ClassLoader loader, final Configuration configuration) {
        final Field modulesField = Access.field(SecureModuleClassLoader.class, "ourModules");
        final Field secureField = Access.field(SecureModuleClassLoader.class, "ourModulesSecure");
        final Field packagesField = Access.field(SecureModuleClassLoader.class, "packageToOurModules");

        final Map<String, ModuleReference> modules = new ConcurrentHashMap<>(Access.<Map<String, ModuleReference>>get(modulesField, loader));
        final Map<String, SecureModuleReference> secure = new ConcurrentHashMap<>(Access.<Map<String, SecureModuleReference>>get(secureField, loader));
        final Map<String, ResolvedModule> packages = new ConcurrentHashMap<>(Access.<Map<String, ResolvedModule>>get(packagesField, loader));

        final List<String> added = new ArrayList<>();
        for (final ResolvedModule module : configuration.modules()) {
            final ModuleReference reference = module.reference();
            modules.put(module.name(), reference);
            if (reference instanceof SecureModuleReference secureReference) {
                secure.put(module.name(), secureReference);
            }
            for (final String pkg : reference.descriptor().packages()) {
                packages.put(pkg, module);
            }
            added.add(module.name());
        }
        Access.set(modulesField, loader, modules);
        Access.set(secureField, loader, secure);
        Access.set(packagesField, loader, packages);
        LiveForgeMods.LOGGER.debug("Added modules {} to {}", added, loader);
    }
}
