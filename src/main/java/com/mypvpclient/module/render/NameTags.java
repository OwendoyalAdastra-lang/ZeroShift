package com.mypvpclient.module.render;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class NameTags extends Module {
	public static final RenderStateDataKey<Boolean> MARK = RenderStateDataKey.create();

	private static final float BASE_SCALE = 0.025f;

	private final BooleanSetting showHealth = new BooleanSetting("Show Health", this, true);
	private final BooleanSetting showDistance = new BooleanSetting("Show Distance", this, true);
	private final NumberSetting scale = new NumberSetting("Scale", this, 1.0, 0.5, 2.0, 0.1);

	public NameTags() {
		super("NameTags", Category.RENDER, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Renders clear scaled health and distance tags above players.");
		addSetting(showHealth);
		addSetting(showDistance);
		addSetting(scale);
	}

	public void extract(Entity entity, EntityRenderState state, float partialTick) {
		if (!isEnabled()) {
			if (Boolean.TRUE.equals(state.getData(MARK))) {
				state.setData(MARK, Boolean.FALSE);
			}
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (!(entity instanceof Player player) || mc.player == null || player == mc.player || player.isSpectator() || !player.isAlive()) {
			state.setData(MARK, Boolean.FALSE);
			return;
		}

		float health = player.getHealth();
		float maxHealth = Math.max(1.0f, player.getMaxHealth());
		ChatFormatting healthColor = health / maxHealth > 0.6f ? ChatFormatting.GREEN : health / maxHealth > 0.3f ? ChatFormatting.YELLOW : ChatFormatting.RED;
		double blocks = mc.player.distanceTo(player);
		MutableComponent tag = Component.empty().append(player.getDisplayName().copy());
		if (showHealth.isEnabled()) {
			tag.append(Component.literal(" " + String.format(Locale.ROOT, "%.1f", health) + " HP").withStyle(healthColor));
		}
		if (showDistance.isEnabled()) {
			tag.append(Component.literal(" " + String.format(Locale.ROOT, "%.1f", blocks) + "m").withStyle(ChatFormatting.AQUA));
		}

		Vec3 attachment = player.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, player.getYRot(partialTick));
		if (attachment == null) {
			attachment = new Vec3(0.0, player.getBbHeight(), 0.0);
		}
		state.nameTag = tag;
		state.nameTagAttachment = attachment;
		state.isDiscrete = false;
		state.setData(MARK, Boolean.TRUE);
	}

	public boolean capture(EntityRenderState state) {
		return isEnabled() && Boolean.TRUE.equals(state.getData(MARK));
	}

	public boolean submit(EntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.nameTag == null || state.nameTagAttachment == null || camera == null || camera.orientation == null) {
			return false;
		}
		Font font = Minecraft.getInstance().font;
		if (font == null) {
			return false;
		}

		float blocks = (float) Math.sqrt(Math.max(0.0, state.distanceToCameraSq));
		float scale = BASE_SCALE * (float) this.scale.getValue() * Mth.clamp(blocks / 12.0f, 1.0f, 2.5f);
		float x = -font.width(state.nameTag) / 2.0f;

		pose.pushPose();
		pose.translate(state.nameTagAttachment.x, state.nameTagAttachment.y + 0.5, state.nameTagAttachment.z);
		pose.mulPose(camera.orientation);
		pose.scale(scale, -scale, scale);
		collector.submitText(
			pose,
			x,
			0.0f,
			state.nameTag.getVisualOrderText(),
			false,
			Font.DisplayMode.SEE_THROUGH,
			LightCoordsUtil.FULL_BRIGHT,
			0xFFFFFFFF,
			0xE0101418,
			0
		);
		pose.popPose();
		return true;
	}
}
