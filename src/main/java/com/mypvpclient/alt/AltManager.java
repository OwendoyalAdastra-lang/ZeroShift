package com.mypvpclient.alt;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mypvpclient.mixin.MinecraftSessionAccessor;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.core.UUIDUtil;

/**
 * Saved accounts and the official Minecraft Java device-code sign-in.
 * The public title id is a Live identity, so the device-code call goes to
 * login.live.com (the same flow as launcher/microsoft_login.py). The consumers
 * v2 endpoint rejects that client id. Tokens are never written to the log.
 */
public final class AltManager {
	public static final String MINECRAFT_CLIENT_ID = "00000000402b5328";
	private static final String LIVE_SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";
	private static final String DEVICE_URL = "https://login.live.com/oauth20_connect.srf";
	private static final String TOKEN_URL = "https://login.live.com/oauth20_token.srf";
	private static final String XBOX_USER_URL = "https://user.auth.xboxlive.com/user/authenticate";
	private static final String XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize";
	private static final String MINECRAFT_LOGIN_URL = "https://api.minecraftservices.com/authentication/login_with_xbox";
	private static final String MINECRAFT_PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile";
	private static final String VERIFICATION_URL = "https://www.microsoft.com/link";

	private static final Map<Long, String> XBOX_ERRORS = Map.of(
			2148916227L, "Xbox has banned this account.",
			2148916229L, "A parent has blocked online play for this account.",
			2148916233L, "This Microsoft account has no Xbox profile yet. Sign in at minecraft.net once, then try again.",
			2148916234L, "Accept the Xbox terms at xbox.com, then sign in again.",
			2148916235L, "Xbox is not available in this account's region.",
			2148916236L, "This account needs age verification at login.live.com.",
			2148916237L, "This account needs age verification at login.live.com.",
			2148916238L, "This is a child account. An adult has to add it to a Microsoft family before online play works."
	);

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final HttpClient HTTP = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(30))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.version(HttpClient.Version.HTTP_1_1)
			.build();

	private static final List<AltAccount> accounts = new ArrayList<>();
	private static final AtomicInteger loginGeneration = new AtomicInteger();
	private static volatile String userCode = "";
	private static volatile int codeGeneration;
	private static volatile String statusLine = "";
	private static boolean loaded;

	private AltManager() {
	}

	public static List<AltAccount> accounts() {
		return accounts;
	}

	public static String userCode() {
		return userCode == null ? "" : userCode;
	}

	public static String statusLine() {
		return statusLine == null ? "" : statusLine;
	}

	public static boolean loginInProgress() {
		return loginGeneration.get() != 0;
	}

	public static Path path() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("zeroshift_alts.json");
	}

	public static void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		Path path = path();
		if (!Files.isRegularFile(path)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			JsonElement parsed = GSON.fromJson(reader, JsonElement.class);
			if (parsed == null || !parsed.isJsonObject()) {
				return;
			}
			JsonObject root = parsed.getAsJsonObject();
			if (!root.has("accounts") || !root.get("accounts").isJsonArray()) {
				return;
			}
			List<AltAccount> loadedAccounts = new ArrayList<>();
			for (JsonElement element : root.getAsJsonArray("accounts")) {
				if (element == null || !element.isJsonObject()) {
					continue;
				}
				AltAccount account = GSON.fromJson(element, AltAccount.class);
				if (account == null || account.username == null || account.username.isBlank()) {
					continue;
				}
				if (account.uuid == null) {
					account.uuid = "";
				}
				if (account.accessToken == null) {
					account.accessToken = "";
				}
				loadedAccounts.add(account);
			}
			accounts.clear();
			accounts.addAll(loadedAccounts);
		} catch (RuntimeException | IOException ignored) {
			// A bad file is left on disk. The in-memory list stays empty.
		}
	}

	public static void save() {
		if (!loaded) {
			load();
		}
		Path path = path();
		JsonObject root = new JsonObject();
		JsonArray array = new JsonArray();
		for (int i = 0; i < accounts.size(); i++) {
			array.add(GSON.toJsonTree(accounts.get(i)));
		}
		root.add("accounts", array);
		Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
				GSON.toJson(root, writer);
			}
			try {
				Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (IOException atomicFailed) {
				Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
			}
			try {
				Set<PosixFilePermission> ownerOnly = EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
				Files.setPosixFilePermissions(path, ownerOnly);
			} catch (UnsupportedOperationException ignored) {
				// Windows has no POSIX mode bits.
			}
		} catch (IOException ignored) {
			try {
				Files.deleteIfExists(temporary);
			} catch (IOException ignoredDelete) {
				// The next save replaces the temp file.
			}
		}
	}

	public static void loginOffline(String username) {
		Minecraft minecraft = Minecraft.getInstance();
		if (Thread.currentThread() != minecraft.getRunningThread()) {
			String name = username;
			minecraft.execute(() -> loginOffline(name));
			return;
		}
		if (!loaded) {
			load();
		}
		String name = username == null ? "" : username.trim();
		if (!validName(name)) {
			return;
		}
		UUID uuid = UUIDUtil.createOfflinePlayerUUID(name);
		setSession(offlineUser(name, uuid));
		upsert(new AltAccount(name, uuid.toString(), "", false));
		save();
	}

	/**
	 * Called on the client thread at the start of {@code ConnectScreen.startConnecting},
	 * before the connect worker builds {@code ServerboundHelloPacket} from {@code Minecraft.getUser()}.
	 * Offline sessions are rewritten to the RFC 4122 v3 name UUID and a blank token.
	 * A Microsoft session is left unchanged.
	 */
	public static void prepareForConnect() {
		Minecraft minecraft = Minecraft.getInstance();
		if (Thread.currentThread() != minecraft.getRunningThread()) {
			minecraft.execute(AltManager::prepareForConnect);
			return;
		}
		User user = minecraft.getUser();
		if (user == null || !offlineSession(user)) {
			return;
		}
		String name = user.getName() == null ? "" : user.getName().trim();
		if (!validName(name)) {
			return;
		}
		UUID uuid = UUIDUtil.createOfflinePlayerUUID(name);
		String token = user.getAccessToken();
		boolean blankToken = token == null || token.isEmpty();
		if (uuid.equals(user.getProfileId()) && blankToken) {
			return;
		}
		setSession(offlineUser(name, uuid));
	}

	private static User offlineUser(String name, UUID uuid) {
		return new User(name, uuid, "", Optional.empty(), Optional.empty());
	}

	/** Applies a saved account. A Microsoft entry keeps its stored access token. */
	public static void login(AltAccount account) {
		Minecraft minecraft = Minecraft.getInstance();
		if (Thread.currentThread() != minecraft.getRunningThread()) {
			minecraft.execute(() -> login(account));
			return;
		}
		if (account == null || !validName(account.username)) {
			return;
		}
		if (!account.microsoft) {
			loginOffline(account.username);
			return;
		}
		if (account.accessToken == null || account.accessToken.isBlank()) {
			return;
		}
		UUID uuid = parseUuid(account.uuid);
		if (uuid == null) {
			return;
		}
		String token = account.accessToken == null ? "" : account.accessToken;
		setSession(new User(account.username, uuid, token, Optional.of(MINECRAFT_CLIENT_ID), Optional.empty()));
	}

	public static void startMicrosoftDeviceLogin(Consumer<String> statusCallback, Runnable onSuccess) {
		Consumer<String> status = statusCallback == null ? message -> {
		} : statusCallback;
		Runnable success = onSuccess == null ? () -> {
		} : onSuccess;
		int generation = loginGeneration.incrementAndGet();
		Thread thread = new Thread(() -> runMicrosoftLogin(generation, status, success), "ZeroShift-Alt-Login");
		thread.setDaemon(true);
		thread.start();
	}

	private static void runMicrosoftLogin(int generation, Consumer<String> status, Runnable onSuccess) {
		boolean handedOff = false;
		try {
			report(status, "Starting Microsoft sign-in...");
			JsonObject device = postForm(DEVICE_URL, Map.of(
					"client_id", MINECRAFT_CLIENT_ID,
					"scope", LIVE_SCOPE,
					"response_type", "device_code"));
			String code = text(device, "user_code");
			String deviceCode = text(device, "device_code");
			if (code.isEmpty() || deviceCode.isEmpty()) {
				report(status, "Microsoft did not start a sign-in. Try again in a moment.");
				return;
			}
			if (!owns(generation)) {
				return;
			}
			codeGeneration = generation;
			userCode = code;
			report(status, "Open " + VERIFICATION_URL + " and enter code " + code);
			String msaToken = pollMsaToken(generation, deviceCode, jsonInt(device, "expires_in", 900), jsonInt(device, "interval", 5));
			if (msaToken == null || !owns(generation)) {
				return;
			}
			report(status, "Checking Xbox Live...");
			JsonObject xbox = xboxUserToken(msaToken);
			String userToken = text(xbox, "Token");
			String userHash = userHash(xbox);
			if (userToken.isEmpty() || userHash.isEmpty()) {
				report(status, xboxMessage(xbox, "Xbox Live did not accept the Microsoft login."));
				return;
			}
			JsonObject xsts = xstsToken(userToken);
			String xstsToken = text(xsts, "Token");
			if (xstsToken.isEmpty()) {
				report(status, xboxMessage(xsts, "Xbox Live did not issue a Minecraft token."));
				return;
			}
			report(status, "Checking Minecraft...");
			String identity = "XBL3.0 x=" + userHash + ";" + xstsToken;
			JsonObject login = postJson(MINECRAFT_LOGIN_URL, identityBody(identity), null);
			String accessToken = text(login, "access_token");
			if (accessToken.isEmpty()) {
				report(status, "Minecraft did not accept this Microsoft account.");
				return;
			}
			JsonObject profile = getJson(MINECRAFT_PROFILE_URL, accessToken);
			String name = text(profile, "name");
			String id = text(profile, "id");
			if ("NOT_FOUND".equals(text(profile, "error")) || name.isEmpty() || id.isEmpty()) {
				report(status, "This Microsoft account does not own Minecraft Java.");
				return;
			}
			UUID uuid = parseUuid(id);
			if (uuid == null || !owns(generation)) {
				report(status, "Minecraft returned an unusable profile. Try again.");
				return;
			}
			String token = accessToken;
			Minecraft.getInstance().execute(() -> finishMicrosoft(generation, name, uuid, token, status, onSuccess));
			handedOff = true;
		} catch (LoginException exception) {
			if (owns(generation)) {
				report(status, exception.getMessage());
			}
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			if (owns(generation)) {
				report(status, "Sign-in cancelled.");
			}
		} catch (IOException | RuntimeException exception) {
			if (owns(generation)) {
				report(status, "Microsoft sign-in failed. Try again in a moment.");
			}
		} finally {
			if (!handedOff) {
				loginGeneration.compareAndSet(generation, 0);
			}
		}
	}

	private static void finishMicrosoft(int generation, String name, UUID uuid, String token, Consumer<String> status, Runnable onSuccess) {
		try {
			if (!owns(generation)) {
				return;
			}
			if (!loaded) {
				load();
			}
			setSession(new User(name, uuid, token, Optional.of(MINECRAFT_CLIENT_ID), Optional.empty()));
			upsert(new AltAccount(name, uuid.toString(), token, true));
			save();
			report(status, "Signed in as " + name + ".");
			onSuccess.run();
		} finally {
			clearCode(generation);
			loginGeneration.compareAndSet(generation, 0);
		}
	}

	private static String pollMsaToken(int generation, String deviceCode, int expiresIn, int intervalSeconds)
			throws IOException, InterruptedException, LoginException {
		long deadline = System.nanoTime() + Duration.ofSeconds(Math.max(expiresIn, 30L) - 2L).toNanos();
		int interval = Math.max(intervalSeconds, 1);
		while (System.nanoTime() < deadline) {
			if (!sleepSeconds(interval, generation)) {
				return null;
			}
			JsonObject token = postForm(TOKEN_URL, Map.of(
					"client_id", MINECRAFT_CLIENT_ID,
					"device_code", deviceCode,
					"grant_type", "urn:ietf:params:oauth:grant-type:device_code"));
			String access = text(token, "access_token");
			if (!access.isEmpty()) {
				return access;
			}
			String error = text(token, "error");
			if (error.isEmpty() || "authorization_pending".equals(error)) {
				continue;
			}
			if ("slow_down".equals(error)) {
				interval += 5;
				continue;
			}
			if ("expired_token".equals(error)) {
				throw new LoginException("That sign-in code expired. Press Login with Microsoft and try again.");
			}
			if ("access_denied".equals(error) || "authorization_declined".equals(error)) {
				throw new LoginException("Microsoft sign-in was declined.");
			}
			throw new LoginException("Microsoft sign-in failed. Press Login with Microsoft and try again.");
		}
		throw new LoginException("Sign-in timed out. Press Login with Microsoft and try again.");
	}

	private static JsonObject xboxUserToken(String msaToken) throws IOException, InterruptedException, LoginException {
		JsonObject last = new JsonObject();
		for (String prefix : new String[] {"t=", "d="}) {
			JsonObject properties = new JsonObject();
			properties.addProperty("AuthMethod", "RPS");
			properties.addProperty("SiteName", "user.auth.xboxlive.com");
			properties.addProperty("RpsTicket", prefix + msaToken);
			JsonObject body = new JsonObject();
			body.add("Properties", properties);
			body.addProperty("RelyingParty", "http://auth.xboxlive.com");
			body.addProperty("TokenType", "JWT");
			JsonObject data = postJson(XBOX_USER_URL, body, null);
			if (!text(data, "Token").isEmpty()) {
				return data;
			}
			last = data;
		}
		throw new LoginException(xboxMessage(last, "Xbox Live did not accept the Microsoft login."));
	}

	private static JsonObject xstsToken(String userToken) throws IOException, InterruptedException {
		JsonObject properties = new JsonObject();
		properties.addProperty("SandboxId", "RETAIL");
		JsonArray tokens = new JsonArray();
		tokens.add(userToken);
		properties.add("UserTokens", tokens);
		JsonObject body = new JsonObject();
		body.add("Properties", properties);
		body.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
		body.addProperty("TokenType", "JWT");
		return postJson(XSTS_URL, body, null);
	}

	private static JsonObject identityBody(String identity) {
		JsonObject body = new JsonObject();
		body.addProperty("identityToken", identity);
		return body;
	}

	private static String userHash(JsonObject xbox) {
		try {
			JsonArray xui = xbox.getAsJsonObject("DisplayClaims").getAsJsonArray("xui");
			if (xui == null || xui.isEmpty()) {
				return "";
			}
			return text(xui.get(0).getAsJsonObject(), "uhs");
		} catch (RuntimeException exception) {
			return "";
		}
	}

	private static String xboxMessage(JsonObject data, String fallback) {
		if (data != null && data.has("XErr") && data.get("XErr").isJsonPrimitive()) {
			try {
				return XBOX_ERRORS.getOrDefault(data.get("XErr").getAsLong(), "Xbox rejected the sign-in.");
			} catch (RuntimeException ignored) {
				return "Xbox rejected the sign-in.";
			}
		}
		return fallback;
	}

	private static void setSession(User user) {
		Minecraft minecraft = Minecraft.getInstance();
		((MinecraftSessionAccessor) minecraft).setUser(user);
		minecraft.updateTitle();
	}

	private static void upsert(AltAccount next) {
		for (int i = 0; i < accounts.size(); i++) {
			AltAccount existing = accounts.get(i);
			if (next.microsoft && existing.microsoft && sameUuid(existing.uuid, next.uuid)) {
				accounts.set(i, next);
				return;
			}
			if (existing.microsoft == next.microsoft && existing.username.equalsIgnoreCase(next.username)) {
				accounts.set(i, next);
				return;
			}
		}
		accounts.add(next);
	}

	private static boolean sameUuid(String left, String right) {
		UUID a = parseUuid(left);
		UUID b = parseUuid(right);
		return a != null && a.equals(b);
	}

	public static boolean validName(String name) {
		if (name == null || name.length() < 1 || name.length() > 16) {
			return false;
		}
		for (int i = 0; i < name.length(); i++) {
			char character = name.charAt(i);
			if (character <= ' ' || character == 127) {
				return false;
			}
		}
		return true;
	}

	private static UUID parseUuid(String raw) {
		if (raw == null) {
			return null;
		}
		String hex = raw.trim().replace("-", "");
		if (hex.length() != 32) {
			return null;
		}
		try {
			return UUID.fromString(hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-"
					+ hex.substring(12, 16) + "-" + hex.substring(16, 20) + "-" + hex.substring(20));
		} catch (IllegalArgumentException exception) {
			return null;
		}
	}

	private static boolean owns(int generation) {
		return loginGeneration.get() == generation;
	}

	private static void clearCode(int generation) {
		if (codeGeneration == generation) {
			userCode = "";
		}
	}

	private static boolean sleepSeconds(int seconds, int generation) throws InterruptedException {
		long end = System.nanoTime() + Duration.ofSeconds(seconds).toNanos();
		while (System.nanoTime() < end) {
			if (!owns(generation)) {
				return false;
			}
			long remaining = Duration.ofNanos(end - System.nanoTime()).toMillis();
			if (remaining <= 0L) {
				break;
			}
			Thread.sleep(Math.min(remaining, 250L));
		}
		return owns(generation);
	}

	private static void report(Consumer<String> status, String message) {
		statusLine = message;
		Minecraft.getInstance().execute(() -> status.accept(message));
	}

	private static JsonObject postForm(String url, Map<String, String> form) throws IOException, InterruptedException {
		StringBuilder body = new StringBuilder();
		for (Map.Entry<String, String> entry : form.entrySet()) {
			if (body.length() > 0) {
				body.append('&');
			}
			body.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
		}
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofSeconds(30))
				.header("Content-Type", "application/x-www-form-urlencoded")
				.header("Accept", "application/json")
				.header("User-Agent", "mypvpclient")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString()))
				.build();
		return send(request);
	}

	private static JsonObject postJson(String url, JsonObject body, String bearer) throws IOException, InterruptedException {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofSeconds(30))
				.header("Content-Type", "application/json")
				.header("Accept", "application/json")
				.header("User-Agent", "mypvpclient")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString()));
		if (bearer != null && !bearer.isEmpty()) {
			builder.header("Authorization", "Bearer " + bearer);
		}
		return send(builder.build());
	}

	private static JsonObject getJson(String url, String bearer) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofSeconds(30))
				.header("Accept", "application/json")
				.header("User-Agent", "mypvpclient")
				.header("Authorization", "Bearer " + bearer)
				.GET()
				.build();
		return send(request);
	}

	private static JsonObject send(HttpRequest request) throws IOException, InterruptedException {
		HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		String body = response.body();
		if (body == null || body.isBlank()) {
			return new JsonObject();
		}
		try {
			JsonElement parsed = JsonParser.parseString(body);
			if (parsed != null && parsed.isJsonObject()) {
				return parsed.getAsJsonObject();
			}
		} catch (RuntimeException ignored) {
			return new JsonObject();
		}
		return new JsonObject();
	}

	private static String encode(String value) {
		return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
	}

	private static String text(JsonObject object, String key) {
		if (object == null || !object.has(key) || object.get(key).isJsonNull() || !object.get(key).isJsonPrimitive()) {
			return "";
		}
		return object.get(key).getAsString();
	}

	private static long jsonLong(JsonObject object, String key, long fallback) { try { return object != null && object.has(key) ? object.get(key).getAsLong() : fallback; } catch (Exception e) { return fallback; } }
	private static int jsonInt(JsonObject object, String key, int fallback) {
		if (object == null || !object.has(key) || !object.get(key).isJsonPrimitive()) {
			return fallback;
		}
		try {
			return object.get(key).getAsInt();
		} catch (RuntimeException exception) {
			return fallback;
		}
	}

	public static boolean offlineSession(User user) {
		if (user == null) {
			return true;
		}
		String token = user.getAccessToken();
		return token == null || token.isBlank() || "0".equals(token);
	}

	public static String sessionLabel(User user) {
		return offlineSession(user) ? "Offline" : "Microsoft";
	}

	private static final class LoginException extends Exception {
		private LoginException(String message) {
			super(message);
		}
	}
}
