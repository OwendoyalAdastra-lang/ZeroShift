package com.mypvpclient.util;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class FriendManager {
	private static final Set<String> FRIENDS = new HashSet<>();

	private FriendManager() {
	}

	public static void addFriend(String name) {
		String key = key(name);
		if (!key.isEmpty()) {
			FRIENDS.add(key);
		}
	}

	public static void removeFriend(String name) {
		FRIENDS.remove(key(name));
	}

	/** @return true when the player is now a friend */
	public static boolean toggleFriend(String name) {
		String key = key(name);
		if (key.isEmpty()) {
			return false;
		}
		if (!FRIENDS.add(key)) {
			FRIENDS.remove(key);
			return false;
		}
		return true;
	}

	public static boolean isFriend(String name) {
		if (FRIENDS.isEmpty()) {
			return false;
		}
		String key = key(name);
		return !key.isEmpty() && FRIENDS.contains(key);
	}

	private static String key(String name) {
		if (name == null) {
			return "";
		}
		return name.trim().toLowerCase(Locale.ROOT);
	}
}
