package com.mypvpclient.module.trolls;

import com.mypvpclient.module.Module;
import com.mypvpclient.setting.BooleanSetting;
import com.mypvpclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

/**
 * Local UI notes only. {@code SimpleSoundInstance.forUI} does not leave the client.
 */
public class Radio extends Module {
	private static final int[] DRIFT = {0, 4, 7, 12, 16, 12, 7, 4, 0, 7, 12, 19, 16, 12, 7, 0};
	private static final int[] LANTERN = {12, 16, 19, 16, 12, 7, 4, 7, 12, 11, 7, 4, 7, 12, 16, 12};
	private static final int[] PIXEL = {0, 12, 0, 7, 3, 10, 7, 15, 12, 7, 3, 0, 7, 12, 19, 12};

	private final NumberSetting track = new NumberSetting("Track", this, 1.0, 1.0, 3.0, 1.0);
	private final NumberSetting tempo = new NumberSetting("Tempo", this, 4.0, 2.0, 12.0, 1.0);
	private final NumberSetting volume = new NumberSetting("Volume", this, 0.7, 0.2, 1.0, 0.1);
	private final BooleanSetting loop = new BooleanSetting("Loop", this, true);

	private int index;
	private int wait;
	private int playing;

	public Radio() {
		super("Radio", Category.TROLLS, GLFW.GLFW_KEY_UNKNOWN);
		setDescription("Plays a short original tune on your client. Nobody else hears it.");
		addSetting(track);
		addSetting(tempo);
		addSetting(volume);
		addSetting(loop);
	}

	@Override
	public void onEnable() {
		index = 0;
		wait = 0;
		playing = (int) track.getValue();
	}

	@Override
	public void onDisable() {
		index = 0;
		wait = 0;
	}

	@Override
	public void onTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getSoundManager() == null) {
			return;
		}
		int selected = (int) track.getValue();
		if (selected != playing) {
			playing = selected;
			index = 0;
			wait = 0;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		int[] notes = notesFor(playing);
		if (index >= notes.length) {
			if (!loop.isEnabled()) {
				setEnabled(false);
				return;
			}
			index = 0;
		}
		SoundEvent sound = switch (playing) {
			case 2 -> SoundEvents.NOTE_BLOCK_BELL.value();
			case 3 -> SoundEvents.NOTE_BLOCK_BIT.value();
			default -> SoundEvents.NOTE_BLOCK_HARP.value();
		};
		float pitch = (float) Math.pow(2.0, (notes[index] - 12) / 12.0);
		mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, (float) volume.getValue()));
		index++;
		wait = Math.max(0, (int) tempo.getValue() - 1);
	}

	private static int[] notesFor(int selected) {
		if (selected == 2) {
			return LANTERN;
		}
		if (selected == 3) {
			return PIXEL;
		}
		return DRIFT;
	}
}
