package com.afterburner.loader.service;

import com.afterburner.loader.api.menu.ChestMenuBuilder;
import com.afterburner.loader.api.menu.MenuClick;
import com.afterburner.loader.api.menu.MenuHandle;
import com.afterburner.loader.api.menu.Menus;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class MenusImpl implements Menus {
    private final String owner;
    private final Logger logger;
    private final Set<Session> sessions = Collections.newSetFromMap(new ConcurrentHashMap<>());

    public MenusImpl(final String owner, final Logger logger) {
        this.owner = owner;
        this.logger = logger;
    }

    private static MenuType<ChestMenu> chestType(final int rows) {
        return switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
    }

    @Override
    public ChestMenuBuilder chest(final Component title, final int rows) {
        if (rows < 1 || rows > 6) {
            throw new IllegalArgumentException("A chest menu has 1 to 6 rows, got " + rows);
        }
        return new Builder(title, rows);
    }

    @Override
    public void openContainer(final ServerPlayer player, final Component title, final Container container) {
        final int size = container.getContainerSize();
        if (size == 5) {
            player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new HopperMenu(id, inventory, container), title));
            return;
        }
        if (size == 0 || size % 9 != 0 || size > 54) {
            throw new IllegalArgumentException("Containers must have 5 slots or a multiple of 9 up to 54, got " + size);
        }
        final int rows = size / 9;
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new ChestMenu(chestType(rows), id, inventory, container, rows) {
                    @Override
                    public boolean stillValid(final Player who) {
                        return true;
                    }
                }, title));
    }

    private static ContainerLevelAccess access(final ServerPlayer player) {
        return ContainerLevelAccess.create(player.level(), player.blockPosition());
    }

    @Override
    public void openCrafting(final ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new CraftingMenu(id, inventory, access(player)) {
            @Override
            public boolean stillValid(final Player who) {
                return true;
            }
        }, Component.translatable("container.crafting")));
    }

    @Override
    public void openAnvil(final ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new AnvilMenu(id, inventory, access(player)) {
            @Override
            public boolean stillValid(final Player who) {
                return true;
            }
        }, Component.translatable("container.repair")));
    }

    @Override
    public void openEnchanting(final ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new EnchantmentMenu(id, inventory, access(player)) {
            @Override
            public boolean stillValid(final Player who) {
                return true;
            }
        }, Component.translatable("container.enchant")));
    }

    @Override
    public void openSmithing(final ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new SmithingMenu(id, inventory, access(player)) {
            @Override
            public boolean stillValid(final Player who) {
                return true;
            }
        }, Component.translatable("container.upgrade")));
    }

    @Override
    public void openStonecutter(final ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new StonecutterMenu(id, inventory, access(player)) {
            @Override
            public boolean stillValid(final Player who) {
                return true;
            }
        }, Component.translatable("container.stonecutter")));
    }

    @Override
    public void openGrindstone(final ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new GrindstoneMenu(id, inventory, access(player)) {
            @Override
            public boolean stillValid(final Player who) {
                return true;
            }
        }, Component.translatable("container.grindstone_title")));
    }

    @Override
    public void openLoom(final ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new LoomMenu(id, inventory, access(player)) {
            @Override
            public boolean stillValid(final Player who) {
                return true;
            }
        }, Component.translatable("container.loom")));
    }

    @Override
    public void openCartography(final ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new CartographyTableMenu(id, inventory, access(player)) {
                    @Override
                    public boolean stillValid(final Player who) {
                        return true;
                    }
                }, Component.translatable("container.cartography_table")));
    }

    @Override
    public void openEnderChest(final ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> ChestMenu.threeRows(id, inventory, player.getEnderChestInventory()),
                Component.translatable("container.enderchest")));
    }

    @Override
    public void close(final ServerPlayer player) {
        final MinecraftServer server = player.level().getServer();
        if (server != null) {
            server.execute(player::closeContainer);
        }
    }

    public void dispose() {
        for (final Session session : Set.copyOf(sessions)) {
            session.closeNow();
        }
        sessions.clear();
    }

    private final class Builder implements ChestMenuBuilder {
        private final Component title;
        private final int rows;
        private final SimpleContainer contents;
        private final Map<Integer, Consumer<MenuClick>> buttons = new ConcurrentHashMap<>();
        private boolean storage;
        private OnClose onClose;

        private Builder(final Component title, final int rows) {
            this.title = title;
            this.rows = rows;
            this.contents = new SimpleContainer(rows * 9);
        }

        private void checkSlot(final int slot) {
            if (slot < 0 || slot >= rows * 9) {
                throw new IllegalArgumentException("Slot " + slot + " is outside the " + rows + "-row menu");
            }
        }

        @Override
        public ChestMenuBuilder button(final int slot, final ItemStack icon, final Consumer<MenuClick> onClick) {
            checkSlot(slot);
            contents.setItem(slot, icon.copy());
            buttons.put(slot, Objects.requireNonNull(onClick, "onClick"));
            return this;
        }

        @Override
        public ChestMenuBuilder item(final int slot, final ItemStack stack) {
            checkSlot(slot);
            contents.setItem(slot, stack.copy());
            return this;
        }

        @Override
        public ChestMenuBuilder fill(final ItemStack stack) {
            for (int i = 0; i < contents.getContainerSize(); i++) {
                if (contents.getItem(i).isEmpty()) {
                    contents.setItem(i, stack.copy());
                }
            }
            return this;
        }

        @Override
        public ChestMenuBuilder storage() {
            storage = true;
            return this;
        }

        @Override
        public ChestMenuBuilder onClose(final OnClose callback) {
            onClose = callback;
            return this;
        }

        @Override
        public MenuHandle open(final ServerPlayer player) {
            final Session session = new Session(player, title, rows, contents, Map.copyOf(buttons), storage, onClose);
            sessions.add(session);
            session.open();
            return session;
        }
    }

    private final class Session implements MenuHandle {
        private final ServerPlayer player;
        private final int rows;
        private final SimpleContainer contents;
        private final Map<Integer, Consumer<MenuClick>> buttons;
        private final boolean storage;
        private final ChestMenuBuilder.OnClose onClose;
        private Component title;
        private HotChestMenu menu;
        private boolean reopening;
        private boolean closed;

        private Session(final ServerPlayer player, final Component title, final int rows, final SimpleContainer contents,
                        final Map<Integer, Consumer<MenuClick>> buttons, final boolean storage,
                        final ChestMenuBuilder.OnClose onClose) {
            this.player = player;
            this.title = title;
            this.rows = rows;
            this.contents = contents;
            this.buttons = new ConcurrentHashMap<>(buttons);
            this.storage = storage;
            this.onClose = onClose;
        }

        private void open() {
            player.openMenu(new SimpleMenuProvider((id, inventory, p) -> {
                menu = new HotChestMenu(this, id, inventory);
                return menu;
            }, title));
        }

        @Override
        public ServerPlayer player() {
            return player;
        }

        @Override
        public Container contents() {
            return contents;
        }

        @Override
        public void set(final int slot, final ItemStack stack) {
            if (slot >= 0 && slot < contents.getContainerSize()) {
                contents.setItem(slot, stack.copy());
            }
        }

        @Override
        public void button(final int slot, final ItemStack icon, final Consumer<MenuClick> onClick) {
            if (slot < 0 || slot >= contents.getContainerSize()) {
                throw new IllegalArgumentException("Slot " + slot + " is outside the menu");
            }
            contents.setItem(slot, icon.copy());
            if (onClick == null) {
                buttons.remove(slot);
            } else {
                buttons.put(slot, onClick);
            }
        }

        @Override
        public boolean isOpen() {
            return !closed && menu != null && player.containerMenu == menu;
        }

        @Override
        public void retitle(final Component newTitle) {
            this.title = newTitle;
            if (isOpen()) {
                reopening = true;
                try {
                    open();
                } finally {
                    reopening = false;
                }
            }
        }

        @Override
        public void close() {
            if (isOpen()) {
                MenusImpl.this.close(player);
            }
        }

        private void closeNow() {
            if (isOpen()) {
                player.closeContainer();
            }
        }

        private void closed(final HotChestMenu which) {
            if (reopening || which != menu || closed) {
                return;
            }
            closed = true;
            sessions.remove(this);
            if (onClose != null) {
                try {
                    onClose.closed(player, contents);
                } catch (final Throwable t) {
                    logger.error("Menu close handler of hot mod {} failed", owner, t);
                }
            }
        }

        private void click(final int slot, final int button, final ContainerInput input) {
            final Consumer<MenuClick> handler = buttons.get(slot);
            if (handler == null) {
                return;
            }
            final MenuClick click = new MenuClick() {
                @Override
                public ServerPlayer player() {
                    return player;
                }

                @Override
                public int slot() {
                    return slot;
                }

                @Override
                public int button() {
                    return button;
                }

                @Override
                public boolean isShiftClick() {
                    return input == ContainerInput.QUICK_MOVE;
                }

                @Override
                public boolean isRightClick() {
                    return button == 1;
                }

                @Override
                public MenuHandle menu() {
                    return Session.this;
                }

                @Override
                public void close() {
                    Session.this.close();
                }
            };
            try {
                handler.accept(click);
            } catch (final Throwable t) {
                logger.error("Menu button handler of hot mod {} failed", owner, t);
            }
        }
    }

    private static final class HotChestMenu extends ChestMenu {
        private final Session session;
        private final int topSize;

        private HotChestMenu(final Session session, final int id, final Inventory inventory) {
            super(chestType(session.rows), id, inventory, session.contents, session.rows);
            this.session = session;
            this.topSize = session.rows * 9;
        }

        private boolean isTop(final int slotIndex) {
            return slotIndex >= 0 && slotIndex < topSize;
        }

        @Override
        public void clicked(final int slotIndex, final int buttonNum, final ContainerInput input, final Player player) {
            if (isTop(slotIndex) && session.buttons.containsKey(slotIndex)) {
                session.click(slotIndex, buttonNum, input);
                sendAllDataToRemote();
                return;
            }
            if (!session.storage && (isTop(slotIndex) || input == ContainerInput.QUICK_MOVE
                    || input == ContainerInput.PICKUP_ALL)) {
                sendAllDataToRemote();
                return;
            }
            super.clicked(slotIndex, buttonNum, input, player);
        }

        @Override
        public ItemStack quickMoveStack(final Player player, final int slotIndex) {
            return session.storage ? super.quickMoveStack(player, slotIndex) : ItemStack.EMPTY;
        }

        @Override
        public boolean canTakeItemForPickAll(final ItemStack carried, final Slot target) {
            return (session.storage || target.container != session.contents) && super.canTakeItemForPickAll(carried, target);
        }

        @Override
        public boolean canDragTo(final Slot slot) {
            return (session.storage || slot.container != session.contents) && super.canDragTo(slot);
        }

        @Override
        public boolean stillValid(final Player player) {
            return true;
        }

        @Override
        public void removed(final Player player) {
            super.removed(player);
            session.closed(this);
        }
    }
}
