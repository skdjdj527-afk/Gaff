package net.umbra.spearpvp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.umbra.spearpvp.mixin.MinecraftAccessor;
import net.umbra.spearpvp.mixin.MultiPlayerGameModeAccessor;

/**
 * One lunge cycle, every step has its own setting:
 *
 *   wait(switchDelay) -> SWITCH to best Lunge spear -> wait(hitDelay)
 *   -> [wait for attack bar >= chargePercent] -> HIT (jab in the air)
 *   -> wait(restoreDelay) -> SWITCH BACK
 *
 * With every setting at 0 the whole cycle runs inside a single tick.
 * The spear must already be in the hotbar; no empty slot is needed.
 */
public final class SpearLunger {
    private static final int HOTBAR = 9;
    private static final int MIN_FOOD = 6;          // Lunge needs at least 6 hunger points
    private static final int MAX_CHARGE_WAIT = 200; // safety: never wait more than 10 s for the bar

    private static final int STEP_SWITCH = 0;
    private static final int STEP_HIT = 1;
    private static final int STEP_RESTORE = 2;

    private static boolean running;
    private static int step;
    private static int wait;
    private static int original;
    private static int target;
    private static int chargeWaited;

    private SpearLunger() {}

    public static void reset() {
        running = false;
        step = STEP_SWITCH;
        wait = 0;
        chargeWaited = 0;
    }

    public static void tick(Minecraft mc, boolean want) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null || mc.screen != null || p.isDeadOrDying()) {
            abortAndRestore(mc);
            return;
        }

        if (!running) {
            if (!want || !begin(mc, p)) return;
            if (wait > 0) return; // switch delay > 0: first step runs on a later tick
        } else {
            // The player changed slot by hand between ticks: stop, don't fight them.
            int expected = (step == STEP_SWITCH) ? original : target;
            if (p.getInventory().getSelectedSlot() != expected) {
                reset();
                return;
            }
        }

        for (int guard = 0; running && guard < 16; guard++) {
            if (wait > 0) {
                wait--;
                if (wait > 0) return;
            }
            if (runStep(mc, p)) return; // true = come back next tick
            if (wait > 0) return;
        }
    }

    private static boolean begin(Minecraft mc, LocalPlayer p) {
        if (!canLunge(p)) return false;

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
        if (best < 0) return false;

        original = inv.getSelectedSlot();
        target = best;
        step = STEP_SWITCH;
        wait = Config.switchDelay;
        chargeWaited = 0;
        running = true;
        return true;
    }

    /** @return true if we must wait for the next tick before running the next step. */
    private static boolean runStep(Minecraft mc, LocalPlayer p) {
        Inventory inv = p.getInventory();
        switch (step) {
            case STEP_SWITCH -> {
                if (target != original) {
                    selectSlot(mc, inv, target);
                }
                step = STEP_HIT;
                wait = Config.hitDelay;
                return false;
            }
            case STEP_HIT -> {
                if (lungeLevel(mc, inv.getItem(inv.getSelectedSlot())) <= 0 || !canLunge(p)) {
                    step = STEP_RESTORE;
                    wait = 0;
                    return false;
                }
                if (Config.chargePercent > 0
                        && chargeWaited < MAX_CHARGE_WAIT
                        && p.getAttackStrengthScale(0.0F) < Config.chargePercent / 100.0F) {
                    chargeWaited++;
                    return true;
                }
                attack(mc);
                step = STEP_RESTORE;
                wait = Config.restoreDelay;
                return false;
            }
            default -> {
                if (inv.getSelectedSlot() != original) {
                    selectSlot(mc, inv, original);
                }
                reset();
                return false;
            }
        }
    }

    private static void abortAndRestore(Minecraft mc) {
        if (running && mc.player != null && mc.gameMode != null) {
            Inventory inv = mc.player.getInventory();
            if (step != STEP_SWITCH && inv.getSelectedSlot() == target && original != target) {
                selectSlot(mc, inv, original);
            }
        }
        reset();
    }

    /** Selects the slot and tells the server immediately. */
    private static void selectSlot(Minecraft mc, Inventory inv, int slot) {
        inv.setSelectedSlot(slot);
        ((MultiPlayerGameModeAccessor) (Object) mc.gameMode).umbra$syncSelectedSlot();
    }

    /** Runs the game's own left-click action, ignoring the forced delay after an air swing. */
    private static void attack(Minecraft mc) {
        MinecraftAccessor acc = (MinecraftAccessor) (Object) mc;
        acc.umbra$setMissTime(0);
        acc.umbra$startAttack();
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
}
