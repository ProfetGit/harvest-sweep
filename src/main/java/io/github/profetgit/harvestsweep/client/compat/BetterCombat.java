package io.github.profetgit.harvestsweep.client.compat;

import io.github.profetgit.harvestsweep.HarvestSweep;
import java.lang.reflect.Method;
import net.minecraft.world.entity.Entity;

/**
 * Better Combat poses the whole player for its attacks but knows nothing of a hoe sweep, so the body only flicked an arm.
 * A sweep now plays its two-handed horizontal slash. Same names in its 1.x to 3.x versions; reflection, no dependency.
 */
public final class BetterCombat {
    /** With this upswing its animations land the blade a quarter into their length. */
    private static final float UPSWING = 0.25f;
    private static final String SLASH = "bettercombat:two_handed_slash_horizontal_right";

    private static boolean looked;
    private static Class<?> animatable;
    private static Method play;
    private static Object twoHanded, offHand;
    /** For the tests: off = as without this class; swings played. */
    public static boolean enabled = true;
    public static int played;

    private BetterCombat() {
    }

    public static boolean present() {
        if (!looked) {
            looked = true;
            try {
                ClassLoader cl = BetterCombat.class.getClassLoader();
                Class<?> type = Class.forName("net.bettercombat.client.animation.PlayerAttackAnimatable", false, cl);
                Class<?> hand = Class.forName("net.bettercombat.logic.AnimatedHand", true, cl);
                play = type.getMethod("playAttackAnimation", String.class, hand, float.class, float.class);
                for (Object h : hand.getEnumConstants()) {
                    if (h.toString().equals("TWO_HANDED")) twoHanded = h;
                    if (h.toString().equals("OFF_HAND")) offHand = h;
                }
                animatable = type;
            } catch (ClassNotFoundException e) {
                // not installed
            } catch (ReflectiveOperationException | LinkageError e) {
                HarvestSweep.LOG.warn("Harvest Sweep: this Better Combat version is not supported ({})", e.toString());
            }
        }
        return animatable != null;
    }

    /** {@code contact}: the tick the blade reaches the first crop. Better Combat mirrors it for left-handed players itself. */
    public static void sweep(Entity sweeper, boolean mainHand, int contact) {
        if (!enabled || !present() || !animatable.isInstance(sweeper)) return;
        try {
            play.invoke(sweeper, SLASH, mainHand ? twoHanded : offHand, Math.max(6f, contact / UPSWING), UPSWING);
            played++;
        } catch (ReflectiveOperationException | RuntimeException e) {
            HarvestSweep.LOG.warn("Harvest Sweep: Better Combat swing failed, switched off ({})", e.toString());
            enabled = false;
        }
    }
}
