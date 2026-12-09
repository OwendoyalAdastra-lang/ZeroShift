"""Microsoft device-code login for Minecraft Java.

Uses the public Minecraft Java title id. The user approves the code on
microsoft.com/link. This module never asks for a password and never logs tokens.
"""

from __future__ import annotations

import base64
import json
import threading
import time

import requests

MINECRAFT_CLIENT_ID = "00000000402b5328"
LIVE_SCOPE = "service::user.auth.xboxlive.com::MBI_SSL"
DEVICE_URL = "https://login.live.com/oauth20_connect.srf"
TOKEN_URL = "https://login.live.com/oauth20_token.srf"
XBOX_USER_URL = "https://user.auth.xboxlive.com/user/authenticate"
XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize"
MINECRAFT_LOGIN_URL = "https://api.minecraftservices.com/authentication/login_with_xbox"
MINECRAFT_PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile"

XBOX_ERRORS = {
    2148916227: "Xbox has banned this account.",
    2148916229: "A parent has blocked online play for this account. Change that at account.microsoft.com/family.",
    2148916233: "This Microsoft account has no Xbox profile yet. Sign in at minecraft.net once, then try again.",
    2148916234: "Accept the Xbox terms at xbox.com, then sign in again.",
    2148916235: "Xbox is not available in this account's region.",
    2148916236: "This account needs age verification at login.live.com.",
    2148916237: "This account needs age verification at login.live.com.",
    2148916238: "This is a child account. An adult has to add it to a Microsoft family before online play works.",
}


class LoginError(Exception):
    """A sign-in step failed. The message is safe to show in the launcher."""


def _json(response: requests.Response) -> dict:
    try:
        data = response.json()
    except ValueError:
        return {}
    return data if isinstance(data, dict) else {}


def _xbox_message(data: dict) -> str | None:
    raw = data.get("XErr")
    if raw is None:
        return None
    try:
        code = int(raw)
    except (TypeError, ValueError):
        return "Xbox rejected the sign-in."
    return XBOX_ERRORS.get(code, "Xbox rejected the sign-in.")


def jwt_payload(token: str) -> dict:
    parts = token.split(".")
    if len(parts) < 2:
        return {}
    padded = parts[1] + "=" * (-len(parts[1]) % 4)
    try:
        data = json.loads(base64.urlsafe_b64decode(padded))
    except (ValueError, json.JSONDecodeError):
        return {}
    return data if isinstance(data, dict) else {}


def xuid_from_token(token: str) -> str:
    payload = jwt_payload(token)
    value = payload.get("xuid") or payload.get("xid") or ""
    return str(value) if value else "0"


def request_device_code() -> dict:
    session = requests.Session()
    response = session.post(
        DEVICE_URL,
        data={
            "client_id": MINECRAFT_CLIENT_ID,
            "scope": LIVE_SCOPE,
            "response_type": "device_code",
        },
        timeout=30,
    )
    data = _json(response)
    if response.status_code != 200 or not data.get("user_code") or not data.get("device_code"):
        raise LoginError("Microsoft did not start a sign-in. Try again in a moment.")
    data["_session"] = session
    return data


def poll_msa_token(device: dict, cancel: threading.Event) -> dict:
    session = device.get("_session") or requests.Session()
    deadline = time.time() + max(int(device.get("expires_in") or 900), 30) - 2
    interval = max(int(device.get("interval") or 5), 1)
    while time.time() < deadline:
        if cancel.wait(interval):
            raise LoginError("Sign-in cancelled.")
        response = session.post(
            TOKEN_URL,
            data={
                "client_id": MINECRAFT_CLIENT_ID,
                "device_code": device["device_code"],
                "grant_type": "urn:ietf:params:oauth:grant-type:device_code",
            },
            timeout=30,
        )
        data = _json(response)
        if data.get("access_token"):
            return data
        error = str(data.get("error") or "")
        if error in ("", "authorization_pending"):
            continue
        if error == "slow_down":
            interval += 5
            continue
        if error == "expired_token":
            raise LoginError("That sign-in code expired. Press Sign in and try again.")
        if error in ("access_denied", "authorization_declined"):
            raise LoginError("Microsoft sign-in was declined.")
        raise LoginError("Microsoft sign-in failed. Press Sign in and try again.")
    raise LoginError("Sign-in timed out. Press Sign in and try again.")


