package com.mypvpclient.util;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.item.component.SwingAnimation;

/**
 * 26.2 stabs with {@code piercingAttack(PiercingWeapon)} and swings separately.
 * 26.3 takes a {@code SwingAnimation} first and swings inside that call.
 * A direct 26.2 call throws NoSuchMethodError on 26.3.
 */
public final class SpearStab {
	private static final MethodHandle ONE_ARG = bindOneArg();
	private static final MethodHandle TWO_ARG = bindTwoArg();
	/** 26.2 calls it SWING_ANIMATION. 26.3 renamed it ATTACK_ANIMATION. A direct read crashes. */
	private static final DataComponentType<?> ATTACK_ANIMATION = findComponent("ATTACK_ANIMATION", "SWING_ANIMATION");

	private SpearStab() {
	}

	public static void stab(MultiPlayerGameMode mode, LocalPlayer player, ItemStack stack, PiercingWeapon piercing) {
		if (mode == null || player == null || piercing == null) {
			return;
		}
		if (ONE_ARG != null) {
			try {
				ONE_ARG.invokeExact(mode, piercing);
			} catch (Throwable ignored) {
				return;
			}
			ArmSwing.swing(player, InteractionHand.MAIN_HAND);
			return;
		}
		if (TWO_ARG == null) {
			return;
		}
		SwingAnimation animation = animationOf(stack);
		try {
			TWO_ARG.invokeExact(mode, animation, piercing);
		} catch (Throwable ignored) {
		}
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static SwingAnimation animationOf(ItemStack stack) {
		if (stack != null && ATTACK_ANIMATION != null) {
			// The compile classpath is 26.2, so the component type is only known at runtime.
			Object value = stack.get((DataComponentType) ATTACK_ANIMATION);
			if (value instanceof SwingAnimation animation) {
				return animation;
			}
		}
		return new SwingAnimation(SwingAnimationType.STAB, 6);
	}

	@SuppressWarnings("unchecked")
	private static DataComponentType<?> findComponent(String... names) {
		for (String name : names) {
			try {
				Object value = DataComponents.class.getField(name).get(null);
				if (value instanceof DataComponentType<?> type) {
					return type;
				}
			} catch (ReflectiveOperationException ignored) {
			}
		}
		return null;
	}

	private static MethodHandle bindOneArg() {
		try {
			return MethodHandles.publicLookup().findVirtual(
				MultiPlayerGameMode.class,
				"piercingAttack",
				MethodType.methodType(void.class, PiercingWeapon.class));
		} catch (NoSuchMethodException | IllegalAccessException ignored) {
			return null;
		}
	}

	private static MethodHandle bindTwoArg() {
		try {
			return MethodHandles.publicLookup().findVirtual(
				MultiPlayerGameMode.class,
				"piercingAttack",
				MethodType.methodType(void.class, SwingAnimation.class, PiercingWeapon.class));
		} catch (NoSuchMethodException | IllegalAccessException ignored) {
			return null;
		}
	}
}
