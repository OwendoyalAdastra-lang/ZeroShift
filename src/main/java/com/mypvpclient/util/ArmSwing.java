package com.mypvpclient.util;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

/**
 * 26.2 swings with {@code swing(InteractionHand)}. 26.3 removed that overload
 * and takes a {@code SwingAnimation}, returning boolean. The handle is bound
 * once so the jar does not hard-link either descriptor.
 */
public final class ArmSwing {
	private static final MethodHandle SWING = bind();
	private static final MethodHandle IS_SWINGING = bindIsSwinging();

	private ArmSwing() {
	}

	/**
	 * 26.2 exposes {@code LivingEntity.swinging}. 26.3 removed that field and
	 * reads the swing through {@code isSwinging()}.
	 */
	public static boolean isSwinging(LivingEntity entity) {
		if (entity == null || IS_SWINGING == null) {
			return false;
		}
		try {
			return (boolean) IS_SWINGING.invokeExact(entity);
		} catch (Throwable ignored) {
			return false;
		}
	}

	public static void swing(LivingEntity entity, InteractionHand hand) {
		if (entity == null || hand == null || SWING == null) {
			return;
		}
		try {
			SWING.invokeExact(entity, hand);
		} catch (Throwable ignored) {
		}
	}

	private static MethodHandle bind() {
		MethodHandles.Lookup lookup = MethodHandles.publicLookup();
		try {
			return lookup.findVirtual(
					LivingEntity.class,
					"swing",
					MethodType.methodType(void.class, InteractionHand.class));
		} catch (NoSuchMethodException | IllegalAccessException ignored) {
			// 26.3 and later.
		}
		try {
			Class<?> animation = Class.forName("net.minecraft.world.item.component.SwingAnimation");
			Object fallback = animation.getField("DEFAULT").get(null);
			MethodHandle animated = lookup.findVirtual(
					LivingEntity.class,
					"swing",
					MethodType.methodType(boolean.class, InteractionHand.class, animation, boolean.class));
			MethodHandle bound = MethodHandles.insertArguments(animated, 2, fallback, Boolean.FALSE);
			return bound.asType(MethodType.methodType(void.class, LivingEntity.class, InteractionHand.class));
		} catch (ReflectiveOperationException ignored) {
			return null;
		}
	}

	private static MethodHandle bindIsSwinging() {
		MethodHandles.Lookup lookup = MethodHandles.publicLookup();
		try {
			return lookup.findVirtual(
					LivingEntity.class,
					"isSwinging",
					MethodType.methodType(boolean.class));
		} catch (NoSuchMethodException | IllegalAccessException ignored) {
			// 26.2 still has the public field.
		}
		try {
			return lookup.findGetter(LivingEntity.class, "swinging", boolean.class);
		} catch (NoSuchFieldException | IllegalAccessException ignored) {
			return null;
		}
	}
}
