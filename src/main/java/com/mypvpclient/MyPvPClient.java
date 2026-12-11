package com.mypvpclient;

import com.mypvpclient.alt.AltManager;
import com.mypvpclient.config.ConfigManager;
import com.mypvpclient.module.Module;
import com.mypvpclient.module.ModuleManager;
import com.mypvpclient.module.blatant.AirWalk;
import com.mypvpclient.module.blatant.AntiAim;
import com.mypvpclient.module.blatant.BowSpam;
import com.mypvpclient.module.blatant.FastUse;
import com.mypvpclient.module.blatant.Nuker;
import com.mypvpclient.module.blatant.CoordTP;
import com.mypvpclient.module.blatant.CrystalSpam;
import com.mypvpclient.module.blatant.EntityControl;
import com.mypvpclient.module.blatant.ElytraFly;
import com.mypvpclient.module.blatant.Flight;
import com.mypvpclient.module.blatant.Jesus;
import com.mypvpclient.module.blatant.KillAura;
import com.mypvpclient.module.blatant.MaceAura;
import com.mypvpclient.module.blatant.MaceSpoof;
import com.mypvpclient.module.blatant.MultiTask;
import com.mypvpclient.module.blatant.NoClip;
import com.mypvpclient.module.blatant.NoCooldown;
import com.mypvpclient.module.blatant.ProjectileControl;
import com.mypvpclient.module.blatant.Reach;
import com.mypvpclient.module.blatant.Scaffold;
import com.mypvpclient.module.blatant.SpearBoost;
import com.mypvpclient.module.blatant.SpearReach;
import com.mypvpclient.module.blatant.Speed;
import com.mypvpclient.module.blatant.SuperStrafe;
import com.mypvpclient.module.blatant.TargetStrafe;
import com.mypvpclient.module.blatant.Timer;
import com.mypvpclient.module.blatant.TridentBoost;
import com.mypvpclient.module.combat.AimAssist;
import com.mypvpclient.module.combat.AntiBot;
import com.mypvpclient.module.combat.BowAim;
import com.mypvpclient.module.combat.ComboCounter;
import com.mypvpclient.module.combat.Criticals;
import com.mypvpclient.module.combat.CrystalAura;
import com.mypvpclient.module.combat.JumpReset;
import com.mypvpclient.module.combat.MaceSwap;
import com.mypvpclient.module.combat.ShieldBreaker;
import com.mypvpclient.module.combat.SpearCharge;
import com.mypvpclient.module.combat.SpearJab;
import com.mypvpclient.module.combat.SpearSwap;
import com.mypvpclient.module.combat.TriggerBot;
import com.mypvpclient.module.combat.Velocity;
import com.mypvpclient.module.combat.WTap;
import com.mypvpclient.module.movement.Anchor;
import com.mypvpclient.module.movement.AntiAFK;
import com.mypvpclient.module.movement.AutoSprint;
import com.mypvpclient.module.movement.AutoWalk;
import com.mypvpclient.module.movement.FastClimb;
import com.mypvpclient.module.movement.InvMove;
import com.mypvpclient.module.movement.KeepSprint;
import com.mypvpclient.module.movement.NoSlow;
import com.mypvpclient.module.movement.Parkour;
import com.mypvpclient.module.movement.STap;
import com.mypvpclient.module.movement.SafeWalk;
import com.mypvpclient.module.movement.Step;
import com.mypvpclient.module.movement.Strafe;
import com.mypvpclient.module.render.AutoBaseFinder;
import com.mypvpclient.module.render.ArmorHUD;
import com.mypvpclient.module.render.BlockOverlay;
import com.mypvpclient.module.render.ESP;
import com.mypvpclient.module.render.Freecam;
import com.mypvpclient.module.render.HUD;
import com.mypvpclient.module.render.Keystrokes;
import com.mypvpclient.module.render.StorageESP;
import com.mypvpclient.module.render.NameTags;
import com.mypvpclient.module.render.NoHurtCam;
import com.mypvpclient.module.render.TargetHUD;
import com.mypvpclient.module.render.Tracers;
import com.mypvpclient.module.render.Trajectories;
import com.mypvpclient.module.render.Zoom;
import com.mypvpclient.module.trolls.AtSpam;
import com.mypvpclient.module.trolls.ChatSpam;
import com.mypvpclient.module.trolls.Invert;
import com.mypvpclient.module.trolls.Radio;
import com.mypvpclient.module.trolls.Tint;
import com.mypvpclient.module.trolls.Vignette;
import com.mypvpclient.module.utility.AutoArmor;
import com.mypvpclient.module.utility.AutoEat;
import com.mypvpclient.module.utility.AutoFirework;
import com.mypvpclient.module.utility.AutoRespawn;
import com.mypvpclient.module.utility.AutoTool;
import com.mypvpclient.module.utility.AutoTotem;
import com.mypvpclient.module.utility.ChestStealer;
import com.mypvpclient.module.utility.ElytraSwap;
import com.mypvpclient.module.utility.FastEat;
import com.mypvpclient.module.utility.FastPlace;
import com.mypvpclient.module.utility.Fullbright;
import com.mypvpclient.module.utility.MiddleClickFriend;
import com.mypvpclient.module.utility.MiddleClickPearl;
import com.mypvpclient.module.utility.NoFall;
import com.mypvpclient.module.utility.Panic;
import com.mypvpclient.module.utility.StaffDetector;
import com.mypvpclient.module.utility.VillagerRoller;
import com.mypvpclient.ui.AltManagerScreen;
import com.mypvpclient.ui.ClickGuiScreen;
import com.mypvpclient.util.AntiCheatDetector;
import com.mypvpclient.util.ClientKeys;
import com.mypvpclient.util.RotationManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class MyPvPClient implements ClientModInitializer {
	private final boolean[] wasDown = new boolean[GLFW.GLFW_KEY_LAST + 1];

	@Override
	public void onInitializeClient() {
		ModuleManager.register(new Velocity());
		ModuleManager.register(new TriggerBot());
		ModuleManager.register(new MaceSwap());
		ModuleManager.register(new SpearSwap());
		ModuleManager.register(new SpearJab());
		ModuleManager.register(new SpearCharge());
		ModuleManager.register(new CrystalAura());
		ModuleManager.register(new AutoSprint());
		ModuleManager.register(new KeepSprint());
		ModuleManager.register(new Anchor());
		ModuleManager.register(new Strafe());
		ModuleManager.register(new SafeWalk());
		ModuleManager.register(new Parkour());
		ModuleManager.register(new FastClimb());
		ModuleManager.register(new HUD());
		ModuleManager.register(new AutoTotem());
		ModuleManager.register(new Fullbright());
		ModuleManager.register(new FastPlace());
		ModuleManager.register(new MiddleClickPearl());
		ModuleManager.register(new Criticals());
		ModuleManager.register(new ESP());
		ModuleManager.register(new NoHurtCam());
		ModuleManager.register(new AutoArmor());
		ModuleManager.register(new ChestStealer());
		ModuleManager.register(new JumpReset());
		ModuleManager.register(new AimAssist());
		ModuleManager.register(new AutoTool());
		ModuleManager.register(new Tracers());
		ModuleManager.register(new NameTags());
		ModuleManager.register(new NoSlow());
		ModuleManager.register(new FastEat());
		ModuleManager.register(new StorageESP());
		ModuleManager.register(new AutoBaseFinder());
		ModuleManager.register(new Freecam());
		ModuleManager.register(new ShieldBreaker());
		ModuleManager.register(new BowAim());
		ModuleManager.register(new WTap());
		ModuleManager.register(new AntiBot());
		ModuleManager.register(new ComboCounter());
		ModuleManager.register(new STap());
		ModuleManager.register(new AutoWalk());
		ModuleManager.register(new Step());
		ModuleManager.register(new InvMove());
		ModuleManager.register(new AntiAFK());
		ModuleManager.register(new TargetHUD());
		ModuleManager.register(new Keystrokes());
		ModuleManager.register(new ArmorHUD());
		ModuleManager.register(new Trajectories());
		ModuleManager.register(new BlockOverlay());
		ModuleManager.register(new Zoom());
		ModuleManager.register(new AutoRespawn());
		ModuleManager.register(new AutoEat());
		ModuleManager.register(new MiddleClickFriend());
		ModuleManager.register(new NoFall());
		ModuleManager.register(new Panic());
		ModuleManager.register(new StaffDetector());
		ModuleManager.register(new VillagerRoller());
		ModuleManager.register(new ElytraSwap());
		ModuleManager.register(new AutoFirework());
		ModuleManager.register(new KillAura());
		ModuleManager.register(new Speed());
		ModuleManager.register(new Flight());
		ModuleManager.register(new Timer());
		ModuleManager.register(new Reach());
		ModuleManager.register(new SpearBoost());
		ModuleManager.register(new SpearReach());
		ModuleManager.register(new Jesus());
		ModuleManager.register(new TargetStrafe());
		ModuleManager.register(new AntiAim());
		ModuleManager.register(new SuperStrafe());
		ModuleManager.register(new NoClip());
		ModuleManager.register(new EntityControl());
		ModuleManager.register(new Scaffold());
		ModuleManager.register(new CoordTP());
		ModuleManager.register(new TridentBoost());
		ModuleManager.register(new MaceSpoof());
		ModuleManager.register(new MaceAura());
		ModuleManager.register(new NoCooldown());
		ModuleManager.register(new ElytraFly());
		ModuleManager.register(new CrystalSpam());
		ModuleManager.register(new MultiTask());
		ModuleManager.register(new ProjectileControl());
		ModuleManager.register(new AirWalk());
		ModuleManager.register(new FastUse());
		ModuleManager.register(new Nuker());
		ModuleManager.register(new BowSpam());
		ModuleManager.register(new ChatSpam());
		ModuleManager.register(new AtSpam());
		ModuleManager.register(new Invert());
		ModuleManager.register(new Radio());
		ModuleManager.register(new Tint());
		ModuleManager.register(new Vignette());

		ConfigManager.load();
		AltManager.load();
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof TitleScreen) {
				Screens.getWidgets(screen).add(Button.builder(Component.literal("Alt Manager"), button ->
						client.gui.setScreen(new AltManagerScreen(screen)))
						.bounds(6, 6, 90, 20)
						.build());
			}
			if (screen instanceof ChatScreen chat) {
				CoordTP.hookChatScreen(chat);
			}
		});
		ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
			CoordTP coordTP = ModuleManager.getModule(CoordTP.class);
			if (coordTP != null && !coordTP.handleChatCommand(message)) {
				return false;
			}
			return VillagerRoller.handleChatCommand(message);
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ConfigManager.save());
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> AntiCheatDetector.onJoin());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> AntiCheatDetector.onDisconnect());
		// 26.2 Fabric renamed the world hook to ClientLevelEvents. Velocity transfers and dimension changes both fire it.
		ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> {
			AntiCheatDetector.reset();
			RotationManager.clearRotation();
			KillAura aura = ModuleManager.getModule(KillAura.class);
			if (aura != null) {
				aura.clearTarget();
			}
			TargetStrafe strafe = ModuleManager.getModule(TargetStrafe.class);
			if (strafe != null) {
				strafe.clearTarget();
			}
		});

		ClientTickEvents.START_CLIENT_TICK.register(client -> ModuleManager.onPreTick());
		ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
	}

	private void onEndTick(Minecraft client) {
		AntiCheatDetector.tick();
		if (client.player == null || client.getWindow() == null) {
			return;
		}

		boolean screenOpen = client.gui.screen() != null;

		if (!screenOpen && consumePress(GLFW.GLFW_KEY_RIGHT_SHIFT)) {
			client.gui.setScreen(new ClickGuiScreen());
			screenOpen = true;
		}

		if (!screenOpen) {
			for (int i = 0; i < ModuleManager.MODULES.size(); i++) {
				Module module = ModuleManager.MODULES.get(i);
				int key = module.getKeybind();
				if (key == GLFW.GLFW_KEY_UNKNOWN || key == GLFW.GLFW_KEY_RIGHT_SHIFT) {
					continue;
				}
				if (consumePress(key)) {
					module.toggle();
					String state = module.isEnabled() ? "enabled" : "disabled";
					client.player.sendOverlayMessage(Component.literal("[ZeroShift] " + module.getName() + " " + state));
				}
			}
		} else {
			markHeld(GLFW.GLFW_KEY_RIGHT_SHIFT);
			for (int i = 0; i < ModuleManager.MODULES.size(); i++) {
				markHeld(ModuleManager.MODULES.get(i).getKeybind());
			}
		}

		ModuleManager.onTick();
	}

	private boolean consumePress(int key) {
		if (key < 0 || key >= wasDown.length) {
			return false;
		}
		boolean down = ClientKeys.isKeyDown(key);
		boolean edge = down && !wasDown[key];
		wasDown[key] = down;
		return edge;
	}

	private void markHeld(int key) {
		if (key < 0 || key >= wasDown.length) {
			return;
		}
		wasDown[key] = ClientKeys.isKeyDown(key);
	}
}
