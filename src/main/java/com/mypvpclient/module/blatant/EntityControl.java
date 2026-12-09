package com.mypvpclient.module.blatant;

import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.util.ClientKeys;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class EntityControl extends Module {
	private static final int HOVER_INTERVAL = 20;
	private static final double HOVER_DIP = -0.03;

	private final BooleanSetting saddleSpoof = new BooleanSetting("Saddle Spoof", this, true);
	private final NumberSetting mountSpeed = new NumberSetting("Mount Speed", this, 1.5, 0.2, 10.0, 0.1);
	private final BooleanSetting vehicleFly = new BooleanSetting("Vehicle Fly", this, true);
	private final NumberSetting verticalSpeed = new NumberSetting("Vertical Speed", this, 1.0, 0.2, 6.0, 0.1);
	private final BooleanSetting stepUp = new BooleanSetting("Step Up", this, true);
	private final NumberSetting superJump = new NumberSetting("Super Jump", this, 1.4, 0.5, 2.5, 0.1);
	private Entity ridden;
	private int flyTicks;

	public EntityControl() {
		super("EntityControl", Category.BLATANT, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Full control, hyper-speed, flight, and step-up for any unsaddled mount, boat, or vehicle.");
		addSetting(saddleSpoof);
		addSetting(mountSpeed);
		addSetting(vehicleFly);
		addSetting(verticalSpeed);
		addSetting(stepUp);
		addSetting(superJump);
	}

	public static boolean isSaddleSpoofActive() {
		EntityControl module = ModuleManager.getModule(EntityControl.class);
		return module != null && module.isEnabled() && module.saddleSpoof.isEnabled();
	}

	@Override
	public void onDisable() {
		releaseGravity();
		flyTicks = 0;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.player.getVehicle() != null) {
			mc.player.getVehicle().setNoGravity(false);
		}
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			releaseGravity();
			return;
		}
		Entity vehicle = mc.player.getVehicle();
		if (vehicle == null) {
			releaseGravity();
			flyTicks = 0;
			return;
		}
		if (ridden != null && ridden != vehicle) {
			ridden.setNoGravity(false);
		}
		ridden = vehicle;

		float yaw = mc.player.getYRot();
		vehicle.setYRot(yaw);
		vehicle.setYHeadRot(yaw);
		vehicle.resetFallDistance();
		mc.player.resetFallDistance();

		double[] horizontal = strafe(mc, yaw);
		Vec3 velocity = vehicle.getDeltaMovement();
		double vertical = velocity.y;
		if (vehicleFly.isEnabled()) {
			vehicle.setNoGravity(true);
			flyTicks++;
			boolean jump = mc.options.keyJump.isDown();
			boolean descend = mc.options.keySprint.isDown() || leftControl(mc);
			if (jump) {
				vertical = verticalSpeed.getValue();
			} else if (descend) {
				vertical = -verticalSpeed.getValue();
			} else if (flyTicks % HOVER_INTERVAL == 0) {
				vertical = HOVER_DIP;
			} else {
				vertical = 0.0;
			}
		} else {
			vehicle.setNoGravity(false);
			flyTicks = 0;
			if (mc.options.keyJump.isDown() && vehicle.onGround()) {
				vertical = superJump.getValue();
			}
		}
		vehicle.setDeltaMovement(horizontal[0], vertical, horizontal[1]);

		if (stepUp.isEnabled() && vehicle.horizontalCollision && mc.level != null) {
			AABB above = vehicle.getBoundingBox().move(0.0, 1.05, 0.0);
			if (mc.level.noCollision(vehicle, above)) {
				vehicle.setPos(vehicle.getX(), vehicle.getY() + 1.05, vehicle.getZ());
			}
		}
	}

	private void releaseGravity() {
		if (ridden != null) {
			ridden.setNoGravity(false);
			ridden = null;
		}
	}

	private double[] strafe(Minecraft mc, float yaw) {
		double forward = 0.0;
		double strafe = 0.0;
		if (mc.options.keyUp.isDown()) {
			forward += 1.0;
		}
		if (mc.options.keyDown.isDown()) {
			forward -= 1.0;
		}
		if (mc.options.keyLeft.isDown()) {
			strafe += 1.0;
		}
		if (mc.options.keyRight.isDown()) {
			strafe -= 1.0;
		}
		if (forward == 0.0 && strafe == 0.0) {
			return new double[] {0.0, 0.0};
		}
		double length = Math.hypot(forward, strafe);
		forward /= length;
		strafe /= length;
		double radians = Math.toRadians(yaw);
		double sin = Mth.sin(radians);
		double cos = Mth.cos(radians);
		double speed = mountSpeed.getValue();
		double vx = (-sin * forward - cos * strafe) * speed;
		double vz = (cos * forward - sin * strafe) * speed;
		return new double[] {vx, vz};
	}

	private static boolean leftControl(Minecraft mc) {
		if (mc.getWindow() == null) {
			return false;
		}
		return ClientKeys.isKeyDown(GLFW.GLFW_KEY_LEFT_CONTROL);
	}
}
