package dev.storyfolk.menu;

import dev.storyfolk.ModRegistry;
import dev.storyfolk.core.NpcProfile;
import dev.storyfolk.entity.NpcEntity;
import dev.storyfolk.item.NpcWandItem;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Інвентар NPC: 6 слотів спорядження та 9 слотів здобичі. Слоти NPC "примарні":
 * клік із предметом записує його копію, клік порожньою рукою очищає слот.
 */
public class NpcInventoryMenu extends AbstractContainerMenu {
    public static final int EQUIPMENT = 6;
    public static final int GHOSTS = EQUIPMENT + NpcProfile.DROP_SLOTS;
    /** Порядок слотів на екрані: шолом, нагрудник, поножі, черевики, права, ліва рука. */
    private static final EquipmentSlot[] ORDER = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
    private static final int[] CHANCES = {100, 75, 50, 25, 10, 5, 1};

    private final SimpleContainer ghosts = new SimpleContainer(GHOSTS);
    private final ContainerData chances;
    private final NpcEntity npc;

    public NpcInventoryMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    private NpcInventoryMenu(int id, Inventory inventory, NpcEntity npc) {
        super(ModRegistry.INVENTORY.get(), id);
        this.npc = npc;
        chances = new SimpleContainerData(NpcProfile.DROP_SLOTS);
        if (npc != null) {
            for (int i = 0; i < EQUIPMENT; i++) ghosts.setItem(i, npc.getItemBySlot(ORDER[i]).copy());
            for (int i = 0; i < NpcProfile.DROP_SLOTS; i++) {
                ghosts.setItem(EQUIPMENT + i, npc.drop(i));
                chances.set(i, npc.dropChance(i));
            }
        }
        for (int i = 0; i < EQUIPMENT; i++) addSlot(new Ghost(i, 8 + i * 18, 18));
        for (int i = 0; i < NpcProfile.DROP_SLOTS; i++) addSlot(new Ghost(EQUIPMENT + i, 8 + i * 18, 52));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, 98 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, 156));
        addDataSlots(chances);
    }

    public static void open(ServerPlayer player, NpcEntity npc) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new NpcInventoryMenu(id, inventory, npc),
                Component.literal(npc.profile().name)));
    }

    public int chance(int index) {
        return chances.get(index);
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (slot >= 0 && slot < GHOSTS) {
            if (type == ClickType.PICKUP) set(slot, getCarried().copy());
            else if (type == ClickType.QUICK_MOVE) set(slot, ItemStack.EMPTY);
            return;
        }
        super.clicked(slot, button, type, player);
    }

    private void set(int slot, ItemStack stack) {
        // у спорядження йде один предмет, у здобич - ціла стопка
        if (slot < EQUIPMENT && !stack.isEmpty()) stack.setCount(1);
        ghosts.setItem(slot, stack);
        if (npc == null) return;
        if (slot < EQUIPMENT) npc.setEquipment(ORDER[slot], stack);
        else npc.setDrop(slot - EQUIPMENT, stack);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id < 0 || id >= NpcProfile.DROP_SLOTS) return false;
        int next = CHANCES[0];
        for (int i = 0; i < CHANCES.length - 1; i++) {
            if (CHANCES[i] == chances.get(id)) next = CHANCES[i + 1];
        }
        chances.set(id, next);
        if (npc != null) npc.setDropChance(id, next);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.index >= GHOSTS;
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return slot.index >= GHOSTS;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide) return true;
        return npc != null && npc.isAlive() && npc.distanceToSqr(player) < 256.0D
                && player instanceof ServerPlayer server && NpcWandItem.canEdit(server);
    }

    private class Ghost extends Slot {
        private Ghost(int index, int x, int y) {
            super(ghosts, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }
    }
}
