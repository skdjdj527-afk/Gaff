package net.umbra.spearpvp;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * One lunge cycle:  switch to best Lunge spear -> wait -> jab -> wait -> switch back -> wait.
 * Every wait is Config.delay ticks. A new cycle only starts after the previous one finished.
 */
public final class SpearLunger {
    private static final int HOTBAR = 9;
    private static final int MIN_FOOD = 6; // Lunge needs at least 6 hunger points

    private static final int S_SWITCHED = 1;  // on the spear, waiting to jab
    private static final int S_JABBED = 2;    // jabbed, waiting to switch back
    private static final int S_RESTORED = 3;  // switched back, waiting to finish

    private static boolean running;
    private static int state;
    private static int wait;
    private static int original;
    private static int target;

    private SpearLunger() {}

    public static void reset() {
        running = false;
        state = 0;
        wait = 0;
    }

    public static void tick(Minecraft mc, boolean want) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.screen != null || p.isDeadOrDying()) {
            abortAndRestore(mc);
            return;
        }

        if (!running) {
            if (want) start(mc, p);
            return;
        }

        Inventory inv = p.getInventory();
        int sel = inv.getSelectedSlot();
        int expected = (state == S_RESTORED) ? original : target;
        if (sel != expected) {
            // The player changed slot by hand: stop, don't fight them.
            reset();
            return;
        }

        if (wait > 0) {
            wait--;
            return;
        }

        switch (state) {
            case S_SWITCHED -> {
                if (lungeLevel(mc, inv.getItem(sel)) <= 0 || !canLunge(p)) {
                    abortAndRestore(mc);
                    return;
                }
                clickAttack(mc);
                wait = Config.delay - 1;
                state = S_JABBED;
            }
            case S_JABBED -> {
                if (original != target) {
                    inv.setSelectedSlot(original);
                }
                wait = Config.delay - 1;
                state = S_RESTORED;
            }
            case S_RESTORED -> reset();
            default -> reset();
        }
    }

    private static void start(Minecraft mc, LocalPlayer p) {
        if (!canLunge(p)) return;

        Inventory inv = p.getInventory();
        int best = -1;
        int bestLevel = 0;
        for (int i = 0; i < HOTBAR; i++) {
            int lvl = lungeLevel(mc, inv.getItem(i));
            if (lvl > bestLevel) { // ties keep the left-most slot
                bestLevel = lvl;
                best = i;
            }
        }
        if (best < 0) return;

        original = inv.getSelectedSlot();
        target = best;
        running = true;

        if (target != original) {
            inv.setSelectedSlot(target);
            state = S_SWITCHED;
            wait = Config.delay - 1;
        } else {
            clickAttack(mc);
            state = S_JABBED;
            wait = Config.delay - 1;
        }
    }

    private static void abortAndRestore(Minecraft mc) {
        if (running && mc.player != null) {
            Inventory inv = mc.player.getInventory();
            if ((state == S_SWITCHED || state == S_JABBED)
                    && inv.getSelectedSlot() == target && original != target) {
                inv.setSelectedSlot(original);
            }
        }
        reset();
    }

    private static boolean canLunge(LocalPlayer p) {
        return p.getFoodData().getFoodLevel() >= MIN_FOOD
                && !p.isInWater()
                && !p.isFallFlying();
    }

    private static int lungeLevel(Minecraft mc, ItemStack stack) {
        if (stack.isEmpty() || mc.level == null) return 0;
        Holder<Enchantment> lunge = mc.level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.LUNGE);
        return EnchantmentHelper.getItemEnchantmentLevel(lunge, stack);
    }

    /** Simulates one click of the attack key, so the game runs its normal jab logic. */
    private static void clickAttack(Minecraft mc) {
        KeyMapping.click(InputConstants.getKey(mc.options.keyAttack.saveString()));
    }
}
