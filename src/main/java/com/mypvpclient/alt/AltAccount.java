package com.mypvpclient.alt;

/**
 * One saved Alt Manager entry. {@code microsoft} is true for a Microsoft
 * device-code account and false for an offline username.
 */
public final class AltAccount {
	public String username = "";
	public String uuid = "";
	public String accessToken = "";
	public boolean microsoft;

	public AltAccount() {
	}

	public AltAccount(String username, String uuid, String accessToken, boolean microsoft) {
		this.username = username == null ? "" : username;
		this.uuid = uuid == null ? "" : uuid;
		this.accessToken = accessToken == null ? "" : accessToken;
		this.microsoft = microsoft;
	}
}