def _xbox_user_token(msa_token: str) -> dict:
    last = {}
    for prefix in ("t=", "d="):
        response = requests.post(
            XBOX_USER_URL,
            json={
                "Properties": {
                    "AuthMethod": "RPS",
                    "SiteName": "user.auth.xboxlive.com",
                    "RpsTicket": prefix + msa_token,
                },
                "RelyingParty": "http://auth.xboxlive.com",
                "TokenType": "JWT",
            },
            headers={"Accept": "application/json"},
            timeout=30,
        )
        data = _json(response)
        if response.status_code == 200 and data.get("Token"):
            return data
        last = data
    message = _xbox_message(last) or "Xbox Live did not accept the Microsoft login."
    raise LoginError(message)


def _xsts_token(user_token: str) -> dict:
    response = requests.post(
        XSTS_URL,
        json={
            "Properties": {"SandboxId": "RETAIL", "UserTokens": [user_token]},
            "RelyingParty": "rp://api.minecraftservices.com/",
            "TokenType": "JWT",
        },
        headers={"Accept": "application/json"},
        timeout=30,
    )
    data = _json(response)
    if response.status_code != 200 or not data.get("Token"):
        raise LoginError(_xbox_message(data) or "Xbox Live did not issue a Minecraft token.")
    return data


def minecraft_from_msa(msa_token: str, refresh_token: str) -> dict:
    user = _xbox_user_token(msa_token)
    user_hash = user["DisplayClaims"]["xui"][0]["uhs"]
    xsts = _xsts_token(user["Token"])
    claims = xsts.get("DisplayClaims", {}).get("xui") or [{}]
    xuid = str((claims[0] or {}).get("xid") or "")
    response = requests.post(
        MINECRAFT_LOGIN_URL,
        json={"identityToken": f"XBL3.0 x={user_hash};{xsts['Token']}"},
        headers={"Accept": "application/json"},
        timeout=30,
    )
    login = _json(response)
    access_token = str(login.get("access_token") or "")
    if response.status_code != 200 or not access_token:
        raise LoginError("Minecraft did not accept this Microsoft account.")
    profile_response = requests.get(
        MINECRAFT_PROFILE_URL,
        headers={"Authorization": f"Bearer {access_token}", "Accept": "application/json"},
        timeout=30,
    )
    profile = _json(profile_response)
    if profile.get("error") == "NOT_FOUND" or not profile.get("name") or not profile.get("id"):
        raise LoginError("This Microsoft account does not own Minecraft Java.")
    if not xuid:
        xuid = xuid_from_token(access_token)
    try:
        expires_in = int(login.get("expires_in") or 86400)
    except (TypeError, ValueError):
        expires_in = 86400
    return {
        "name": str(profile["name"]),
        "uuid": str(profile["id"]),
        "xuid": xuid or "0",
        "access_token": access_token,
        "refresh_token": refresh_token,
        "expires_in": expires_in,
        "obtained_at": time.time(),
    }


def refresh_minecraft(refresh_token: str) -> dict:
    response = requests.post(
        TOKEN_URL,
        data={
            "client_id": MINECRAFT_CLIENT_ID,
            "scope": LIVE_SCOPE,
            "grant_type": "refresh_token",
            "refresh_token": refresh_token,
        },
        timeout=30,
    )
    data = _json(response)
    access = str(data.get("access_token") or "")
    rotated = str(data.get("refresh_token") or "")
    if response.status_code != 200 or not access or not rotated:
        raise LoginError("The saved Microsoft sign-in expired. Sign in again.")
    return minecraft_from_msa(access, rotated)
