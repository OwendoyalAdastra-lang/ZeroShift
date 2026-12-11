package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mypvpclient.util.FriendManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import org.lwjgl.glfw.GLFW;

public class ESP extends Module {
	private static final int PLAYERS = 0xFFFF3355;
	private static final int FRIENDS = 0xFF3DFF7A;
	private static final int CRYSTALS = 0xFFD24DFF;
	private static final int HOSTILE = 0xFFFF6A2A;
	private static final int ANIMALS = 0xFF9DFF6A;
	private static final int ITEMS = 0xFFFFE14A;
	private static final int PROJECTILES = 0xFF3DDCFF;

	private final BooleanSetting players = new BooleanSetting("Players", this, true);
	private final BooleanSetting friends = new BooleanSetting("Friends", this, true);
	private final BooleanSetting crystals = new BooleanSetting("Crystals", this, true);
	private final BooleanSetting hostile = new BooleanSetting("Hostile", this, false);
	private final BooleanSetting animals = new BooleanSetting("Animals", this, false);
	private final BooleanSetting items = new BooleanSetting("Items", this, false);
	private final BooleanSetting projectiles = new BooleanSetting("Projectiles", this, false);
	private final BooleanSetting invisibles = new BooleanSetting("Invisibles", this, true);
	private final NumberSetting range = new NumberSetting("Range", this, 128.0, 16.0, 256.0, 8.0);

	public ESP() {
		super("ESP", Category.RENDER, GLFW.GLFW_KEY_X);
		setDescription("Outlines players, crystals, mobs, items, and projectiles through walls.");
		addSetting(players);
		addSetting(friends);
		addSetting(crystals);
		addSetting(hostile);
		addSetting(animals);
		addSetting(items);
		addSetting(projectiles);
		addSetting(invisibles);
		addSetting(range);
	}

	public boolean shouldHighlight(Entity entity) {
		return colorFor(entity) != 0;
	}

	/** Opaque outline color, or 0 when this entity is left alone. */
	public int outlineColor(Entity entity) {
		return colorFor(entity);
	}

	private int colorFor(Entity entity) {
		if (!isEnabled() || entity == null || entity.isRemoved() || entity.isSpectator()) {
			return 0;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || entity == mc.player) {
			return 0;
		}
		double max = range.getValue();
		if (mc.player.distanceToSqr(entity) > max * max) {
			return 0;
		}
		if (!invisibles.isEnabled() && entity.isInvisible()) {
			return 0;
		}
		if (entity instanceof Player player) {
			if (FriendManager.isFriend(player.getName().getString())) {
				return friends.isEnabled() ? FRIENDS : 0;
			}
			return players.isEnabled() ? PLAYERS : 0;
		}
		if (crystals.isEnabled() && entity instanceof EndCrystal) {
			return CRYSTALS;
		}
		if (projectiles.isEnabled() && entity instanceof Projectile) {
			return PROJECTILES;
		}
		if (hostile.isEnabled() && entity instanceof Enemy) {
			return HOSTILE;
		}
		if (animals.isEnabled() && (entity instanceof Animal || entity instanceof WaterAnimal)) {
			return ANIMALS;
		}
		if (items.isEnabled() && entity instanceof ItemEntity) {
			return ITEMS;
		}
		return 0;
	}
}
